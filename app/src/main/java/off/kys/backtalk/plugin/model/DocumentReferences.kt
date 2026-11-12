package off.kys.backtalk.plugin.model

/**
 * Message ids a document points at. The renderer resolves these against real journal rows, so this is
 * also how the view-mode screen knows which rows it has to keep around — and why the walk goes through
 * every node rather than only the rows: text inside a composed quote box still names a real message.
 */
fun ViewDocument.referencedIds(): Set<String> = mutableSetOf<String>().also { ids ->
    title?.addArgIdsTo(ids)
    rows.forEach { row -> row.addReferencedIdsTo(ids) }
}.removeEmpty()

/** Every id one node and its subtree names, which is how a scroll target finds the row that draws it. */
fun ViewNode.referencedIds(): Set<String> =
    mutableSetOf<String>().also { ids -> addReferencedIdsTo(ids) }.removeEmpty()

/** The ids a rendered label fills in, so a heading that names a day is a scroll target too. */
fun Text.referencedIds(): Set<String> =
    mutableSetOf<String>().also { addArgIdsTo(it) }.removeEmpty()

private fun MutableSet<String>.removeEmpty(): Set<String> = filterTo(mutableSetOf()) { it.isNotEmpty() }

private fun ViewNode.addReferencedIdsTo(ids: MutableSet<String>) {
    when (this) {
        is StreamNode -> {
            title?.addArgIdsTo(ids)
            children.forEach { it.addReferencedIdsTo(ids) }
        }

        is NodeRow -> children.forEach { it.addReferencedIdsTo(ids) }
        is NodeColumn -> children.forEach { it.addReferencedIdsTo(ids) }
        is NodeBox -> children.forEach { it.addReferencedIdsTo(ids) }

        is NodeCard -> {
            when (val current = action) {
                is HostAction.Copy -> ids.add(current.sourceId)
                is HostAction.Share -> ids.add(current.sourceId)
                is HostAction.ScrollTo -> ids.add(current.sourceId)
                is HostAction.Open -> ids.add(current.target.focusId)
                HostAction.Inert, null -> Unit
            }
            children.forEach { it.addReferencedIdsTo(ids) }
        }

        is NodeButton -> {
            when (val current = action) {
                is HostAction.Copy -> ids.add(current.sourceId)
                is HostAction.Share -> ids.add(current.sourceId)
                is HostAction.ScrollTo -> ids.add(current.sourceId)
                is HostAction.Open -> ids.add(current.target.focusId)
                HostAction.Inert -> Unit
            }
            label?.addArgIdsTo(ids)
            children.forEach { it.addReferencedIdsTo(ids) }
        }

        is NodeText -> when (val content = value) {
            is TextContent.Static -> content.text.addArgIdsTo(ids)
            is TextContent.FromMessage -> ids.add(content.sourceId)
        }

        is NodeChip -> label?.addArgIdsTo(ids)
        is NodeMarker -> ids.add(sourceId)
        is NodeMedia -> ids.add(sourceId)
        is NodeDate -> ids.add(sourceId)
        is NodeIcon -> Unit
        is NodeRule -> Unit
        is NodeSpace -> Unit
    }
}

private fun Text.addArgIdsTo(ids: MutableSet<String>) {
    args.forEach { arg -> if (arg is TextArg.Timestamp) ids.add(arg.sourceId) }
}
