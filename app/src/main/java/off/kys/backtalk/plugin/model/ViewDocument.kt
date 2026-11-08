package off.kys.backtalk.plugin.model

/** A view mode: whatever the plugin returns, the native renderer draws it and never runs its code. */
data class ViewDocument(
    val title: Text?,
    val emptyText: Text?,
    val body: List<Layout>
)

sealed interface Layout {
    data class Feed(val items: List<Card>) : Layout

    /** One conversation: the first card is the head, the rest are replies hanging off it. */
    data class Thread(val items: List<Card>) : Layout

    data class Grid(val items: List<Card>, val columns: Int) : Layout

    data class Timeline(val groups: List<TimelineGroup>) : Layout
}

data class TimelineGroup(val title: Text?, val items: List<Card>)

enum class CardVariant { FEED, DETAIL_HEAD, DETAIL_REPLY, CELL }

enum class Avatar { PERSON_PRIMARY, PERSON_SECONDARY, NONE }

enum class TextTier { BODY, HEADLINE }

/**
 * A row of a view mode. Everything that must stay correct for the user's locale or privacy rules is
 * resolved natively from [TextBlock], [MediaBlock] and [QuotedBlock] source ids, not from plugin text.
 */
data class Card(
    val id: String,
    val variant: CardVariant,
    val avatar: Avatar,
    val title: Text?,
    val subtitle: Text?,
    val connector: Boolean,
    val divider: Boolean,
    val text: TextBlock?,
    val media: MediaBlock?,
    val quoted: QuotedBlock?,
    val badge: Text?,
    val actions: List<ActionItem>,
    val onClick: OpenTarget?
)

/** The visible body text of a message, with the caption suppression rule applied by the renderer. */
data class TextBlock(val sourceId: String, val maxLines: Int?, val tier: TextTier)

/** Images and the voice bubble of a message, including playback wiring. */
data class MediaBlock(val sourceId: String)

data class QuotedBlock(val sourceId: String, val replyCount: Long?, val onClick: OpenTarget?)

data class OpenTarget(val pluginId: String, val focusId: String)

sealed interface ActionItem {
    val icon: String
    val label: Text?

    data class Label(override val icon: String, override val label: Text?) : ActionItem

    data class Copy(
        override val icon: String,
        override val label: Text?,
        val sourceId: String
    ) : ActionItem

    data class Share(
        override val icon: String,
        override val label: Text?,
        val sourceId: String
    ) : ActionItem

    data class Open(
        override val icon: String,
        override val label: Text?,
        val target: OpenTarget
    ) : ActionItem
}
