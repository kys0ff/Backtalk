package off.kys.backtalk.plugin.registry

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import off.kys.backtalk.common.pref.BacktalkPreferences
import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.model.OptionValue
import off.kys.backtalk.plugin.model.PluginManifest
import off.kys.backtalk.plugin.model.PluginOption
import off.kys.backtalk.plugin.model.PluginSettings

/**
 * The answers users have given to the options plugins declare.
 *
 * Values live in one JSON blob keyed by plugin id, and that is what keeps a plugin out of another
 * plugin's settings: [settings] takes a manifest and can only ever resolve that manifest's own keys, so
 * a mixed map is not something a caller can build by accident — and Lua is never handed the blob, the
 * plugin id or this store at all, only the resolved values of the one plugin a build belongs to.
 *
 * Only answers that differ from the declared default are stored, so a plugin that later changes a default
 * changes the user's experience with it. Every read goes through [decode], because an import or a
 * hand-edited preference may hold anything: a value the declaration does not accept is dropped rather than
 * clamped, and the plugin's own default answers in its place.
 */
class PluginOptionStore(
    private val preferences: BacktalkPreferences,
    private val limits: ApiLimits,
    private val json: Json = Json
) {

    private val writes = MutableSharedFlow<String>(extraBufferCapacity = MAX_QUEUED_WRITES)

    /** Every declared option in declaration order, answered from the blob or from its own default. */
    fun settings(manifest: PluginManifest): PluginSettings =
        PluginSettings.of(manifest, answers(manifest.id, manifest.options))

    /** Records one answer, ignoring a value the declaration could not have meant. */
    fun set(pluginId: String, option: PluginOption, value: OptionValue) {
        val answer = validate(option, value) ?: return
        val blob = readBlob().toMutableMap()
        val answers = blob[pluginId].orEmpty().filterNot { it.key == option.key }.toMutableList()
        if (answer != option.defaultValue()) {
            answers += StoredValue(option.key, option.kind, render(answer))
        }
        if (answers.isEmpty()) blob.remove(pluginId) else blob[pluginId] = answers
        writeBlob(blob)
        writes.tryEmit(pluginId)
    }

    /** Returns a plugin to answering nothing, so every option reads its own default again. */
    fun reset(pluginId: String) {
        val blob = readBlob().toMutableMap()
        if (blob.remove(pluginId) != null) {
            writeBlob(blob)
            writes.tryEmit(pluginId)
        }
    }

    /** Drops the answers of plugins that are no longer installed, so the blob cannot grow forever. */
    fun prune(existingPluginIds: Set<String>) {
        val blob = readBlob()
        val stale = blob.keys.filterNot { it in existingPluginIds }
        if (stale.isEmpty()) return
        writeBlob(blob.filterKeys { it in existingPluginIds })
        stale.forEach { writes.tryEmit(it) }
    }

    /**
     * Emits fresh answers whenever the user changes this plugin's options. The manifest is a parameter
     * because the store does not look plugins up; the caller already holds the declaration it is showing.
     */
    fun changes(pluginId: String, manifest: PluginManifest): Flow<PluginSettings> =
        writes.filter { it == pluginId }
            .map { settings(manifest) }
            .distinctUntilChanged()

    private fun answers(pluginId: String, options: List<PluginOption>): Map<String, OptionValue> =
        readBlob()[pluginId]
            .orEmpty()
            .asSequence()
            .take(limits.maxOptionsPerPlugin)
            .mapNotNull { answer ->
                options.firstOrNull { it.key == answer.key }?.let { option ->
                    decode(answer, option)?.let { option.key to it }
                }
            }
            .toMap()

    private fun decode(answer: StoredValue, option: PluginOption): OptionValue? {
        // An option re-declared with another kind is a different question, not a value to convert.
        if (answer.kind != option.kind) return null
        val parsed = when (option) {
            is PluginOption.Toggle -> answer.value.toBooleanStrictOrNull()?.let(OptionValue::Flag)
            is PluginOption.Number -> answer.value.toDoubleOrNull()?.let(OptionValue::Number)
            else -> OptionValue.Text(answer.value)
        }
        return parsed?.let { validate(option, it) }
    }

    /** The one gate every value passes, whether it came from the UI, a file or a past app version. */
    private fun validate(option: PluginOption, value: OptionValue): OptionValue? = when {
        value is OptionValue.Flag && option is PluginOption.Toggle -> value
        value is OptionValue.Number && option is PluginOption.Number ->
            value.value.takeIf {
                it.isFinite() && it in option.min..option.max && !(option.integral && it % 1.0 != 0.0)
            }?.let(OptionValue::Number)
        value is OptionValue.Text && option is PluginOption.Choice ->
            value.value.takeIf { candidate -> option.choices.any { it.value == candidate } }?.let(OptionValue::Text)
        value is OptionValue.Text && option is PluginOption.TextEntry ->
            cleanText(value.value)?.let(OptionValue::Text)
        else -> null
    }

    /** Free text is the only answer a user can type blindly, so it is scrubbed rather than trusted. */
    private fun cleanText(raw: String): String? = raw
        .filterNot(Char::isISOControl)
        .trim()
        .takeIf { it.length <= limits.maxOptionTextLength }

    private fun render(value: OptionValue): String = when (value) {
        is OptionValue.Flag -> value.value.toString()
        is OptionValue.Number -> value.value.toString()
        is OptionValue.Text -> value.value
    }

    private fun readBlob(): Map<String, List<StoredValue>> =
        preferences.pluginOptionValues?.let { raw ->
            runCatching { json.decodeFromString<OptionBlob>(raw).values }.getOrNull()
        }.orEmpty()

    private fun writeBlob(values: Map<String, List<StoredValue>>) {
        preferences.pluginOptionValues =
            values.takeIf(Map<*, *>::isNotEmpty)?.let { json.encodeToString(OptionBlob(it)) }
    }

    @Serializable
    private data class OptionBlob(val values: Map<String, List<StoredValue>> = emptyMap())

    @Serializable
    private data class StoredValue(val key: String, val kind: String, val value: String)

    private companion object {
        const val MAX_QUEUED_WRITES = 16
    }
}
