package off.kys.backtalk.plugin.engine

import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.model.AccentToken
import off.kys.backtalk.plugin.model.AlignToken
import off.kys.backtalk.plugin.model.DateStyle
import off.kys.backtalk.plugin.model.DividerToken
import off.kys.backtalk.plugin.model.FitToken
import off.kys.backtalk.plugin.model.HostAction
import off.kys.backtalk.plugin.model.IconRef
import off.kys.backtalk.plugin.model.JustifyToken
import off.kys.backtalk.plugin.model.Marker
import off.kys.backtalk.plugin.model.NodeBox
import off.kys.backtalk.plugin.model.NodeButton
import off.kys.backtalk.plugin.model.NodeCard
import off.kys.backtalk.plugin.model.NodeChip
import off.kys.backtalk.plugin.model.NodeColumn
import off.kys.backtalk.plugin.model.NodeDate
import off.kys.backtalk.plugin.model.NodeGrid
import off.kys.backtalk.plugin.model.NodeIcon
import off.kys.backtalk.plugin.model.NodeList
import off.kys.backtalk.plugin.model.NodeMarker
import off.kys.backtalk.plugin.model.NodeMedia
import off.kys.backtalk.plugin.model.NodeRow
import off.kys.backtalk.plugin.model.NodeRule
import off.kys.backtalk.plugin.model.NodeSpace
import off.kys.backtalk.plugin.model.NodeStyle
import off.kys.backtalk.plugin.model.NodeText
import off.kys.backtalk.plugin.model.OpenTarget
import off.kys.backtalk.plugin.model.PlaceToken
import off.kys.backtalk.plugin.model.PluginEntries
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginHandler
import off.kys.backtalk.plugin.model.PluginManifest
import off.kys.backtalk.plugin.model.PluginOption
import off.kys.backtalk.plugin.model.RuleOrientation
import off.kys.backtalk.plugin.model.ShapeToken
import off.kys.backtalk.plugin.model.SizeToken
import off.kys.backtalk.plugin.model.SpacingToken
import off.kys.backtalk.plugin.model.SurfaceToken
import off.kys.backtalk.plugin.model.Text
import off.kys.backtalk.plugin.model.TextArg
import off.kys.backtalk.plugin.model.TextContent
import off.kys.backtalk.plugin.model.TextRef
import off.kys.backtalk.plugin.model.TextTier
import off.kys.backtalk.plugin.model.ToneToken
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.plugin.model.ViewNode
import off.kys.backtalk.plugin.model.WeightToken
import off.kys.backtalk.plugin.registry.PackageLimits
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

/**
 * The only bridge from Lua to Kotlin. Every value the runtime hands back is treated as untrusted input:
 * kinds, properties, token words and verbs are whitelisted, numbers are clamped to what the renderer can
 * honour, and node, child and string counts are capped, so neither a hostile nor a buggy script can make
 * the renderer build a tree it cannot draw.
 */
object LuaCoercion {

    /** The plugin API this build speaks. It is the first one, so nothing shipped a script against another. */
    const val API_VERSION = 1

    private const val RESOURCE_PREFIX = "@string/"
    private const val ASSET_PREFIX = "asset:"
    private const val MAX_ARGS = 4

    private val ID_PATTERN = Regex("[a-z0-9][a-z0-9_-]{0,39}")
    private val OPTION_KEY = Regex("[a-z][a-z0-9_]{0,31}")
    private val HANDLER_NAME = Regex("[a-zA-Z_][a-zA-Z0-9_]{0,31}")
    private val NODE_KEY = Regex("[a-z][a-z0-9_-]{0,31}")

    /** Words that read like a dimension or a colour, which only the renderer is allowed to own. */
    private val DIMENSION = Regex("\\d+(?:[.,]\\d+)?\\s*(?:dp|sp|px|pt)")
    private val COLOR = Regex("#[0-9a-fA-F]{3,8}|rgba?\\(")

    /** The whole vocabulary a document is written in, named in one place so errors can list it. */
    private val NODE_KINDS = listOf(
        "list", "grid", "row", "column", "box", "card", "button", "text", "icon",
        "chip", "marker", "media", "date", "rule", "space"
    )

    /** The four words that give one edge of a box more room than another. Still tokens, never sizes. */
    private val PAD_EDGES = setOf("pad_start", "pad_top", "pad_end", "pad_bottom")

