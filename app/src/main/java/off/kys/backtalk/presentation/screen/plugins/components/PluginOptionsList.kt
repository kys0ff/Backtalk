package off.kys.backtalk.presentation.screen.plugins.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import off.kys.backtalk.R
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.model.OptionValue
import off.kys.backtalk.plugin.model.PluginOption
import off.kys.backtalk.presentation.screen.preferences.components.ChoiceDialog
import off.kys.backtalk.presentation.screen.preferences.components.SettingsItem
import off.kys.backtalk.presentation.screen.preferences.components.SettingsToggle
import off.kys.backtalk.presentation.screen.preferences.components.TextInputDialog
import off.kys.backtalk.presentation.screen.viewmode.components.DocumentError
import off.kys.backtalk.presentation.screen.viewmode.components.documentString
import off.kys.backtalk.presentation.state.plugins.PluginOptionsUiState

/**
 * The options one plugin declared, each answered with the widget its kind asks for.
 *
 * A row reflects the stored answer rather than local state: [onValueChange] writes through the store, and
 * whatever the store accepted is what shows up here next frame. A value the declaration cannot hold —
 * typed into a device with a hacked preferences file, say — never makes it this far.
 */
@Composable
fun PluginOptionsList(
    modifier: Modifier,
    state: PluginOptionsUiState,
    limits: ApiLimits,
    onValueChange: (PluginOption, OptionValue) -> Unit
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.plugin_options_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
            )
        }

        when {
            state.isLoading -> item {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(36.dp))
                }
            }

            state.error != null -> item {
                MessageBody(stringResource(DocumentError.of(state.error).labelRes))
            }

            state.options.isEmpty() -> item {
                MessageBody(stringResource(R.string.plugin_options_none))
            }

            else -> items(state.options, key = PluginOption::key) { option ->
                OptionRow(
                    option = option,
                    value = state.valueOf(option),
                    limits = limits,
                    onValueChange = { value -> onValueChange(option, value) }
                )
            }
        }
    }
}

@Composable
private fun OptionRow(
    option: PluginOption,
    value: OptionValue,
    limits: ApiLimits,
    onValueChange: (OptionValue) -> Unit
) {
    val label = documentString(option.label, emptyMap()) ?: option.key
    var isChoosing by remember(option.key) { mutableStateOf(false) }

    when (option) {
        is PluginOption.Toggle -> SettingsToggle(
            label = label,
            icon = painterResource(R.drawable.round_check_24),
            checked = (value as? OptionValue.Flag)?.value == true,
            onCheckedChange = { onValueChange(OptionValue.Flag(it)) }
        )

        is PluginOption.Choice -> {
            val chosen = option.choices.firstOrNull { it.value == (value as? OptionValue.Text)?.value }
                ?: option.choices.first()
            SettingsItem(
                label = label,
                value = documentString(chosen.label, emptyMap()) ?: chosen.value,
                icon = painterResource(R.drawable.round_list_24),
                onClick = { isChoosing = true }
            )
            if (isChoosing) {
                ChoiceDialog(
                    title = label,
                    icon = R.drawable.round_list_24,
                    options = option.choices,
                    label = { alt -> documentString(alt.label, emptyMap()) ?: alt.value },
                    selected = chosen,
                    onDismiss = { isChoosing = false },
                    onSelected = { alt ->
                        isChoosing = false
                        onValueChange(OptionValue.Text(alt.value))
                    }
                )
            }
        }

        is PluginOption.Number -> {
            val range = stringResource(
                R.string.plugin_option_range,
                numberText(option.min),
                numberText(option.max)
            )
            val current = (value as? OptionValue.Number)?.value ?: option.default
            SettingsItem(
                label = label,
                value = numberText(current),
                supportingText = range,
                icon = painterResource(R.drawable.round_edit_24),
                onClick = { isChoosing = true }
            )
            if (isChoosing) {
                val outOfRange = stringResource(
                    R.string.plugin_option_out_of_range,
                    numberText(option.min),
                    numberText(option.max)
                )
                val wholeNumberOnly = stringResource(R.string.plugin_option_whole_number)
                TextInputDialog(
                    title = label,
                    icon = R.drawable.round_edit_24,
                    initial = numberText(current),
                    keyboard = if (option.integral) KeyboardType.Number else KeyboardType.Decimal,
                    supporting = range,
                    validator = { raw ->
                        val parsed = raw.trim().toDoubleOrNull()?.takeIf(Double::isFinite)
                        when {
                            parsed == null || parsed !in option.min..option.max -> outOfRange
                            option.integral && parsed % 1.0 != 0.0 -> wholeNumberOnly
                            else -> null
                        }
                    },
                    onDismiss = { isChoosing = false },
                    onConfirm = { raw ->
                        isChoosing = false
                        raw.trim().toDoubleOrNull()?.let { onValueChange(OptionValue.Number(it)) }
                    }
                )
            }
        }

        is PluginOption.TextEntry -> {
            val tooLong = stringResource(R.string.plugin_option_too_long, limits.maxOptionTextLength)
            val current = (value as? OptionValue.Text)?.value ?: option.default
            SettingsItem(
                label = label,
                value = current.ifEmpty { stringResource(R.string.plugin_option_empty) },
                icon = painterResource(R.drawable.round_abc_24),
                onClick = { isChoosing = true }
            )
            if (isChoosing) {
                TextInputDialog(
                    title = label,
                    icon = R.drawable.round_abc_24,
                    initial = current,
                    validator = { raw ->
                        raw.trim().takeIf { it.length > limits.maxOptionTextLength }?.let { tooLong }
                    },
                    onDismiss = { isChoosing = false },
                    onConfirm = { raw ->
                        isChoosing = false
                        onValueChange(OptionValue.Text(raw.trim()))
                    }
                )
            }
        }
    }
}

@Composable
private fun MessageBody(text: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** A whole number never shows a point, because nobody writes "5.0" into a line count. */
private fun numberText(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
