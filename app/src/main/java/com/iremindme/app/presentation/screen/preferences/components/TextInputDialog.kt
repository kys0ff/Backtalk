package com.iremindme.app.presentation.screen.preferences.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.iremindme.app.R

/**
 * A dialog for one typed answer, with the rule that decides whether the answer is usable.
 *
 * [validator] returns the reason the current text cannot be confirmed, or null when it can, so the field
 * argues with itself in place of a second state machine in every caller.
 */
@Composable
fun TextInputDialog(
    title: String,
    icon: Int,
    initial: String,
    keyboard: KeyboardType = KeyboardType.Text,
    supporting: String? = null,
    validator: (String) -> String? = { null },
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    val problem = validator(text)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(text = title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = problem != null,
                supportingText = (problem ?: supporting)?.let { reason -> { Text(text = reason) } },
                keyboardOptions = KeyboardOptions(keyboardType = keyboard)
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(text) }, enabled = problem == null) {
                Text(stringResource(R.string.common_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        }
    )
}