    /**
     * @param pluginId the id the plugin is stored under.
     * @param enforceId whether `id` has to agree with it. An import is read before it is filed away, so
     * there the id inside the manifest is the one that counts.
     */
    fun manifest(
        meta: LuaValue,
        pluginId: String,
        limits: ApiLimits = ApiLimits(),
        enforceId: Boolean = true
    ): PluginResult<PluginManifest> {
        fun invalid(reason: String) =
            PluginResult.Failure(PluginError.InvalidManifest(pluginId, reason))

        val table = meta as? LuaTable ?: return invalid("the plugin has no manifest table")
        fun string(name: String): String? = table.get(name).takeIf { it.isstring() }?.tojstring()

        val id = string("id") ?: return invalid("the manifest needs an id")
        if (!id.matches(ID_PATTERN)) {
            return invalid("id '$id' must be lowercase letters, digits, '_' or '-'")
        }
        val titleValue = table.get("title")
        if (titleValue.isnil()) return invalid("the manifest needs a title")
        val apiVersion = table.get("apiVersion").takeIf { it.isnumber() }?.toint() ?: API_VERSION
        if (apiVersion != API_VERSION) {
            return invalid("plugin requires apiVersion $apiVersion, this build speaks $API_VERSION")
        }
        if (enforceId && id != pluginId) {
            return invalid("id '$id' does not match '$pluginId'")
        }

        // A menu label is either the text a package wrote or its own table of translations, so it is read
        // with the same care as the text of a document.
        val reader = Reader(id, limits)
        return try {
            PluginResult.Success(
                PluginManifest(
                    id = id,
                    title = reader.textValue(titleValue, "title"),
                    icon = reader.manifestIcon(table.get("icon")),
                    order = table.get("order").takeIf { it.isnumber() }?.toint() ?: 100,
                    enabledByDefault = table.get("enabledByDefault").takeIf { it.isboolean() }
                        ?.toboolean() ?: true,
                    apiVersion = apiVersion,
                    description = table.get("description").takeUnless(LuaValue::isnil)
                        ?.let { reader.textValue(it, "description") },
                    entries = reader.entries(table.get("entries")),
                    options = table.get("options").takeUnless(LuaValue::isnil)
                        ?.let { reader.options(it) }.orEmpty()
                )
            )
        } catch (failure: CoercionFailure) {
            PluginResult.Failure(PluginError.InvalidManifest(pluginId, failure.reason))
        }
    }

    fun document(
        value: LuaValue,
        pluginId: String,
        limits: ApiLimits
    ): PluginResult<ViewDocument> = try {
        PluginResult.Success(Reader(pluginId, limits).document(value))
    } catch (failure: CoercionFailure) {
        PluginResult.Failure(failure.error)
    }

    private class CoercionFailure(val error: PluginError) : RuntimeException(error.toString()) {
        val reason: String
            get() = when (val current = error) {
                is PluginError.InvalidDocument -> current.reason
                is PluginError.TooLarge -> "${current.what} exceeds ${current.limit}"
                else -> current.toString()
            }
    }

    /**
     * Where a node sits decides what it may be. [ROOT] children are the document's rows, [STREAM] children
     * are the rows one `list` or `grid` produced, and [INLINE] children are laid out inside a single row.
     */
    private enum class Parent {
        ROOT,
        STREAM,
        INLINE
    }

    private class Reader(private val pluginId: String, private val limits: ApiLimits) {

        private var nodes = 0
        private var buttons = 0

        // ---- manifest ----------------------------------------------------

        /**
         * The settings a plugin offers the user, read from `options`. A half-parsed declaration would make
         * the options screen, the stored answer and the script disagree about what a key holds, so any
         * defect here invalidates the whole manifest rather than dropping one option quietly.
         */
        fun options(value: LuaValue): List<PluginOption> {
            val table = value.asTable("options")
            val count = table.length().capped("options", limits.maxOptionsPerPlugin)
            val declared = (1..count).map { index -> option(table.get(index).asTable("option")) }
            val keys = declared.map(PluginOption::key)
            keys.groupingBy { it }.eachCount().entries.firstOrNull { it.value > 1 }
                ?.let { invalid("duplicate option key '${it.key}'") }
            return declared
        }

        /** Both halves of a view mode are required: a feed with no detail would have nowhere to go. */
        fun entries(value: LuaValue): PluginEntries = PluginEntries(
            feed = handler(value, "feed"),
            detail = handler(value, "detail")
        )

        private fun handler(entries: LuaValue, which: String): PluginHandler {
            val entry = entries.takeIf { it.istable() }?.get(which)?.takeIf { it.istable() }?.checktable()
            val module = entry?.stringOrNull("module")?.takeIf(PackageLimits::isModuleName)
            val function = entry?.stringOrNull("handler")?.takeIf { it.matches(HANDLER_NAME) }
            if (module == null || function == null) {
                invalid("a manifest must name a feed module and a detail module")
            }
            return PluginHandler(module, function)
        }

