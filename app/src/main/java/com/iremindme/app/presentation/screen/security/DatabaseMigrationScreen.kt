package com.iremindme.app.presentation.screen.security

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.iremindme.app.R
import com.iremindme.app.data.local.attachments.AttachmentEncryptionState
import com.iremindme.app.data.local.database.DatabaseEncryptionState
import com.iremindme.app.presentation.components.expressive.ExpressiveGroupedCard
import com.iremindme.app.presentation.components.expressive.ExpressiveLoadingIndicator
import com.iremindme.app.presentation.theme.IRemindMeTheme
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.LocalReducedMotion
import com.iremindme.app.presentation.theme.MotionTokens
import com.iremindme.app.presentation.theme.Spacing

@Composable
fun DatabaseMigrationScreen(
    databaseState: DatabaseEncryptionState,
    attachmentState: AttachmentEncryptionState,
    hapticsEnabled: Boolean,
    onRetry: () -> Unit
) {
    val isDatabaseFailed = databaseState == DatabaseEncryptionState.Failed
    val isAttachmentFailed = attachmentState == AttachmentEncryptionState.Failed
    val isFailed = isDatabaseFailed || isAttachmentFailed
    val isAttachmentPhase =
        databaseState == DatabaseEncryptionState.Ready &&
            attachmentState != AttachmentEncryptionState.Ready
    val attachmentProgress = attachmentState as? AttachmentEncryptionState.Migrating

    IRemindMeTheme(hapticsEnabled = hapticsEnabled) {
        val haptics = LocalAppHaptics.current
        val transitionDuration = MotionTokens.durationMillis(
            MotionTokens.MediumDurationMillis,
            LocalReducedMotion.current
        )
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(Spacing.xl),
                contentAlignment = Alignment.Center
            ) {
                ExpressiveGroupedCard(index = 0, count = 1) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Spacing.xl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        AnimatedContent(
                            targetState = isFailed,
                            transitionSpec = {
                                fadeIn(tween(transitionDuration)) togetherWith
                                    fadeOut(tween(transitionDuration))
                            },
                            label = "DatabaseMigrationStatus"
                        ) { failed ->
                            if (failed) {
                                Surface(
                                    modifier = Modifier.size(Spacing.huge),
                                    shape = MaterialTheme.shapes.extraLarge,
                                    color = MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "!",
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            } else {
                                ExpressiveLoadingIndicator(
                                    modifier = Modifier
                                        .size(Spacing.huge)
                                        .semanticsProgressDescription(isAttachmentPhase)
                                )
                            }
                        }
                        Spacer(Modifier.height(Spacing.xl))
                        Text(
                            text = stringResource(
                                when {
                                    isAttachmentFailed -> R.string.attachment_migration_error_title
                                    isFailed -> R.string.storage_migration_error_title
                                    isAttachmentPhase -> R.string.attachment_migration_title
                                    else -> R.string.storage_migration_title
                                }
                            ),
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        Text(
                            text = stringResource(
                                when {
                                    isAttachmentFailed -> R.string.attachment_migration_error_body
                                    isFailed -> R.string.storage_migration_error_body
                                    isAttachmentPhase -> R.string.attachment_migration_body
                                    else -> R.string.storage_migration_body
                                }
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!isFailed && attachmentProgress != null) {
                            val progress =
                                attachmentProgress.completedFiles.toFloat() /
                                    attachmentProgress.totalFiles.coerceAtLeast(1)
                            Spacer(Modifier.height(Spacing.lg))
                            LinearProgressIndicator(
                                progress = { progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(Spacing.sm))
                            Text(
                                text = stringResource(
                                    R.string.attachment_migration_progress,
                                    attachmentProgress.completedFiles,
                                    attachmentProgress.totalFiles
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isFailed) {
                            Spacer(Modifier.height(Spacing.xl))
                            Button(
                                onClick = {
                                    haptics.performConfirm()
                                    onRetry()
                                },
                                modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                            ) {
                                Text(stringResource(R.string.storage_migration_retry))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Modifier.semanticsProgressDescription(isAttachmentPhase: Boolean): Modifier {
    val description = stringResource(
        if (isAttachmentPhase) {
            R.string.attachment_migration_progress_description
        } else {
            R.string.storage_migration_progress
        }
    )
    return this.then(
        Modifier.semantics {
            contentDescription = description
        }
    )
}
