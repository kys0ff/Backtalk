package com.iremindme.app.presentation.screen.messages.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.iremindme.app.R
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.Spacing
import com.iremindme.app.util.LinkRiskLevel
import com.iremindme.app.util.UrlSafetyValidator
import com.iremindme.app.util.copyToClipboard
import com.iremindme.app.util.shareText
import com.iremindme.app.util.toast

/**
 * Unified safety confirmation dialog shown when tapping any inline link or link preview card.
 * Displays domain verification, HTTPS/risk indicators, cached/live metadata preview, Copy/Share,
 * and an optional sandboxed read-only in-app WebView (JavaScript disabled).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SafeLinkDialog(
    url: String,
    initialMetadata: LinkMetadata? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val haptics = LocalAppHaptics.current

    val assessment = remember(url) { UrlSafetyValidator.assess(url) }
    var metadata by remember(url, initialMetadata) {
        mutableStateOf(initialMetadata ?: getCachedLinkMetadata(url))
    }
    var isLoadingPreview by remember(url) { mutableStateOf(false) }
    var showSafePreview by remember { mutableStateOf(false) }

    LaunchedEffect(url) {
        if (metadata == null && assessment.canFetchMetadata) {
            isLoadingPreview = true
            metadata = runCatching { fetchLinkMetadata(url, context) }.getOrNull()
            isLoadingPreview = false
        }
    }

    if (showSafePreview && assessment.canFetchMetadata) {
        SafeInAppWebPreviewDialog(
            url = assessment.normalizedUrl,
            onDismiss = { showSafePreview = false },
            onOpenExternal = { externalUrl ->
                showSafePreview = false
                if (UrlSafetyValidator.isSafeToOpenExternally(externalUrl)) {
                    runCatching { uriHandler.openUri(externalUrl) }
                        .onFailure { context.toast("No browser app found to open this link") }
                } else {
                    context.toast("Blocked unsafe link scheme")
                }
                onDismiss()
            }
        )
        return
    }

    val (iconRes, iconTint, badgeBg, badgeFg, badgeLabel) = when (assessment.riskLevel) {
        LinkRiskLevel.SAFE_HTTPS -> LinkVisuals(
            iconRes = R.drawable.round_lock_24,
            iconTint = MaterialTheme.colorScheme.primary,
            badgeBg = MaterialTheme.colorScheme.primaryContainer,
            badgeFg = MaterialTheme.colorScheme.onPrimaryContainer,
            badgeLabel = "HTTPS"
        )
        LinkRiskLevel.CAUTION -> LinkVisuals(
            iconRes = R.drawable.round_warning_24,
            iconTint = MaterialTheme.colorScheme.tertiary,
            badgeBg = MaterialTheme.colorScheme.tertiaryContainer,
            badgeFg = MaterialTheme.colorScheme.onTertiaryContainer,
            badgeLabel = if (assessment.isHttps) "Caution" else "Unencrypted HTTP"
        )
        LinkRiskLevel.UNSAFE_BLOCKED -> LinkVisuals(
            iconRes = R.drawable.round_warning_24,
            iconTint = MaterialTheme.colorScheme.error,
            badgeBg = MaterialTheme.colorScheme.errorContainer,
            badgeFg = MaterialTheme.colorScheme.onErrorContainer,
            badgeLabel = "Blocked"
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = iconTint
            )
        },
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (assessment.isBlocked) "Blocked unsafe link" else stringResource(R.string.link_safety_title),
                    style = MaterialTheme.typography.titleLarge
                )
                Surface(
                    color = badgeBg,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = "$badgeLabel · ${assessment.displayDomain}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                if (assessment.warnings.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        assessment.warnings.forEach { reason ->
                            Surface(
                                color = if (assessment.isBlocked) {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                                },
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = reason.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (assessment.isBlocked) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                if (isLoadingPreview) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                metadata?.let { meta ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!meta.imageUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = meta.imageUrl,
                                    contentDescription = meta.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp)
                                        .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                                )
                            }
                            Column(
                                modifier = Modifier.padding(
                                    start = 12.dp,
                                    end = 12.dp,
                                    top = if (meta.imageUrl.isNullOrBlank()) 10.dp else 4.dp,
                                    bottom = 10.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (!meta.title.isNullOrBlank()) {
                                    Text(
                                        text = meta.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (!meta.description.isNullOrBlank()) {
                                    Text(
                                        text = meta.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SelectionContainer {
                        Text(
                            text = assessment.normalizedUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp),
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.performSelection()
                            context.copyToClipboard(assessment.normalizedUrl)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Copy", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.performSelection()
                            context.shareText(assessment.normalizedUrl)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Share", maxLines = 1)
                    }
                }

                if (assessment.canFetchMetadata) {
                    FilledTonalButton(
                        onClick = {
                            haptics.performConfirm()
                            showSafePreview = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.round_visibility_24),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Open in Safe View (JS off)")
                    }
                }
            }
        },
        confirmButton = {
            if (!assessment.isBlocked) {
                Button(
                    onClick = {
                        haptics.performConfirm()
                        runCatching { uriHandler.openUri(assessment.normalizedUrl) }
                            .onFailure { context.toast("No browser app found to open this link") }
                        onDismiss()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(text = stringResource(R.string.link_safety_open))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(text = stringResource(R.string.link_safety_cancel))
            }
        }
    )
}

private data class LinkVisuals(
    val iconRes: Int,
    val iconTint: androidx.compose.ui.graphics.Color,
    val badgeBg: androidx.compose.ui.graphics.Color,
    val badgeFg: androidx.compose.ui.graphics.Color,
    val badgeLabel: String
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SafeInAppWebPreviewDialog(
    url: String,
    onDismiss: () -> Unit,
    onOpenExternal: (String) -> Unit,
) {
    var currentUrl by remember(url) { mutableStateOf(url) }
    var pageTitle by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var blockedMessage by remember { mutableStateOf<String?>(null) }
    val assessment = remember(currentUrl) { UrlSafetyValidator.assess(currentUrl) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.xs, vertical = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                painter = painterResource(R.drawable.round_arrow_back_24),
                                contentDescription = stringResource(R.string.common_back)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pageTitle ?: assessment.displayDomain,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Safe View · JS disabled · ${assessment.displayDomain}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (assessment.isHttps) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.tertiary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(onClick = { onOpenExternal(currentUrl) }) {
                            Text("Browser")
                        }
                    }
                }

                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                blockedMessage?.let { msg ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .padding(horizontal = Spacing.md, vertical = Spacing.xs)
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }

                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.apply {
                                javaScriptEnabled = false
                                allowFileAccess = false
                                allowContentAccess = false
                                domStorageEnabled = false
                                setSupportZoom(true)
                                builtInZoomControls = true
                                displayZoomControls = false
                                loadWithOverviewMode = true
                                useWideViewPort = true
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                cacheMode = WebSettings.LOAD_NO_CACHE
                            }
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest
                                ): Boolean {
                                    val target = request.url.toString()
                                    return if (UrlSafetyValidator.isSafeForNetworkFetch(target)) {
                                        blockedMessage = null
                                        currentUrl = target
                                        false
                                    } else {
                                        blockedMessage = "Blocked navigation to restricted or unsafe URL"
                                        true
                                    }
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    if (url != null) currentUrl = url
                                    progress = 15
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    progress = 100
                                    pageTitle = view?.title?.takeIf { it.isNotBlank() }
                                }
                            }
                            loadUrl(url)
                        }
                    },
                    onRelease = { webView ->
                        webView.stopLoading()
                        webView.loadUrl("about:blank")
                        webView.destroy()
                    }
                )
            }
        }
    }
}