        private fun option(table: LuaTable): PluginOption {
            countNode()
            val key = table.stringOrNull("key")?.takeIf { it.matches(OPTION_KEY) }
                ?: invalid("an option needs a 'key' of lowercase letters, digits and '_'")
            val label = table.get("label").takeUnless(LuaValue::isnil)
                ?.let { textValue(it, "option '$key' label") }
                ?: invalid("option '$key' needs a label")
            val kind = table.stringOrNull("kind")?.lowercase()
                ?: invalid("option '$key' needs a kind")
            val default = table.get("default")
            return when (kind) {
                PluginOption.KIND_BOOLEAN -> PluginOption.Toggle(
                    key = key,
                    label = label,
                    default = default.takeIf(LuaValue::isboolean)?.toboolean()
                        ?: invalid("boolean option '$key' needs a boolean default")
                )

                PluginOption.KIND_NUMBER -> numberOption(key, label, default, table)

                PluginOption.KIND_ENUM -> choiceOption(key, label, default, table)

                PluginOption.KIND_TEXT -> PluginOption.TextEntry(
                    key = key,
                    label = label,
                    default = default.takeIf(LuaValue::isstring)?.tojstring()
                        ?.also {
                            if (it.length > limits.maxOptionTextLength) {
                                invalid("text option '$key' defaults to over ${limits.maxOptionTextLength} characters")
                            }
                        }
                        ?: invalid("text option '$key' needs a string default")
                )

                else -> invalid(
                    "unknown option kind '$kind', expected " +
                        listOf(
                            PluginOption.KIND_BOOLEAN,
                            PluginOption.KIND_NUMBER,
                            PluginOption.KIND_ENUM,
                            PluginOption.KIND_TEXT
                        ).joinToString(", ")
                )
            }
        }

        private fun numberOption(key: String, label: Text, default: LuaValue, table: LuaTable):
            PluginOption.Number {
            val bound = limits.maxOptionNumber
            val value = default.takeIf(LuaValue::isnumber)?.todouble()
                ?: invalid("number option '$key' needs a numeric default")
            val min = table.get("min").takeIf(LuaValue::isnumber)?.todouble() ?: 0.0
            val max = table.get("max").takeIf(LuaValue::isnumber)?.todouble() ?: bound
            if (!min.isFinite() || !max.isFinite() || min < -bound || max > bound || min > max) {
                invalid("number option '$key' needs finite bounds within ±$bound, low one first")
            }
            // Never clamped: a default the user could not have chosen would make the screen lie.
            if (!value.isFinite() || value < min || value > max) {
                invalid("number option '$key' defaults to $value, outside $min..$max")
            }
            return PluginOption.Number(
                key = key,
                label = label,
                default = value,
                min = min,
                max = max,
                integral = table.flag("integral")
            )
        }

        private fun choiceOption(key: String, label: Text, default: LuaValue, table: LuaTable):
            PluginOption.Choice {
            val offered = table.get("choices").asTable("option '$key' choices")
            val count = offered.length().capped("choices of option '$key'", limits.maxOptionChoices)
            if (count == 0) invalid("enum option '$key' offers nothing to choose")
            val alternatives = (1..count).map { index ->
                val alt = offered.get(index).asTable("choice of option '$key'")
                countNode()
                val value = alt.stringOrNull("value")
                    ?: invalid("choice $index of enum option '$key' needs a value")
                PluginOption.Choice.Alt(
                    value = value,
                    label = alt.get("label").takeUnless(LuaValue::isnil)
                        ?.let { textValue(it, "choice '$value' label") }
                        ?: Text(TextRef.Literal(value))
                )
            }
            if (alternatives.map(PluginOption.Choice.Alt::value).distinct().size != alternatives.size) {
                invalid("enum option '$key' offers the same value twice")
            }
            val answer = default.takeIf(LuaValue::isstring)?.tojstring()
                ?: invalid("enum option '$key' needs a default drawn from its choices")
            if (alternatives.none { it.value == answer }) {
                invalid("enum option '$key' defaults to '$answer', which it never offers")
            }
            return PluginOption.Choice(key = key, label = label, default = answer, choices = alternatives)
        }

        // ---- document ----------------------------------------------------

        fun document(value: LuaValue): ViewDocument {
            val table = value.asTable("document")
            table.requireKind("doc")
            only(table, setOf("title", "empty", "rows"), "document")
            return ViewDocument(
                title = table.textOrNull("title"),
                emptyText = table.textOrNull("empty"),
                rows = childrenOf(table.get("rows"), Parent.ROOT, 0, null, limits.maxLayoutItems)
            )
        }

