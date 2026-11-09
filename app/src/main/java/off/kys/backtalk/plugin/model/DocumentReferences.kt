package off.kys.backtalk.plugin.model

/**
 * Message ids a document points at. The renderer resolves these against real journal rows, so this is
 * also how the view-mode screen knows which rows it has to keep around.
 */
fun ViewDocument.referencedIds(): Set<String> {
    val ids = mutableSetOf<String>()
    body.forEach { layout -> layout.addReferencedIdsTo(ids) }
    // A focusless open names the plugin's own feed, and a feed is not a message.
    return ids.filterTo(mutableSetOf()) { it.isNotEmpty() }
}

private fun Layout.addReferencedIdsTo(ids: MutableSet<String>) {
    val cards = when (this) {
        is Layout.Feed -> items
        is Layout.Thread -> items
        is Layout.Grid -> items
        is Layout.Timeline -> groups.flatMap { it.items }
    }
    cards.forEach { card -> card.addReferencedIdsTo(ids) }
}

private fun Card.addReferencedIdsTo(ids: MutableSet<String>) {
    ids.add(id)
    ids.addAll(listOfNotNull(text?.sourceId, media?.sourceId, quoted?.sourceId))
    ids.addAll(listOfNotNull(quoted?.onClick?.focusId, onClick?.focusId))
    actions.forEach { action ->
        when (action) {
            is ActionItem.Copy -> ids.add(action.sourceId)
            is ActionItem.Share -> ids.add(action.sourceId)
            is ActionItem.Open -> ids.add(action.target.focusId)
            is ActionItem.ScrollTo -> ids.add(action.sourceId)
            is ActionItem.Label -> Unit
        }
    }
    listOfNotNull(title, subtitle, badge).forEach { value ->
        value.args.forEach { arg -> if (arg is TextArg.Timestamp) ids.add(arg.sourceId) }
    }
}
