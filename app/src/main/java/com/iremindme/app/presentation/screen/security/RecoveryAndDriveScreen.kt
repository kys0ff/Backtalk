package com.iremindme.app.presentation.screen.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.iremindme.app.R
import com.iremindme.app.data.remote.GoogleDriveAppDataClient
import com.iremindme.app.presentation.components.HintTooltip
import com.iremindme.app.presentation.theme.LocalAppHaptics
import com.iremindme.app.presentation.theme.Spacing
import com.iremindme.app.util.KeystoreMasterKeyManager
import com.iremindme.app.util.RecoveryEnvelopeCrypto
import com.iremindme.app.util.RecoveryPhraseGenerator
import com.iremindme.app.util.copyToClipboard
import com.iremindme.app.util.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Guided setup for:
 * 1. Android Keystore local master key status & 12-word recovery phrase envelope
 * 2. Verifying an existing recovery phrase
 * 3. Optional Google Drive `appDataFolder` backup configuration (user-supplied OAuth token)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecoveryAndDriveScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalAppHaptics.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var generatedPhrase by remember { mutableStateOf(RecoveryPhraseGenerator.generatePhrase(12)) }
    var phraseVisible by remember { mutableStateOf(false) }
    var verifyInput by remember { mutableStateOf("") }
    var envelopeStatus by remember { mutableStateOf<String?>(null) }

    var oauthClientId by remember { mutableStateOf("") }
    var accessToken by remember { mutableStateOf("") }
    var driveStatus by remember { mutableStateOf("Offline-ready · Configure OAuth credentials to enable Drive sync") }
    var isTestingDrive by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Encryption, Recovery & Drive") },
                navigationIcon = {
                    HintTooltip(stringResource(R.string.common_back)) {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                painter = painterResource(R.drawable.round_arrow_back_24),
                                contentDescription = stringResource(R.string.common_back)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    PaddingValues(
                        start = Spacing.md,
                        end = Spacing.md,
                        top = padding.calculateTopPadding() + Spacing.sm,
                        bottom = padding.calculateBottomPadding() + Spacing.xl
                    )
                ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            // Warning banner
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Save your recovery phrase offline",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = "Android Keystore keys do not transfer to a new phone. Losing your recovery phrase or backup password means encrypted backups cannot be recovered.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            // Step 1: 12-word recovery phrase
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Text(
                        text = "1. Recovery Phrase (AES-256-GCM)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    if (phraseVisible) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = generatedPhrase.mapIndexed { idx, w -> "${idx + 1}. $w" }.joinToString("   "),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.padding(Spacing.md)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                haptics.performToggle()
                                phraseVisible = !phraseVisible
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(if (phraseVisible) "Hide Phrase" else "Reveal Phrase")
                        }
                        OutlinedButton(
                            onClick = {
                                haptics.performSelection()
                                generatedPhrase = RecoveryPhraseGenerator.generatePhrase(12)
                                phraseVisible = true
                                envelopeStatus = null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Regenerate")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        OutlinedButton(
                            onClick = {
                                haptics.performSelection()
                                context.copyToClipboard(generatedPhrase.joinToString(" "))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Copy")
                        }
                        Button(
                            onClick = {
                                haptics.performConfirm()
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val masterKey = KeystoreMasterKeyManager.generateMasterKey()
                                            val phraseChars = generatedPhrase.joinToString(" ").toCharArray()
                                            val envelope = RecoveryEnvelopeCrypto.sealMasterKey(
                                                masterKey = masterKey,
                                                recoveryCredential = phraseChars
                                            )
                                            val opened = RecoveryEnvelopeCrypto.openMasterKey(
                                                envelope = envelope,
                                                recoveryCredential = phraseChars
                                            ).getOrThrow()
                                            opened.contentEquals(masterKey)
                                        }
                                    }
                                    envelopeStatus = if (result.getOrDefault(false)) {
                                        "Sealed & verified recovery envelope with Android Keystore master key."
                                    } else {
                                        "Could not verify envelope: ${result.exceptionOrNull()?.message ?: "unknown error"}"
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Seal & Verify")
                        }
                    }

                    envelopeStatus?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Step 2: Check phrase format
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Text(
                        text = "2. Verify Recovery Phrase Format",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = verifyInput,
                        onValueChange = { verifyInput = it },
                        label = { Text("Enter 12-word recovery phrase") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            val ok = RecoveryPhraseGenerator.isValidFormat(verifyInput)
                            context.toast(if (ok) "Recovery phrase format is valid" else "Expected 12 valid dictionary words")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Check Phrase Format")
                    }
                }
            }

            // Step 3: Optional Google Drive appDataFolder setup
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Text(
                        text = "3. Optional Google Drive Backup (appDataFolder)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = driveStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = oauthClientId,
                        onValueChange = { oauthClientId = it },
                        label = { Text("Google OAuth Client ID (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = accessToken,
                        onValueChange = { accessToken = it },
                        label = { Text("Runtime OAuth Bearer Token (never logged)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = !isTestingDrive && accessToken.isNotBlank(),
                        onClick = {
                            haptics.performConfirm()
                            isTestingDrive = true
                            scope.launch {
                                val tokenSnapshot = accessToken.trim()
                                val res = withContext(Dispatchers.IO) {
                                    val client = GoogleDriveAppDataClient(tokenProvider = { tokenSnapshot })
                                    client.listBackups()
                                }
                                isTestingDrive = false
                                driveStatus = if (res.isSuccess) {
                                    val count = res.getOrNull()?.size ?: 0
                                    "Connected · Found $count encrypted backup(s) in appDataFolder"
                                } else {
                                    "Connection failed: ${res.exceptionOrNull()?.message ?: "check token/scope"}"
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(if (isTestingDrive) "Testing connection..." else "Test Drive Connection")
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