        // ---- nodes -------------------------------------------------------

        private fun node(value: LuaValue, parent: Parent, depth: Int, spanMax: Int?): ViewNode {
            val table = value.asTable("node")
            if (depth > limits.maxDepth) tooLarge("node nesting", limits.maxDepth)
            val kind = table.kindOrNull() ?: invalid("a node needs a kind")
            val declared = allowedProps(kind)
                ?: invalid("unknown node kind '$kind', expected one of ${NODE_KINDS.joinToString(", ")}")
            val allowed = if (spanMax != null) declared + "span" else declared
            only(table, allowed + setOf("kind", "key"), kind)
            countNode()

            val key = table.stringOrNull("key")?.also {
                if (!it.matches(NODE_KEY)) {
                    invalid("node key '$it' must be lowercase letters, digits, '_' or '-'")
                }
            }
            val style = styleOf(table, allowed, spanMax)
            val children = table.get("children")

            return when (kind) {
                "list" -> NodeList(
                    key = key,
                    style = style,
                    sticky = table.flag("sticky"),
                    title = table.textOrNull("title"),
                    children = streamOf(table, parent, children, spanMax = null)
                )

                "grid" -> {
                    val columns = number(table, "columns", 1, limits.maxColumns, fallback = 2)
                    NodeGrid(
                        key = key,
                        style = style,
                        sticky = table.flag("sticky"),
                        title = table.textOrNull("title"),
                        columns = columns,
                        children = streamOf(table, parent, children, columns)
                    )
                }

                "row" -> NodeRow(key, style, false, childrenOf(children, Parent.INLINE, depth, spanMax, limits.maxChildren))
                "column" -> NodeColumn(key, style, false, childrenOf(children, Parent.INLINE, depth, spanMax, limits.maxChildren))
                "box" -> NodeBox(key, style, false, childrenOf(children, Parent.INLINE, depth, spanMax, limits.maxChildren))

                "card" -> {
                    // A card leads somewhere only when it names a verb. Without one it is a box, and a box
                    // that does nothing still must not pretend to be tappable.
                    val action = if (table.get("verb").isnil()) null else action(table)
                    if (action != null) countButton()
                    NodeCard(
                        key = key,
                        style = style,
                        sticky = false,
                        divider = token(table, "divider", DividerToken.entries, DividerToken.NONE)!!,
                        action = action,
                        children = childrenOf(children, Parent.INLINE, depth, spanMax, limits.maxChildren)
                    )
                }

                "button" -> {
                    countButton()
                    val action = action(table)
                    NodeButton(
                        key = key,
                        style = style,
                        sticky = false,
                        action = action,
                        label = table.textOrNull("label"),
                        icon = table.get("icon").icon("icon"),
                        children = childrenOf(children, Parent.INLINE, depth, spanMax, limits.maxChildren)
                    )
                }

                "text" -> NodeText(
                    key = key,
                    style = style,
                    sticky = false,
                    tier = token(table, "tier", TextTier.entries, TextTier.BODY)!!,
                    value = textContent(table)
                )

                "icon" -> NodeIcon(key, style, false, name = iconName(table))

                "chip" -> NodeChip(
                    key = key,
                    style = style,
                    sticky = false,
                    label = table.textOrNull("text"),
                    icon = table.get("icon").icon("icon")
                )

                "marker" -> NodeMarker(
                    key = key,
                    style = style,
                    sticky = false,
                    state = token(table, "state", Marker.entries, null)
                        ?: invalid("a marker names a state: ${words(Marker.entries)}"),
                    sourceId = table.messageId("from", "a marker")
                )

                "media" -> NodeMedia(key, style, false, table.messageId("from", "a media node"))

                "date" -> NodeDate(
                    key = key,
                    style = style,
                    sticky = false,
                    sourceId = table.messageId("from", "a date"),
                    dateStyle = token(table, "date", DateStyle.entries, DateStyle.DATE)!!,
                    tier = token(table, "tier", TextTier.entries, TextTier.CAPTION)!!
                )

                "rule" -> NodeRule(
                    key = key,
                    style = style,
                    sticky = false,
                    orientation = token(table, "dir", RuleOrientation.entries, RuleOrientation.HORIZONTAL)!!,
                    inset = table.flag("inset"),
                    solid = table.flag("solid")
                )

                // Room to place is the whole point of a gap, so a space that names no word for one means
                // the normal step rather than nothing at all.
                else -> NodeSpace(
                    key = key,
                    style = if (table.get("gap").isnil()) style.copy(gap = SpacingToken.NORMAL) else style,
                    sticky = false
                )
            }
        }

