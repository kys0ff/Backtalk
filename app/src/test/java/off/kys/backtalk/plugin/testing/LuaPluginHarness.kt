package off.kys.backtalk.plugin.testing

import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.api.JournalSnapshot
import off.kys.backtalk.plugin.engine.LuaRuntimeFactory
import off.kys.backtalk.plugin.engine.PluginResult
import off.kys.backtalk.plugin.engine.PluginRuntime
import off.kys.backtalk.plugin.model.Layout
import off.kys.backtalk.plugin.model.OptionValue
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginMessage
import off.kys.backtalk.plugin.model.PluginSettings
import off.kys.backtalk.plugin.model.PluginSource
import off.kys.backtalk.plugin.model.TextRef
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.plugin.registry.PluginSourceReader
import java.io.File

class MemorySourceReader(private val text: String) : PluginSourceReader {
    override fun sources(): List<PluginSource> = emptyList()

    override fun read(source: PluginSource): String = text

    override fun userDirectory(): File = File("/tmp/plugins")

    override fun writeUserPlugin(pluginId: String, text: String): Boolean = false
}

/** Builds a real sandboxed runtime around a plugin source, exactly as the app does. */
class LuaPluginHarness(
    private val pluginId: String = "tester",
    source: String,
    messages: List<PluginMessage>,
    limits: ApiLimits = ApiLimits(),
    instructionBudget: Long = ApiLimits.DEFAULT_INSTRUCTION_BUDGET,
    deadlineMillis: Long = ApiLimits.DEFAULT_DEADLINE_MILLIS,
    answers: Map<String, OptionValue> = emptyMap()
) {
    private val result: PluginResult<PluginRuntime> = LuaRuntimeFactory(
        sources = MemorySourceReader(source),
        limits = limits,
        instructionBudget = instructionBudget,
        deadlineMillis = deadlineMillis
    ).create(PluginSource.Bundled(pluginId, "plugins/$pluginId.lua"))

    val snapshot = JournalSnapshot(messages, revision = 1L, maxRows = limits.maxRows)

    val created: PluginRuntime by lazy {
        (result as? PluginResult.Success)?.value
            ?: error("plugin failed to load: ${(result as PluginResult.Failure).error}")
    }

    /** What a test sees when the user has answered nothing: every option on its own default. */
    private val settings: PluginSettings by lazy { PluginSettings.of(created.manifest, answers) }

    val createdError: PluginError?
        get() = (result as? PluginResult.Failure)?.error

    fun feed(): ViewDocument = created.buildFeed(snapshot, settings).value()

    fun feedResult(): PluginResult<ViewDocument> = created.buildFeed(snapshot, settings)

    fun detail(focusId: String): ViewDocument = created.buildDetail(snapshot, focusId, settings).value()

    fun manifest() = created.manifest
}

fun <T> PluginResult<T>.value(): T = when (this) {
    is PluginResult.Success -> value
    is PluginResult.Failure -> throw AssertionError("expected success, got $error")
}

fun <T> PluginResult<T>.error(): PluginError = when (this) {
    is PluginResult.Failure -> error
    is PluginResult.Success -> throw AssertionError("expected failure, got $value")
}

fun pluginMessage(
    id: String,
    timestamp: Long,
    text: String = "message $id",
    repliedToId: String? = null,
    seq: Int = id.toInt().coerceAtLeast(0),
    mediaPath: String? = null,
    voicePath: String? = null,
    mediaType: String? = null,
    isPinned: Boolean = false,
    isReminder: Boolean = false
): PluginMessage = PluginMessage(
    id = id,
    seq = seq,
    timestamp = timestamp,
    text = text,
    repliedToId = repliedToId,
    mediaPath = mediaPath,
    voicePath = voicePath,
    mediaType = mediaType,
    isPinned = isPinned,
    isReminder = isReminder
)

/**
 * A plugin whose `build_feed` body is supplied by the test. `doc(cards)` wraps them in a list layout
 * so the interesting part of a case stays a few lines of Lua.
 */
fun pluginReturning(body: String) = """
    meta = { id = "tester", title = "Tester", apiVersion = 2 }
    local function doc(items)
      return { kind = "doc", title = "T", body = { { kind = "list", items = items } } }
    end
    function build_feed()
      $body
    end
    function build_detail(id)
      return doc({ { kind = "card", id = id, title = "detail" } })
    end
"""

/** Literal text the test script put into the first card's title. */
fun ViewDocument.firstCardLiteral(): String? {
    val layout = body.firstOrNull() as? Layout.Feed ?: return null
    val title = layout.items.firstOrNull()?.title?.ref as? TextRef.Literal ?: return null
    return title.value
}

fun ViewDocument.firstCardId(): String? =
    ((body.firstOrNull() as? Layout.Feed)?.items?.firstOrNull())?.id
