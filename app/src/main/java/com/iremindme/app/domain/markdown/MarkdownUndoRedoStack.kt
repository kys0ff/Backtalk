package com.iremindme.app.domain.markdown

import androidx.compose.ui.text.TextRange

data class MarkdownSnapshot(
    val title: String,
    val body: String,
    val selection: TextRange,
    val timestampMs: Long = 0L
)

/**
 * Bounded undo/redo history stack with typing-burst coalescing.
 * Rapid typing edits within [coalesceWindowMs] merge into the active typing burst,
 * while formatting actions, newlines, pastes, field switches, undo, and redo create distinct boundaries.
 */
class MarkdownUndoRedoStack(
    private val maxHistory: Int = 50,
    private val coalesceWindowMs: Long = 1_200L
) {
    private val undoStack = ArrayDeque<MarkdownSnapshot>()
    private val redoStack = ArrayDeque<MarkdownSnapshot>()
    private var current: MarkdownSnapshot? = null
    private var lastTypingBurstTimestampMs: Long = 0L
    private var lastBurstWasTitle: Boolean = false

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    fun reset(snapshot: MarkdownSnapshot) {
        undoStack.clear()
        redoStack.clear()
        current = snapshot
        lastTypingBurstTimestampMs = 0L
        lastBurstWasTitle = false
    }

    fun recordTypingEdit(
        title: String,
        body: String,
        selection: TextRange,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val active = current
        val next = MarkdownSnapshot(
            title = title,
            body = body,
            selection = selection,
            timestampMs = nowMs
        )
        if (active == null) {
            current = next
            return
        }
        if (active.title == title && active.body == body) {
            current = next
            return
        }

        val editingTitle = active.title != title && active.body == body
        val deltaLen = if (editingTitle) {
            kotlin.math.abs(title.length - active.title.length)
        } else {
            kotlin.math.abs(body.length - active.body.length)
        }
        val hasNewlineBoundary = body.count { it == '\n' } != active.body.count { it == '\n' }
        val isLargePasteOrDelete = deltaLen > 12
        val withinBurstWindow = lastTypingBurstTimestampMs > 0L &&
            (nowMs - lastTypingBurstTimestampMs) <= coalesceWindowMs &&
            lastBurstWasTitle == editingTitle

        if (!withinBurstWindow || hasNewlineBoundary || isLargePasteOrDelete) {
            pushUndo(active)
        }
        redoStack.clear()
        current = next
        lastBurstWasTitle = editingTitle
        lastTypingBurstTimestampMs = if (hasNewlineBoundary || isLargePasteOrDelete) 0L else nowMs
    }

    fun recordDiscreteEdit(
        title: String,
        body: String,
        selection: TextRange,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val active = current
        val next = MarkdownSnapshot(
            title = title,
            body = body,
            selection = selection,
            timestampMs = nowMs
        )
        if (active == null) {
            current = next
            return
        }
        if (active.title != title || active.body != body) {
            pushUndo(active)
            redoStack.clear()
        }
        current = next
        lastTypingBurstTimestampMs = 0L
    }

    fun forceFlush() {
        lastTypingBurstTimestampMs = 0L
    }

    fun undo(): MarkdownSnapshot? {
        val active = current ?: return null
        if (undoStack.isEmpty()) return null
        val previous = undoStack.removeLast()
        redoStack.addLast(active)
        while (redoStack.size > maxHistory) {
            redoStack.removeFirst()
        }
        current = previous
        lastTypingBurstTimestampMs = 0L
        return previous
    }

    fun redo(): MarkdownSnapshot? {
        val active = current ?: return null
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeLast()
        pushUndo(active)
        current = next
        lastTypingBurstTimestampMs = 0L
        return next
    }

    private fun pushUndo(snapshot: MarkdownSnapshot) {
        undoStack.addLast(snapshot)
        while (undoStack.size > maxHistory) {
            undoStack.removeFirst()
        }
    }
}