        /** The children of a `list` or a `grid`, which are hoisted into the document's one scrolling column. */
        private fun streamOf(
            table: LuaTable,
            parent: Parent,
            children: LuaValue,
            spanMax: Int?
        ): List<ViewNode> {
            if (parent != Parent.ROOT) {
                val kind = table.requireKind()
                invalid(
                    if (parent == Parent.STREAM) {
                        "a $kind cannot nest in another stream — its children are already rows of " +
                            "this document"
                    } else {
                        "a $kind must be a direct child of the document — a view mode scrolls one column, " +
                            "so use a column for a bounded stack"
                    }
                )
            }
            // A stream's children are rows, so they are one level of the tree below it and never deeper.
            return childrenOf(children, Parent.STREAM, 1, spanMax, limits.maxLayoutItems)
        }

        private fun childrenOf(
            value: LuaValue,
            parent: Parent,
            depth: Int,
            spanMax: Int?,
            limit: Int
        ): List<ViewNode> {
            if (value.isnil()) return emptyList()
            // The document's own list is `rows`; every other list is written under a node's `children`.
            val field = if (parent == Parent.ROOT) "rows" else "children"
            val table = value.asTable(field)
            val count = table.length().capped(field, limit)
            return (1..count).map { index -> node(table.get(index), parent, depth + 1, spanMax) }
        }

        private fun textContent(table: LuaTable): TextContent {
            val from = table.get("from")
            val text = table.get("text")
            val hasFrom = !from.isnil()
            val hasText = !text.isnil()
            return when {
                hasFrom && hasText -> invalid("a text node names both 'text' and 'from'")
                !hasFrom && !hasText -> invalid("a text node needs 'text' or a message in 'from'")
                hasFrom -> TextContent.FromMessage(
                    sourceId = table.messageId("from", "a text node"),
                    maxLines = lines(table)
                )

                else -> TextContent.Static(textValue(text, "text"), lines(table))
            }
        }

        private fun lines(table: LuaTable): Int? {
            val value = table.get("lines")
            if (value.isnil()) return null
            if (!value.isnumber()) invalid("'lines' must be a number between 1 and ${limits.maxLines}")
            return value.toint().coerceIn(1, limits.maxLines)
        }

        /**
         * What a button may ask the host to do. Nothing here runs plugin code: a verb picks one of five
         * closed behaviours, and each takes exactly the fields it needs.
         */
        private fun action(table: LuaTable): HostAction {
            val verb = table.stringOrNull("verb")?.lowercase()
                ?: invalid("a button needs a verb: copy, share, open, scroll_to or inert")
            return when (verb) {
                "copy" -> HostAction.Copy(table.messageId("from", "a copy button"))
                "share" -> HostAction.Share(table.messageId("from", "a share button"))
                "open" -> HostAction.Open(
                    OpenTarget(
                        pluginId = table.nameOrNull("plugin") ?: pluginId,
                        focusId = table.nameOrNull("focus").orEmpty()
                    )
                )

                "scroll_to" -> HostAction.ScrollTo(table.messageId("target", "a scroll_to button"))
                "inert" -> HostAction.Inert
                else -> invalid("unknown verb '$verb', expected copy, share, open, scroll_to or inert")
            }
        }

        /**
         * An icon: `asset:` plus a vector this package ships. A plugin names nothing else — not one of the
         * app's drawables, and no glyph for a verb it did not choose to draw — so an absent `icon` is an
         * action with a label and no art. A plugin asset keeps only its name: the renderer resolves it
         * against the package that produced the document, so no plugin can point into another one's files.
         */
        private fun LuaValue.icon(field: String): IconRef? = when {
            isWord() -> iconRef(tojstring())
            isnil() -> null
            else -> invalid("'$field' must be an icon name")
        }

        /**
         * The glyph a package wears in the chat menu. It is spelled exactly like a node's `icon`, so the
         * menu can show art the plugin shipped. A package that ships none wears the app's own placeholder,
         * which is the app drawing its own list rather than a plugin naming one of the app's drawables.
         */
        fun manifestIcon(value: LuaValue): IconRef? = value.icon("icon")

        /** The name an `icon` node draws, which is the whole reason the node exists. */
        private fun iconName(table: LuaTable): IconRef =
            table.get("name").takeIf { it.isWord() }?.tojstring()?.let(::iconRef)
                ?: invalid("an icon needs a 'name' this package ships as assets/<name>.svg")

