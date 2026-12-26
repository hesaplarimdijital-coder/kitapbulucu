package com.hesaplarimdijital.kitapbulucu.ui.library

import org.junit.Assert.assertEquals
import org.junit.Test

class TableMarksTest {

    private val order: List<Any> = listOf("a", "b", "c", "d", "e", "f")

    @Test
    fun anArrowMarksOneRowAndStopsAtTheEnds() {
        assertEquals(TableMarks.only("c"), TableMarks.only("b").moveTo(order, 2))
        assertEquals(TableMarks.only("f"), TableMarks.only("f").moveTo(order, 6))
        assertEquals(TableMarks.only("a"), TableMarks.only("a").moveTo(order, -3))
        assertEquals(TableMarks(), TableMarks.only("a").moveTo(emptyList(), 0))
    }

    @Test
    fun shiftGrowsFromTheAnchorAndTurnsRound() {
        val three = TableMarks.only("c").extendTo(order, 3).extendTo(order, 4)
        assertEquals(setOf("c", "d", "e"), three.keys)
        assertEquals("e", three.cursor)
        assertEquals(setOf("b", "c"), three.extendTo(order, 1).keys)
    }

    @Test
    fun aShiftClickStartsWhereTheArrowsWere() {
        // the kit would start at the last row clicked; its range is not used
        val marks = TableMarks.only("d").pointed(order, setOf("a", "b", "c", "d", "e", "f"), "f", shift = true)
        assertEquals(TableMarks(setOf("d", "e", "f"), "d", "f"), marks)
        assertEquals(setOf("a", "d", "e"), TableMarks(setOf("a", "d"), "d", "d").pointed(order, setOf("d", "e"), "e", shift = true, command = true).keys)
    }

    @Test
    fun aCtrlClickAddsAndTakesAway() {
        val two = TableMarks.only("b").pointed(order, setOf("b", "e"), "e", command = true)
        assertEquals(TableMarks(setOf("b", "e"), "e", "e"), two)
        assertEquals(setOf("e"), two.pointed(order, setOf("e"), "b", command = true).keys)
        assertEquals(TableMarks(), TableMarks.only("b").pointed(order, emptySet(), "b", command = true))
    }

    @Test
    fun aFrameEndsAtItsFarRow() {
        assertEquals(TableMarks(setOf("b", "c", "d"), "d", "b"), TableMarks.only("a").pointed(order, setOf("b", "c", "d"), "d", dragging = true))
    }

    @Test
    fun withoutAPressTheChangedRowIsMeant() {
        assertEquals(TableMarks(setOf("b", "c"), "c", "c"), TableMarks.only("b").pointed(order, setOf("b", "c"), null))
        assertEquals(order.toSet(), TableMarks.only("b").pointed(order, order.toSet(), null).keys)
    }
}
