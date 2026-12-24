package com.iremindme.app.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.iremindme.app.R
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.Spacing
import com.iremindme.app.util.ExternalShareLauncher
import com.iremindme.app.util.SharePayload
import com.iremindme.app.util.ShareTargetResult
import com.iremindme.app.util.copyToClipboard
import com.iremindme.app.util.toast

/**
 * Unified expressive bottom sheet for sharing an iRemindMe item via:
 * - Android system Share Sheet (text + optional files via FileProvider)
 * - WhatsApp / WhatsApp Business (optional phone number or contact picker)
 * - SMS (via ACTION_SENDTO smsto:, requiring zero SEND_SMS permission)
 * - Copy plain text or Markdown
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareActionsSheet(
    payload: SharePayload,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalAppHaptics.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var messageText by remember(payload) { mutableStateOf(payload.toPlainShareText()) }
    var phoneNumber by remember { mutableStateOf("") }
    var includeAttachments by remember(payload) { mutableStateOf(payload.attachments.isNotEmpty()) }

    val hasWhatsApp = remember {
        ExternalShareLauncher.isPackageInstalled(context, ExternalShareLauncher.PACKAGE_WHATSAPP)
    }
    val hasWhatsAppBusiness = remember {
        ExternalShareLauncher.isPackageInstalled(context, ExternalShareLauncher.PACKAGE_WHATSAPP_BUSINESS)
    }
    val selectedAttachments = if (includeAttachments) payload.attachments else emptyList()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Text(
                text = "Share or Send",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )

            OutlinedTextField(
                value = phoneNumber,
                onValueChange = { phoneNumber = it },
                label = { Text("Recipient phone (optional, e.g. +14155550100)") },
                placeholder = { Text("Leave blank to pick contact in WhatsApp / SMS") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = messageText,
                onValueChange = { messageText = it },
                label = { Text("Message preview") },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )

            if (payload.attachments.isNotEmpty()) {
                Surface(
                    onClick = { includeAttachments = !includeAttachments },
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = includeAttachments,
                            onCheckedChange = { includeAttachments = it }
                        )
                        Text(
                            text = "Include ${payload.attachments.size} attachment(s)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            Button(
                onClick = {
                    haptics.performConfirm()
                    val result = ExternalShareLauncher.shareViaAndroidSheet(
                        context = context,
                        text = messageText,
                        title = payload.title,
                        attachments = selectedAttachments
                    )
                    handleShareResult(context, result, "Android Share Sheet")
                    if (result == ShareTargetResult.LAUNCHED) onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.round_share_24),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Share via Android Sheet")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                FilledTonalButton(
                    onClick = {
                        haptics.performConfirm()
                        val result = ExternalShareLauncher.sendViaWhatsApp(
                            context = context,
                            phoneNumber = phoneNumber,
                            text = messageText,
                            attachments = selectedAttachments,
                            preferBusiness = false
                        )
                        handleShareResult(context, result, "WhatsApp")
                        if (result == ShareTargetResult.LAUNCHED) onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = if (hasWhatsApp) "WhatsApp" else if (hasWhatsAppBusiness) "WhatsApp Biz" else "WhatsApp",
                        maxLines = 1
                    )
                }

                FilledTonalButton(
                    onClick = {
                        haptics.performConfirm()
                        val result = ExternalShareLauncher.sendViaSms(
                            context = context,
                            phoneNumber = phoneNumber,
                            text = messageText
                        )
                        handleShareResult(context, result, "SMS")
                        if (result == ShareTargetResult.LAUNCHED) onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("SMS", maxLines = 1)
                }
            }

            if (hasWhatsApp && hasWhatsAppBusiness) {
                OutlinedButton(
                    onClick = {
                        haptics.performConfirm()
                        val result = ExternalShareLauncher.sendViaWhatsApp(
                            context = context,
                            phoneNumber = phoneNumber,
                            text = messageText,
                            attachments = selectedAttachments,
                            preferBusiness = true
                        )
                        handleShareResult(context, result, "WhatsApp Business")
                        if (result == ShareTargetResult.LAUNCHED) onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Send via WhatsApp Business")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                OutlinedButton(
                    onClick = {
                        haptics.performSelection()
                        context.copyToClipboard(messageText)
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Copy Text", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        haptics.performSelection()
                        context.copyToClipboard(payload.toMarkdownShareText())
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Copy Markdown", maxLines = 1)
                }
            }

            Spacer(Modifier.height(Spacing.md))
        }
    }
}

private fun handleShareResult(
    context: android.content.Context,
    result: ShareTargetResult,
    targetLabel: String
) {
    when (result) {
        ShareTargetResult.LAUNCHED -> Unit
        ShareTargetResult.APP_NOT_INSTALLED ->
            context.toast("$targetLabel is not installed on this device")
        ShareTargetResult.NO_CONTENT ->
            context.toast("Nothing to share")
        ShareTargetResult.FAILED ->
            context.toast("Could not open $targetLabel")
    }
}