        /**
         * Whether a name is spelled like a plugin asset. Nothing here asks whether the package actually
         * holds that file: a manifest's glyph is proven by the importer, which still has the whole archive,
         * while a node's glyph is not chosen until a journal has been read, so the renderer's placeholder is
         * the only answer available for it.
         */
        private fun iconRef(raw: String): IconRef {
            if (!raw.startsWith(ASSET_PREFIX)) {
                invalid("icon '$raw' must be 'asset:' plus a vector this package ships itself")
            }
            val name = raw.removePrefix(ASSET_PREFIX)
            if (!name.matches(PackageLimits.ASSET_NAME)) {
                invalid("asset icon '$raw' must name a file this package ships as assets/<name>.svg")
            }
            return IconRef(name)
        }

        // ---- style -------------------------------------------------------

        /**
         * The properties one kind accepts, and therefore the only words that can reach [NodeStyle] for it.
         * Numbers are legal on four structural properties only, so there is nowhere a dp could go.
         */
        private fun allowedProps(kind: String): Set<String>? = when (kind) {
            "list" -> setOf("children", "title", "sticky", "gap", "pad", "surface", "shape")
            "grid" -> setOf("children", "title", "sticky", "gap", "pad", "surface", "shape", "columns")
            "row", "column" -> setOf(
                "children", "gap", "pad", "align", "justify", "flex", "fit",
                "surface", "shape", "accent", "tone"
            ) + PAD_EDGES

            // A box overlays its children, so it places them and gives them room; spacing them apart is
            // what a row or a column is for.
            "box" -> setOf("children", "pad", "place", "flex", "fit", "surface", "shape", "accent", "tone") +
                PAD_EDGES

            // A card frames itself. It takes the interactive words because a box that leads somewhere is
            // the point of one, and it takes no label or icon because its content is its children.
            "card" -> setOf(
                "children", "verb", "from", "target", "plugin", "focus", "divider",
                "gap", "pad", "align", "justify", "flex", "fit", "surface", "shape", "accent", "tone"
            ) + PAD_EDGES

            "button" -> setOf(
                "children", "verb", "from", "target", "plugin", "focus", "label", "icon",
                "gap", "pad", "align", "justify", "flex", "fit", "surface", "shape", "accent", "tone", "size"
            ) + PAD_EDGES

            "text" -> setOf(
                "text", "from", "lines", "tier", "flex", "pad", "surface", "shape", "tone", "accent",
                "size", "weight"
            ) + PAD_EDGES

            "icon" -> setOf("name", "size", "pad", "surface", "shape", "accent", "tone", "flex")
            "chip" -> setOf("text", "icon", "gap", "size", "pad", "shape", "tone", "accent", "flex", "weight")
            "marker" -> setOf("state", "from", "size", "shape", "tone", "flex")

            // `size` on a media node picks how much of the message's attachments are shown: compact is one
            // line saying the message carries something, which the renderer decides from the real message.
            "media" -> setOf("from", "flex", "size", "pad", "tone", "accent") + PAD_EDGES
            "date" -> setOf("from", "date", "tier", "tone", "flex", "size", "weight") + PAD_EDGES
            "rule" -> setOf("dir", "inset", "solid", "accent", "pad") + PAD_EDGES
            "space" -> setOf("gap", "flex")
            else -> null
        }

        private fun styleOf(table: LuaTable, allowed: Set<String>, spanMax: Int?): NodeStyle {
            var style = NodeStyle()
            if ("gap" in allowed) style = style.copy(gap = token(table, "gap", SpacingToken.entries, SpacingToken.NONE)!!)
            if ("pad" in allowed) style = style.copy(pad = token(table, "pad", SpacingToken.entries, SpacingToken.NONE)!!)
            if ("pad_start" in allowed) style = style.copy(padStart = token(table, "pad_start", SpacingToken.entries, null))
            if ("pad_top" in allowed) style = style.copy(padTop = token(table, "pad_top", SpacingToken.entries, null))
            if ("pad_end" in allowed) style = style.copy(padEnd = token(table, "pad_end", SpacingToken.entries, null))
            if ("pad_bottom" in allowed) style = style.copy(padBottom = token(table, "pad_bottom", SpacingToken.entries, null))
            if ("align" in allowed) style = style.copy(align = token(table, "align", AlignToken.entries, AlignToken.START)!!)
            if ("justify" in allowed) style = style.copy(justify = token(table, "justify", JustifyToken.entries, JustifyToken.START)!!)
            if ("place" in allowed) style = style.copy(place = token(table, "place", PlaceToken.entries, PlaceToken.TOP_START)!!)
            if ("fit" in allowed) style = style.copy(fit = token(table, "fit", FitToken.entries, FitToken.FILL)!!)
            if ("surface" in allowed) style = style.copy(surface = token(table, "surface", SurfaceToken.entries, SurfaceToken.NONE)!!)
            if ("shape" in allowed) style = style.copy(shape = token(table, "shape", ShapeToken.entries, ShapeToken.ROUNDED)!!)
            if ("accent" in allowed) style = style.copy(accent = token(table, "accent", AccentToken.entries, AccentToken.OUTLINE_VARIANT)!!)
            if ("tone" in allowed) style = style.copy(tone = token(table, "tone", ToneToken.entries, ToneToken.DEFAULT)!!)
            if ("size" in allowed) style = style.copy(size = token(table, "size", SizeToken.entries, SizeToken.NORMAL)!!)
            if ("weight" in allowed) style = style.copy(weight = token(table, "weight", WeightToken.entries, null))
            if ("flex" in allowed) style = style.copy(flex = number(table, "flex", 0, limits.maxFlex, fallback = 0))
            if ("span" in allowed) style = style.copy(span = number(table, "span", 1, spanMax ?: 1, fallback = 1))
            return style
        }

