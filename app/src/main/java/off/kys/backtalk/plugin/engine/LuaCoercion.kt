package off.kys.backtalk.plugin.engine

import off.kys.backtalk.plugin.api.ApiLimits
import off.kys.backtalk.plugin.model.ActionItem
import off.kys.backtalk.plugin.model.AccentToken
import off.kys.backtalk.plugin.model.AlignToken
import off.kys.backtalk.plugin.model.Appearance
import off.kys.backtalk.plugin.model.Avatar
import off.kys.backtalk.plugin.model.Card
import off.kys.backtalk.plugin.model.CardVariant
import off.kys.backtalk.plugin.model.DateStyle
import off.kys.backtalk.plugin.model.DensityToken
import off.kys.backtalk.plugin.model.DividerToken
import off.kys.backtalk.plugin.model.Layout
import off.kys.backtalk.plugin.model.Marker
import off.kys.backtalk.plugin.model.MediaBlock
import off.kys.backtalk.plugin.model.OpenTarget
import off.kys.backtalk.plugin.model.PluginError
import off.kys.backtalk.plugin.model.PluginIcons
import off.kys.backtalk.plugin.model.PluginManifest
import off.kys.backtalk.plugin.model.PluginOption
import off.kys.backtalk.plugin.model.QuotedBlock
import off.kys.backtalk.plugin.model.ShapeToken
import off.kys.backtalk.plugin.model.SizeToken
import off.kys.backtalk.plugin.model.SurfaceToken
import off.kys.backtalk.plugin.model.Text
import off.kys.backtalk.plugin.model.TextArg
import off.kys.backtalk.plugin.model.TextBlock
import off.kys.backtalk.plugin.model.TextRef
import off.kys.backtalk.plugin.model.TextTier
import off.kys.backtalk.plugin.model.TimelineGroup
import off.kys.backtalk.plugin.model.ToneToken
import off.kys.backtalk.plugin.model.ViewDocument
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

/**
 * The only bridge from Lua to Kotlin. Every value the runtime hands back is treated as untrusted
 * input: kinds are whitelisted, values are type checked, and node, item and string counts are capped,
 * so a hostile or buggy script cannot make the renderer build an unbounded tree.
 */
object LuaCoercion {

    /** The one plugin API this build speaks. Nothing shipped a script against another version. */
    const val API_VERSION = 2

    private const val RESOURCE_PREFIX = "@string/"
    private const val MAX_ARGS = 4
    private val ID_PATTERN = Regex("[a-z0-9][a-z0-9_-]{0,39}")
    private val RESOURCE_KEY = Regex("[A-Za-z][A-Za-z0-9_]{0,63}")
    private val OPTION_KEY = Regex("[a-z][a-z0-9_]{0,31}")

