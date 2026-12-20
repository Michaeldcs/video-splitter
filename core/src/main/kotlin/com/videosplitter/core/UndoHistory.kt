package com.videosplitter.core

/**
 * Undo history of snapshots (the overlay layer list on the Split screen).
 *
 * [record] is called with the state *before* each change. Changes that share a [key] in a row
 * (one drag gesture, one slider drag, typing in one text) are grouped, so they undo in one step.
 * [undo] steps back one change at a time; [undoAll] returns the state before the very first
 * change, even when older steps were dropped because of [limit].
 */
class UndoHistory<T>(private val limit: Int = 200) {
    private val stack = ArrayDeque<T>()
    private val redoStack = ArrayDeque<T>()
    private var lastKey: String? = null
    private var origin: T? = null
    private var hasOrigin = false

    val size: Int get() = stack.size
    val canUndo: Boolean get() = stack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun record(before: T, key: String? = null) {
        if (key != null && key == lastKey && stack.isNotEmpty()) return
        if (!hasOrigin) { origin = before; hasOrigin = true }
        redoStack.clear()
        stack.addLast(before)
        if (stack.size > limit) stack.removeFirst()
        lastKey = key
    }

    /** Ends the current group: the next change is its own undo step even with the same key. */
    fun breakGroup() { lastKey = null }

    fun undo(current: T? = null): T? {
        lastKey = null
        val prev = stack.removeLastOrNull() ?: return null
        if (current != null) redoStack.addLast(current)
        if (stack.isEmpty()) { origin = null; hasOrigin = false }
        return prev
    }

    fun undoAll(): T? {
        lastKey = null
        if (!hasOrigin) return null
        val o = origin
        stack.clear(); origin = null; hasOrigin = false
        @Suppress("UNCHECKED_CAST")
        return o as T
    }

    fun redo(current: T? = null): T? {
        lastKey = null
        val next = redoStack.removeLastOrNull() ?: return null
        if (current != null) stack.addLast(current)
        return next
    }

    fun clear() { stack.clear(); redoStack.clear(); lastKey = null; origin = null; hasOrigin = false }
}
