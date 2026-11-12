package off.kys.backtalk.plugin.testing

import off.kys.backtalk.plugin.model.NodeBox
import off.kys.backtalk.plugin.model.NodeButton
import off.kys.backtalk.plugin.model.NodeCard
import off.kys.backtalk.plugin.model.NodeChip
import off.kys.backtalk.plugin.model.NodeColumn
import off.kys.backtalk.plugin.model.NodeRow
import off.kys.backtalk.plugin.model.NodeText
import off.kys.backtalk.plugin.model.StreamNode
import off.kys.backtalk.plugin.model.Text
import off.kys.backtalk.plugin.model.TextContent
import off.kys.backtalk.plugin.model.TextRef
import off.kys.backtalk.plugin.model.ViewDocument
import off.kys.backtalk.plugin.model.ViewNode
import java.io.File

/**
 * Reading a document the way the renderer does, from a test.
 *
 * A view mode's shape is a tree of primitives, and both halves of the guard — the assertions about the
 * nodes Lua built and the assertions about the pixels Compose drew them into — need to walk that same
 * tree. These are the three questions worth asking of it: which rows get drawn, what a block was named,
 * and where the package that produced it actually lives on disk.
 */

/** The rows a document is drawn as: its root nodes, with every stream's children hoisted in beside them. */
fun ViewDocument.drawnRows(): List<ViewNode> = rows.flatMap { row ->
    if (row is StreamNode) row.children else listOf(row)
}

/** This node and everything under it, in the order the renderer meets them. */
fun ViewNode.drawOrder(): List<ViewNode> = listOf(this) + childNodes().flatMap { it.drawOrder() }

/**
 * How many nodes the host counts this subtree against its ceiling, itself included. A document past the
 * ceiling is refused whole, so this is the number a package's own arithmetic has to keep honest — but it is
 * not the number a plugin wrote, because a translated string is a tree the coercion walks too. See
 * [hostNodeCharge].
 */
fun ViewNode.nodeCount(): Int = drawOrder().size

/**
 * How many times the host counts this subtree against its node ceiling.
 *
 * Coercion charges one unit for every node table and one more for every text written in its structured
 * form, plus one for each of that text's arguments. A charge read off the model therefore has to find the
 * texts, which is what [textValues] does. One shape is invisible here: a structured text with neither
 * arguments nor a translation map is the same value as a plain string, and the host counts the table it
 * was written from. No shipped package writes one — every structured text in them substitutes something —
 * so a package that ever did would cost one more than this says, and a document sized from that smaller
 * number would be the one the host refuses.
 */
fun ViewNode.hostNodeCharge(): Int = drawOrder().sumOf { it.nodeCharge() }

/** The same count over a whole document, which is what the host compares with its ceiling. */
fun ViewDocument.hostNodeCharge(): Int =
    rows.sumOf { it.hostNodeCharge() } + listOfNotNull(title, emptyText).sumOf { it.textCharge() }

/**
 * How many times the host counts this subtree against its button ceiling: every button, and every card
 * that leads somewhere — a card without a verb is a box, and a box costs nothing to tap.
 */
fun ViewNode.buttonCount(): Int =
    drawOrder().count { node -> node is NodeButton || (node is NodeCard && node.action != null) }

/** How many levels this node nests, counting itself as one — the same walk the host refuses past its ceiling. */
fun ViewNode.nestingDepth(): Int = 1 + (childNodes().maxOfOrNull(ViewNode::nestingDepth) ?: 0)

private fun ViewNode.childNodes(): List<ViewNode> = when (this) {
    is StreamNode -> children
    is NodeCard -> children
    is NodeRow -> children
    is NodeColumn -> children
    is NodeBox -> children
    is NodeButton -> children
    else -> emptyList()
}

private fun ViewNode.nodeCharge(): Int = 1 + textValues().sumOf { it.textCharge() }

/** How much one piece of text costs: nothing for a bare word, one plus its substitutions for a table. */
private fun Text.textCharge(): Int =
    if (args.isEmpty() && ref !is TextRef.Localized) 0 else 1 + args.size

private fun ViewNode.textValues(): List<Text> = when (this) {
    is StreamNode -> listOfNotNull(title)
    is NodeButton -> listOfNotNull(label)
    is NodeChip -> listOfNotNull(label)
    is NodeText -> when (val content = value) {
        is TextContent.Static -> listOf(content.text)
        is TextContent.FromMessage -> emptyList()
    }

    else -> emptyList()
}

/** The block a package gave this name, or null when it named none of its children that. */
fun ViewNode.named(key: String): ViewNode? = drawOrder().firstOrNull { it.key == key }

/**
 * The package exactly as it ships, read off the assets the app packages.
 *
 * A guard that runs over a copy of a plugin's source proves nothing about what a user gets, so the files
 * in `src/main/assets` are the input. The working directory a test starts in is not fixed, so the search
 * walks up until it finds the package.
 */
fun bundledPackage(pluginId: String): Map<String, String> {
    val names = listOf("src/main/assets/plugins/$pluginId", "app/src/main/assets/plugins/$pluginId")
    val startedFrom = File(".").canonicalFile
    var directory: File? = startedFrom
    while (directory != null) {
        val current = directory
        val found = names.map { File(current, it) }.firstOrNull(File::isDirectory)
        if (found != null) {
            return found.walkTopDown().filter(File::isFile).associate { file ->
                file.relativeTo(found).path.replace(File.separatorChar, '/') to file.readText()
            }
        }
        directory = directory.parentFile?.takeIf { it != directory }
    }
    throw IllegalStateException("bundled package '$pluginId' not found from $startedFrom")
}