    /**
     * @param pluginId the id the plugin is stored under.
     * @param enforceId whether `meta.id` has to agree with it. An import is read before it is filed
     * away, so there the id inside the script is the one that counts.
     */
    fun manifest(
        meta: LuaValue,
        pluginId: String,
        limits: ApiLimits = ApiLimits(),
        enforceId: Boolean = true
    ): PluginResult<PluginManifest> {
        fun invalid(reason: String) =
            PluginResult.Failure(PluginError.InvalidManifest(pluginId, reason))

        val table = meta as? LuaTable ?: return invalid("the plugin has no meta table")
        fun string(name: String): String? = table.get(name).takeIf { it.isstring() }?.tojstring()

        val id = string("id") ?: return invalid("meta.id is required")
        if (!id.matches(ID_PATTERN)) {
            return invalid("meta.id '$id' must be lowercase letters, digits, '_' or '-'")
        }
        val titleValue = table.get("title")
        if (titleValue.isnil()) return invalid("meta.title is required")
        val apiVersion = table.get("apiVersion").takeIf { it.isnumber() }?.toint() ?: API_VERSION
        if (apiVersion != API_VERSION) {
            return invalid("plugin requires apiVersion $apiVersion, this build speaks $API_VERSION")
        }
        if (enforceId && id != pluginId) {
            return invalid("meta.id '$id' does not match '$pluginId'")
        }

        // A menu label may name a string resource, be a literal, or carry the plugin's own
        // translations, so it is read with the same care as the text of a document.
        val reader = Reader(id, limits)
        return try {
            PluginResult.Success(
                PluginManifest(
                    id = id,
                    title = reader.textValue(titleValue, "meta.title"),
                    icon = string("icon") ?: PluginIcons.DEFAULT,
                    order = table.get("order").takeIf { it.isnumber() }?.toint() ?: 100,
                    enabledByDefault = table.get("enabledByDefault").takeIf { it.isboolean() }
                        ?.toboolean() ?: true,
                    apiVersion = apiVersion,
                    description = table.get("description").takeUnless(LuaValue::isnil)
                        ?.let { reader.textValue(it, "meta.description") },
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

    private class Reader(private val pluginId: String, private val limits: ApiLimits) {

        private var nodes = 0

        /**
         * The settings a plugin offers the user, read from `meta.options`. A half-parsed declaration would
         * make the options screen, the stored answer and the script disagree about what a key holds, so any
         * defect here invalidates the whole manifest rather than dropping one option quietly.
         */
        fun options(value: LuaValue): List<PluginOption> {
            val table = value.asTable("meta.options")
            val count = table.length().capped("options", limits.maxOptionsPerPlugin)
            val declared = (1..count).map { index -> option(table.get(index).asTable("option")) }
            val keys = declared.map(PluginOption::key)
            keys.groupingBy { it }.eachCount().entries.firstOrNull { it.value > 1 }
                ?.let { invalid("duplicate option key '${it.key}'") }
            return declared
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
                integral = table.boolOrNull("integral", false)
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

        fun document(value: LuaValue): ViewDocument {
            val table = value.asTable("document")
            table.requireKind("doc")
            return ViewDocument(
                title = table.textOrNull("title"),
                emptyText = table.textOrNull("empty"),
                body = table.get("body").let { body ->
                    if (body.isnil()) emptyList() else layoutSequence(body.asTable("body"))
                }
            )
        }

        private fun layoutSequence(body: LuaTable): List<Layout> {
            val count = body.length().capped("body entries", limits.maxLayoutItems)
            return (1..count).map { index -> layout(body.get(index)) }
        }

        private fun layout(value: LuaValue): Layout {
            val table = value.asTable("layout")
            countNode()
            val title = table.textOrNull("title")
            val sticky = table.boolOrNull("sticky", false)
            return when (table.requireKind()) {
                "list" -> Layout.Feed(cards(table, CardVariant.FEED), title, sticky)
                "thread" -> Layout.Thread(
                    items = cards(table, CardVariant.DETAIL_REPLY, CardVariant.DETAIL_HEAD),
                    title = title,
                    sticky = sticky
                )

                "grid" -> Layout.Grid(
                    items = cards(table, CardVariant.CELL),
                    columns = table.intOrNull("columns", 2, 1, 6),
                    title = title,
                    sticky = sticky
                )

                "timeline" -> Layout.Timeline(timelineGroups(table), title, sticky)
                else -> invalid("unknown layout kind '${table.kindOrNull()}'")
            }
        }

        private fun timelineGroups(table: LuaTable): List<TimelineGroup> {
            val groups = table.get("groups").asTable("timeline groups")
            val count = groups.length().capped("timeline groups", limits.maxLayoutItems)
            return (1..count).map { index ->
                val group = groups.get(index).asTable("timeline group")
                countNode()
                TimelineGroup(
                    title = group.textOrNull("title"),
                    sticky = group.boolOrNull("sticky", false),
                    items = cards(group, CardVariant.FEED)
                )
            }
        }

        private fun cards(
            table: LuaTable,
            variant: CardVariant,
            headVariant: CardVariant? = null
        ): List<Card> {
            val items = table.get("items").asTable("items")
            val count = items.length().capped("cards", limits.maxLayoutItems)
            return (1..count).map { index ->
                card(items.get(index), headVariant?.takeIf { index == 1 } ?: variant)
            }
        }

        private fun card(value: LuaValue, variant: CardVariant): Card {
            val table = value.asTable("card")
            countNode()
            val resolved = table.stringOrNull("variant")?.let { variantOf(it) } ?: variant
            val defaults = Defaults.of(resolved)
            return Card(
                id = table.requireString("id"),
                variant = resolved,
                avatar = avatarOf(table.stringOrNull("avatar") ?: defaults.avatar),
                appearance = table.get("appearance").takeIf { it.istable() }
                    ?.let { appearance(it.asTable("appearance")) },
                markers = markers(table),
                title = table.textOrNull("title"),
                subtitle = table.textOrNull("subtitle"),
                connector = table.boolOrNull("connector", defaults.connector),
                divider = table.boolOrNull("divider", defaults.divider),
                text = table.blockOrNull("text")?.let { textBlock(it) },
                media = table.blockOrNull("media")?.let { mediaBlock(it) },
                quoted = table.blockOrNull("quoted")?.let { quoted(it) },
                badge = table.textOrNull("badge"),
                actions = actions(table),
                onClick = table.get("onClick").takeIf { it.istable() }?.let { open(it.asTable("onClick")) }
            )
        }

        private fun textBlock(table: LuaTable): TextBlock {
            table.requireKind("text")
            countNode()
            return TextBlock(
                sourceId = table.requireString("from"),
                maxLines = table.get("maxLines").takeIf { it.isnumber() }?.toint()?.coerceIn(1, 40),
                tier = tierOf(table.stringOrNull("style") ?: "body")
            )
        }

        private fun mediaBlock(table: LuaTable): MediaBlock {
            table.requireKind("media")
            countNode()
            return MediaBlock(table.requireString("from"))
        }

        private fun quoted(table: LuaTable): QuotedBlock {
            table.requireKind("quoted")
            countNode()
            return QuotedBlock(
                sourceId = table.requireString("from"),
                replyCount = table.get("replyCount").takeIf { it.isnumber() }
                    ?.tolong()?.coerceIn(0, MAX_REPLY_COUNT),
                author = table.textOrNull("author"),
                caption = table.textOrNull("caption"),
                onClick = table.get("onClick").takeIf { it.istable() }
                    ?.let { open(it.asTable("quoted onClick")) }
            )
        }

        private fun actions(table: LuaTable): List<ActionItem> {
            val raw = table.get("actions")
            if (!raw.istable()) return emptyList()
            val items = raw.asTable("actions")
            val count = items.length().capped("actions", limits.maxActionsPerCard)
            return (1..count).map { index -> action(items.get(index).asTable("action")) }
        }

        private fun action(table: LuaTable): ActionItem {
            countNode()
            val label = table.textOrNull("label")
            return when (val kind = table.requireString("act")) {
                "label" -> ActionItem.Label(icon(table, PluginIcons.CHAT), label)
                "copy" -> ActionItem.Copy(icon(table, PluginIcons.COPY), label, table.requireString("from"))
                "share" -> ActionItem.Share(icon(table, PluginIcons.SHARE), label, table.requireString("from"))
                "open" -> ActionItem.Open(icon(table, PluginIcons.CHAT), label, open(table))
                "scroll_to" ->
                    ActionItem.ScrollTo(icon(table, PluginIcons.SCROLL), label, table.requireString("target"))
                else -> invalid("unknown action '$kind'")
            }
        }

        private fun icon(table: LuaTable, fallback: String) =
            table.stringOrNull("icon") ?: fallback

        /** An `open` that names no focus points at the plugin's own feed. */
        private fun open(table: LuaTable): OpenTarget = OpenTarget(
            pluginId = table.stringOrNull("plugin") ?: pluginId,
            focusId = table.stringOrNull("focus").orEmpty()
        )

        /** A plugin label, whether it came from a document field or from `meta`. */
        fun textValue(value: LuaValue, field: String): Text = when {
            value.isnumber() -> Text(TextRef.Literal(value.tojstring().cut()))
            value.isstring() -> Text(textRef(value.tojstring().cut(), pluginId))
            value.istable() -> structuredText(value.asTable(field))
            else -> invalid("'$field' must be text, a number or a table")
        }

        private fun LuaTable.textOrNull(name: String): Text? = when (val value = get(name)) {
            LuaValue.NIL, LuaValue.NONE -> null
            else -> textValue(value, name)
        }

        private fun structuredText(table: LuaTable): Text {
            countNode()
            val i18n = table.get("i18n")
            val ref = if (i18n.istable()) {
                localized(i18n.asTable("i18n"))
            } else {
                textRef(table.requireString("text").cut(), pluginId)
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
                    TextArg.Timestamp(
                        sourceId = table.requireString("ts"),
                        style = dateOf(table.stringOrNull("date") ?: "date")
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
                entries[next.checkjstring()] = pair.arg(2).checkjstring().cut()
            }
            if (entries.size >= limits.maxListLength) tooLarge("i18n entries", limits.maxListLength)
            return TextRef.Localized(entries)
        }

        private fun variantOf(name: String): CardVariant = when (name) {
            "feed" -> CardVariant.FEED
            "head" -> CardVariant.DETAIL_HEAD
            "reply" -> CardVariant.DETAIL_REPLY
            "cell" -> CardVariant.CELL
            else -> invalid("unknown card variant '$name'")
        }

        private fun avatarOf(name: String): Avatar = when (name) {
            "primary" -> Avatar.PERSON_PRIMARY
            "secondary" -> Avatar.PERSON_SECONDARY
            "none" -> Avatar.NONE
            else -> invalid("unknown avatar '$name'")
        }

        private fun tierOf(name: String): TextTier = when (name) {
            "headline" -> TextTier.HEADLINE
            "lead" -> TextTier.LEAD
            "caption" -> TextTier.CAPTION
            "body" -> TextTier.BODY
            else -> invalid("unknown text style '$name'")
        }

        /**
         * A card's look, read as words from a closed list. Nothing here is a colour or a size: the
         * renderer owns those, and an unknown word is a load error rather than a silently plain card.
         */
        private fun appearance(value: LuaValue): Appearance {
            val table = value.asTable("appearance")
            countNode()
            return Appearance(
                surface = table.token("surface")?.let { tokenOf(it, SurfaceToken.entries, "surface") },
                accent = table.token("accent")?.let { tokenOf(it, AccentToken.entries, "accent") },
                tone = table.token("tone")?.let { tokenOf(it, ToneToken.entries, "tone") },
                size = table.token("size")?.let { tokenOf(it, SizeToken.entries, "size") },
                density = table.token("density")?.let { tokenOf(it, DensityToken.entries, "density") },
                shape = table.token("shape")?.let { tokenOf(it, ShapeToken.entries, "shape") },
                align = table.token("align")?.let { tokenOf(it, AlignToken.entries, "align") },
                divider = table.token("divider")?.let { tokenOf(it, DividerToken.entries, "divider") }
            )
        }

        private fun LuaTable.token(name: String): String? =
            get(name).takeIf { it.isstring() }?.tojstring()?.lowercase()

        /**
         * The states a card claims. Names are the only thing a plugin may say here, and a set keeps a
         * script from listing the same marker twice to get two chips.
         */
        private fun markers(table: LuaTable): List<Marker> {
            val value = table.get("markers")
            if (value.isnil()) return emptyList()
            val list = value.asTable("markers")
            countNode()
            val count = list.length().capped("markers", limits.maxListLength)
            return (1..count).map { index ->
                val name = list.get(index).takeIf { it.isstring() }?.tojstring()?.lowercase()
                    ?: invalid("a marker must be a name")
                tokenOf(name, Marker.entries, "marker")
            }.distinct()
        }

        private fun <T : Enum<T>> tokenOf(name: String, values: List<T>, what: String): T =
            values.firstOrNull { it.name.lowercase() == name }
                ?: invalid("unknown $what '$name', expected one of ${values.joinToString { it.name.lowercase() }}")

        private fun dateOf(name: String): DateStyle = when (name) {
            "date" -> DateStyle.DATE
            "time" -> DateStyle.TIME
            "full" -> DateStyle.FULL
            else -> invalid("unknown date style '$name'")
        }

        private fun LuaValue.asTable(what: String): LuaTable =
            this as? LuaTable ?: invalid("$what must be a table, got ${typename()}")

        private fun LuaTable.blockOrNull(name: String): LuaTable? =
            get(name).takeIf { it.istable() }?.asTable(name)

        private fun LuaTable.kindOrNull(): String? = get("kind").takeIf { it.isstring() }?.tojstring()

        private fun LuaTable.requireKind(expected: String) {
            val kind = kindOrNull()
            if (kind != null && kind != expected) {
                invalid("expected kind '$expected', got '$kind'")
            }
        }

        private fun LuaTable.requireKind(): String = kindOrNull()
            ?: invalid("a layout needs a kind")

        private fun LuaTable.requireString(name: String): String =
            stringOrNull(name) ?: get(name).takeIf { it.isnumber() }?.tojstring()
                ?: invalid("'$name' is required in a $pluginId card")

        private fun LuaTable.stringOrNull(name: String): String? =
            get(name).takeIf { it.isstring() }?.tojstring()

        private fun LuaTable.boolOrNull(name: String, fallback: Boolean): Boolean =
            get(name).takeIf { it.isboolean() }?.toboolean() ?: fallback

        private fun LuaTable.intOrNull(name: String, fallback: Int, min: Int, max: Int): Int =
            get(name).takeIf { it.isnumber() }?.toint()?.coerceIn(min, max) ?: fallback

        private fun Int.capped(what: String, limit: Int): Int {
            if (this > limit) tooLarge(what, limit)
            return this
        }

        private fun countNode() {
            if (++nodes > limits.maxNodes) tooLarge("document nodes", limits.maxNodes)
        }

        private fun String.cut(): String =
            if (length > limits.maxTextLength) take(limits.maxTextLength) else this

        private fun invalid(reason: String): Nothing =
            throw CoercionFailure(PluginError.InvalidDocument(pluginId, reason))

        private fun tooLarge(what: String, limit: Int): Nothing =
            throw CoercionFailure(PluginError.TooLarge(pluginId, what, limit))

        private companion object {
            const val MAX_REPLY_COUNT = 1_000_000L
        }
    }

    /** Labels are either app string resources or the plugin's own text. */
    private fun textRef(raw: String, pluginId: String): TextRef =
        if (raw.startsWith(RESOURCE_PREFIX)) {
            val key = raw.removePrefix(RESOURCE_PREFIX)
            if (!key.matches(RESOURCE_KEY)) {
                throw CoercionFailure(PluginError.InvalidDocument(pluginId, "bad string key '$raw'"))
            }
            TextRef.Res(key)
        } else {
            TextRef.Literal(raw)
        }

    /** Renderer defaults per card variant, so plugins stay terse. */
    private data class Defaults(val avatar: String, val connector: Boolean, val divider: Boolean) {
        companion object {
            fun of(variant: CardVariant) = when (variant) {
                CardVariant.FEED -> Defaults("primary", false, true)
                CardVariant.DETAIL_HEAD -> Defaults("primary", false, true)
                CardVariant.DETAIL_REPLY -> Defaults("secondary", true, false)
                CardVariant.CELL -> Defaults("none", false, false)
            }
        }
    }
}
