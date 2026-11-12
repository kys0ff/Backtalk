package off.kys.backtalk.plugin.testing

import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.api.JournalSnapshot
import off.kys.backtalk.plugin.engine.LuaRuntimeFactory
import off.kys.backtalk.plugin.engine.PluginResult
import off.kys.backtalk.plugin.engine.LuaCoercion
import off.kys.backtalk.plugin.engine.PluginRuntime
import off.kys.backtalk.plugin.model.NodeBox
import off.kys.backtalk.plugin.model.NodeButton
import off.kys.backtalk.plugin.model.NodeCard
import off.kys.backtalk.plugin.model.NodeColumn
import off.kys.backtalk.plugin.model.NodeRow
import off.kys.backtalk.plugin.model.NodeText
import off.kys.backtalk.plugin.model.OptionValue
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginMessage
import off.kys.backtalk.plugin.model.PluginSettings
import off.kys.backtalk.plugin.model.PluginSource
import off.kys.backtalk.plugin.model.StreamNode
import off.kys.backtalk.plugin.model.TextContent
import off.kys.backtalk.plugin.model.TextRef
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.plugin.model.ViewNode
import off.kys.backtalk.plugin.registry.MemoryPluginSourceReader
import off.kys.backtalk.plugin.registry.PackageLimits

/** The module a generated manifest points both of its entries at. */
const val MAIN_MODULE = "main"

/**
 * A real sandboxed runtime around a package built out of strings, in the shape the app ships and imports
 * plugins in: one `manifest.lua`, one module behind each entry, and whatever else a `require` names.
 */
class LuaPluginHarness(
    pluginId: String = "tester",
    manifest: String? = null,
    module: String? = ENTRY_MODULE,
    extraModules: Map<String, String> = emptyMap(),
    assets: Map<String, ByteArray> = emptyMap(),
    messages: List<PluginMessage>,
    limits: ApiLimits = ApiLimits(),
    instructionBudget: Long = ApiLimits.DEFAULT_INSTRUCTION_BUDGET,
    deadlineMillis: Long = ApiLimits.DEFAULT_DEADLINE_MILLIS,
    answers: Map<String, OptionValue> = emptyMap()
) {
    private val result: PluginResult<PluginRuntime> = LuaRuntimeFactory(
        sources = MemoryPluginSourceReader(
            buildMap {
                put(PackageLimits.MANIFEST, (manifest ?: pluginManifest(pluginId)).toByteArray())
                module?.let { put("$MAIN_MODULE.lua", it.toByteArray()) }
                extraModules.forEach { (name, text) -> put("$name.lua", text.toByteArray()) }
                assets.forEach { (name, bytes) -> put("${PackageLimits.ASSET_DIR}/$name", bytes) }
            }
        ),
        limits = limits,
        instructionBudget = instructionBudget,
        deadlineMillis = deadlineMillis
    ).create(PluginSource.Bundled(pluginId, "plugins/$pluginId"))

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

    companion object {
        /** A harness over a whole package, read from wherever it ships. */
        fun fromPackage(
            pluginId: String,
            files: Map<String, String>,
            messages: List<PluginMessage>,
            answers: Map<String, OptionValue> = emptyMap(),
            limits: ApiLimits = ApiLimits()
        ): LuaPluginHarness {
            val assetPrefix = "${PackageLimits.ASSET_DIR}/"
            val modules = files.keys
                .filter { it != PackageLimits.MANIFEST && !it.startsWith(assetPrefix) }
                .associate { it.removeSuffix(".lua") to files.getValue(it) }
            return LuaPluginHarness(
                pluginId = pluginId,
                manifest = files[PackageLimits.MANIFEST],
                module = modules[MAIN_MODULE],
                extraModules = modules.filterKeys { it != MAIN_MODULE },
                assets = files.filterKeys { it.startsWith(assetPrefix) }
                    .mapKeys { (name, _) -> name.removePrefix(assetPrefix) }
                    .mapValues { (_, text) -> text.toByteArray() },
                messages = messages,
                answers = answers,
                limits = limits
            )
        }
    }
}

/** The manifest a generated package gets: both of its entries live in `main.lua`. */
fun pluginManifest(pluginId: String, fields: String = "") = """
    return {
      id = "$pluginId", title = "Tester", apiVersion = ${LuaCoercion.API_VERSION},
      entries = {
        feed = { module = "$MAIN_MODULE", handler = "build_feed" },
        detail = { module = "$MAIN_MODULE", handler = "build_detail" }
      },
      $fields
    }
"""

private val ENTRY_MODULE = """
    local function build_feed() return { kind = "doc", rows = {} } end
    local function build_detail(id) return { kind = "doc", rows = {} } end
    return { build_feed = build_feed, build_detail = build_detail }
""".trimIndent()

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
 * A module whose `build_feed` body is supplied by the test. `doc(rows)` wraps them in a document so the
 * interesting part of a case stays a few lines of Lua. [atLoad] runs while the module is loading, which is
 * the one phase the sandbox keeps the journal and the user's answers out of.
 */
fun pluginReturning(body: String, atLoad: String = "") = """
    local function doc(rows)
      return { kind = "doc", title = "T", rows = rows }
    end
    $atLoad
    local function build_feed()
      $body
    end
    local function build_detail(id)
      return doc({ { kind = "text", key = "detail", text = "detail " .. id } })
    end
    return { build_feed = build_feed, build_detail = build_detail }
"""

/** A module whose whole feed document is [document], for cases about the shape of a document. */
fun pluginDocument(document: String) = """
    local function build_feed() return $document end
    local function build_detail(id) return { kind = "doc", rows = {} } end
    return { build_feed = build_feed, build_detail = build_detail }
"""

/** Literal text the test script wrote into the first row that displays any. */
fun ViewDocument.firstLiteral(): String? = rows.firstNotNullOfOrNull(ViewNode::literalText)

/** The literal a node or one of its children was told to draw, in document order. */
private fun ViewNode.literalText(): String? {
    val own = if (this is NodeText) {
        ((value as? TextContent.Static)?.text?.ref as? TextRef.Literal)?.value
    } else {
        null
    }
    val kids = when (this) {
        is StreamNode -> children
        is NodeRow -> children
        is NodeColumn -> children
        is NodeBox -> children
        is NodeButton -> children
        is NodeCard -> children
        else -> return own
    }
    return own ?: kids.firstNotNullOfOrNull(ViewNode::literalText)
}