        /**
         * Reads one token word. A number there is a load error, and so is a string that looks like a
         * dimension or a colour: the renderer owns sizes and colours, and a plugin that spells one gets
         * to hear why rather than watch it vanish.
         */
        private fun <T : Enum<T>> token(
            table: LuaTable,
            name: String,
            values: List<T>,
            fallback: T?
        ): T? {
            val value = table.get(name)
            if (value.isnil()) return fallback
            if (!value.isWord()) invalid("'$name' must be a word the renderer knows, got ${value.typename()}")
            val raw = value.tojstring()
            if (raw.contains(DIMENSION) || raw.contains(COLOR)) {
                invalid("'$name' takes a token word — the renderer owns every dimension and colour")
            }
            return values.firstOrNull { it.name.lowercase() == raw.lowercase() }
                ?: invalid("unknown $name '$raw', expected one of ${words(values)}")
        }

        private fun words(values: List<Enum<*>>): String =
            values.joinToString(", ") { it.name.lowercase() }

        private fun number(table: LuaTable, name: String, min: Int, max: Int, fallback: Int): Int {
            val value = table.get(name)
            if (value.isnil()) return fallback
            if (!value.isnumber()) invalid("'$name' must be a number between $min and $max")
            return value.toint().coerceIn(min, max)
        }

        // ---- text --------------------------------------------------------

        /** A plugin label, whether it came from a document node or from the manifest. */
        fun textValue(value: LuaValue, field: String): Text = when {
            value.isnumber() -> Text(TextRef.Literal(value.tojstring().cut()))
            value.isstring() -> Text(textRef(value.tojstring().cut()))
            value.istable() -> structuredText(value.asTable(field))
            else -> invalid("'$field' must be text, a number or a table")
        }

        private fun LuaTable.textOrNull(name: String): Text? = when (val value = get(name)) {
            LuaValue.NIL, LuaValue.NONE -> null
            else -> textValue(value, name)
        }

        private fun structuredText(table: LuaTable): Text {
            countNode()
            only(table, setOf("text", "i18n", "args"), "text")
            val i18n = table.get("i18n")
            val ref = if (i18n.istable()) {
                localized(i18n.asTable("i18n"))
            } else {
                textRef(table.requireString("text").cut())
            }
            val args = table.get("args").takeIf { it.istable() }
                ?.let { argSequence(it.asTable("args")) }
                ?: emptyList()
            return Text(ref, args)
        }

        private fun argSequence(table: LuaTable): List<TextArg> {
            val count = table.length().capped("text arguments", MAX_ARGS)
            return (1..count).map { index -> arg(table.get(index)) }
        }

        private fun arg(value: LuaValue): TextArg {
            countNode()
            return when {
                value.isnumber() -> TextArg.Number(value.tolong())
                value.isstring() -> TextArg.Literal(value.tojstring().cut())
                value.istable() -> {
                    val table = value.asTable("timestamp argument")
                    only(table, setOf("ts", "date"), "timestamp")
                    TextArg.Timestamp(
                        sourceId = table.messageId("ts", "a timestamp"),
                        style = token(table, "date", DateStyle.entries, DateStyle.DATE)!!
                    )
                }

                else -> invalid("a text argument must be a number, string or timestamp")
            }
        }

