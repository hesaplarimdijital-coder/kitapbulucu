package com.hesaplarimdijital.kitapbulucu.ui.library

/**
 * The rows marked in the book table: [keys] is what the screen shows as selected and what every key
 * and menu acts on, [anchor] is where a Shift range starts and [cursor] is the row the arrows go on
 * from. Rows are named by their key; `order` is every row's key as the table shows them.
 */
internal data class TableMarks(val keys: Set<Any> = emptySet(), val anchor: Any? = null, val cursor: Any? = null) {

    /** Only the row at [index] (an arrow key); an index past either end stops at that end. */
    fun moveTo(order: List<Any>, index: Int): TableMarks {
        if (order.isEmpty()) return TableMarks()
        return only(order[index.coerceIn(order.indices)])
    }

    /** The rows from the anchor to the one at [index] (Shift and an arrow key). */
    fun extendTo(order: List<Any>, index: Int): TableMarks {
        if (order.isEmpty()) return TableMarks()
        val to = order[index.coerceIn(order.indices)]
        val from = anchor?.takeIf { it in order } ?: cursor?.takeIf { it in order } ?: to
        return TableMarks(span(order, from, to), from, to)
    }

    /** Every row (Ctrl+A). */
    fun all(order: List<Any>): TableMarks = copy(keys = order.toCollection(LinkedHashSet()))

    /**
     * What a pointer did, from what the kit's table made of it: [shown] is the kit's new selection,
     * [pressed] the row the press was on. A Shift click is worked out here: the kit's range starts at
     * the last row that was *clicked*, not at the one the arrows have moved to since.
     */
    fun pointed(order: List<Any>, shown: Set<Any>, pressed: Any?, shift: Boolean = false, command: Boolean = false, dragging: Boolean = false): TableMarks {
        if (shown.isEmpty()) return TableMarks()
        // without a press (TalkBack) the row that came or went is the one that was meant
        val row = pressed ?: (shown - keys).singleOrNull() ?: (keys - shown).singleOrNull() ?: return copy(keys = shown)
        if (dragging) {
            val at = order.indexOf(row)
            val far = listOf(order.indexOfFirst { it in shown }, order.indexOfLast { it in shown }).maxBy { kotlin.math.abs(it - at) }
            return TableMarks(shown, row, order.getOrNull(far))
        }
        if (shift) {
            val from = anchor?.takeIf { it in order } ?: row
            val range = span(order, from, row)
            return TableMarks(if (command) keys + range else range, from, row)
        }
        return TableMarks(shown, row, row)
    }

    companion object {
        fun only(key: Any) = TableMarks(setOf(key), key, key)

        private fun span(order: List<Any>, from: Any, to: Any): Set<Any> {
            val a = order.indexOf(from)
            val b = order.indexOf(to)
            if (a < 0 || b < 0) return setOf(to)
            return order.subList(minOf(a, b), maxOf(a, b) + 1).toCollection(LinkedHashSet())
        }
    }
}
