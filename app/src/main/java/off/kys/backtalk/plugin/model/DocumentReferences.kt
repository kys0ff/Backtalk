package off.kys.backtalk.plugin.model

/**
 * What a document points at outside itself: the message ids it names, and the vectors its package has to
 * supply. The renderer resolves the ids against real journal rows, so this is also how the view-mode screen
 * knows which rows it has to keep around — and why the walk goes through every node rather than only the
 * rows: text inside a composed quote box still names a real message.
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

/**
 * The vectors a document asks to draw, as the file names the package ships them under.
 *
 * Naming a glyph is not the same as having it: the renderer reads each one from the package and decodes it
 * off the main thread, which is a frame or two of nothing on a row that is already on screen. A caller that
 * knows these names early can have them read before the document is shown at all.
 */
fun ViewDocument.referencedIcons(): Set<String> = mutableSetOf<String>().also { names ->
    rows.forEach { row -> row.addReferencedIconsTo(names) }
}.removeEmpty()

private fun ViewNode.addReferencedIconsTo(names: MutableSet<String>) {
    when (this) {
        is StreamNode -> children.forEach { it.addReferencedIconsTo(names) }
        is NodeRow -> children.forEach { it.addReferencedIconsTo(names) }
        is NodeColumn -> children.forEach { it.addReferencedIconsTo(names) }
        is NodeBox -> children.forEach { it.addReferencedIconsTo(names) }

        is NodeCard -> children.forEach { it.addReferencedIconsTo(names) }

        is NodeButton -> {
            icon?.let { names.add(it.name) }
            children.forEach { it.addReferencedIconsTo(names) }
        }

        is NodeChip -> icon?.let { names.add(it.name) }
        is NodeIcon -> name?.let { names.add(it.name) }

        is NodeText -> Unit
        is NodeMarker -> Unit
        is NodeMedia -> Unit
        is NodeDate -> Unit
        is NodeRule -> Unit
        is NodeSpace -> Unit
    }
}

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