        private fun localized(table: LuaTable): TextRef.Localized {
            val entries = linkedMapOf<String, String>()
            var key = LuaValue.NIL
            while (entries.size < limits.maxListLength) {
                val pair = table.next(key)
                val next = pair.arg(1)
                if (next.isnil()) break
                key = next
                val value = pair.arg(2)
                if (!next.isWord() || !value.isWord()) {
                    invalid("i18n entries map a language code to a string")
                }
                entries[next.tojstring()] = value.tojstring().cut()
            }
            if (entries.size >= limits.maxListLength) tooLarge("i18n entries", limits.maxListLength)
            return TextRef.Localized(entries)
        }

        /**
         * A package's own words, or nothing at all: the app's string table is not a plugin's to name. A
         * label is either plain text or an `i18n` table of one string per language, which the renderer
         * reads in the user's locale.
         */
        private fun textRef(raw: String): TextRef {
            if (raw.startsWith(RESOURCE_PREFIX)) {
                invalid(
                    "'$raw' names the app's own strings, which a plugin cannot reach — " +
                        "write the text itself, or a table of i18n translations"
                )
            }
            return TextRef.Literal(raw)
        }

        // ---- plumbing ----------------------------------------------------

        /**
         * Every property a node carries has to be one its kind knows. A typo used to fall through to a
         * quietly plain card; with no widget layer left to absorb it, it is a load error naming the kind.
         */
        private fun only(table: LuaTable, allowed: Set<String>, what: String) {
            var key = LuaValue.NIL
            while (true) {
                val pair = table.next(key)
                val next = pair.arg(1)
                if (next.isnil()) return
                key = next
                if (!next.isstring()) invalid("a $what holds named properties, not a value at index $next")
                val name = next.tojstring()
                if (name != "kind" && name !in allowed) invalid("unknown property '$name' on a $what")
            }
        }

        /**
         * A message id. Scripts hand ids over as strings or as numbers, and their shape is whatever the
         * journal already said, so this only insists that one exists.
         */
        private fun LuaTable.messageId(name: String, what: String): String =
            nameOrNull(name)?.cut() ?: invalid("$what needs a '$name' message id")

        /** An id or an id-like name, which a script may write as either a string or a number. */
        private fun LuaTable.nameOrNull(name: String): String? =
            get(name).takeIf { it.isstring() || it.isnumber() }?.tojstring()

        private fun LuaValue.asTable(what: String): LuaTable =
            this as? LuaTable ?: invalid("$what must be a table, got ${typename()}")

        private fun LuaTable.kindOrNull(): String? = get("kind").takeIf { it.isstring() }?.tojstring()

        private fun LuaTable.requireKind(): String = kindOrNull() ?: invalid("a node needs a kind")

        private fun LuaTable.requireKind(expected: String) {
            val kind = kindOrNull()
            if (kind != null && kind != expected) invalid("expected kind '$expected', got '$kind'")
        }

        private fun LuaTable.requireString(name: String): String =
            stringOrNull(name) ?: get(name).takeIf { it.isnumber() }?.tojstring()
                ?: invalid("'$name' is required")

        private fun LuaTable.stringOrNull(name: String): String? =
            get(name).takeIf { it.isstring() }?.tojstring()

        /** A yes-or-no property. A script that writes `inset = "yes"` means it, so it is told the word failed. */
        private fun LuaTable.flag(name: String): Boolean {
            val value = get(name)
            if (value.isnil()) return false
            if (!value.isboolean()) invalid("'$name' must be true or false, got ${value.typename()}")
            return value.toboolean()
        }

        private fun Int.capped(what: String, limit: Int): Int {
            if (this > limit) tooLarge(what, limit)
            return this
        }

        private fun countNode() {
            if (++nodes > limits.maxNodes) tooLarge("document nodes", limits.maxNodes)
        }

        private fun countButton() {
            if (++buttons > limits.maxButtons) tooLarge("buttons", limits.maxButtons)
        }

        private fun String.cut(): String =
            if (length > limits.maxTextLength) take(limits.maxTextLength) else this

        /**
         * Whether a value was written as a word. LuaJ counts a number as a string because Lua coerces one
         * in `tostring`, so everywhere the grammar wants a token, a name or a translation has to ask this
         * instead — otherwise `pad = 12` arrives as the word "12" and only fails by accident.
         */
        private fun LuaValue.isWord(): Boolean = typename() == "string"

        private fun invalid(reason: String): Nothing =
            throw CoercionFailure(PluginError.InvalidDocument(pluginId, reason))

        private fun tooLarge(what: String, limit: Int): Nothing =
            throw CoercionFailure(PluginError.TooLarge(pluginId, what, limit))
    }
}
