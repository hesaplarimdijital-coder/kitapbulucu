package com.hesaplarimdijital.kitapbulucu.ui.library

import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookColumn
import com.hesaplarimdijital.kitapbulucu.model.Owner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneSortTest {

    private fun rows(vararg books: Book) = books.mapIndexed { i, b -> LibraryRow(Owner.DAD, i, b) }

    private fun titles(list: List<LibraryRow>) = list.map { it.book.title }

    @Test
    fun titlesInTurkishOrder() {
        val list = rows(Book("Zaman"), Book("Çiçek"), Book("Cam"), Book("İnce"), Book("Işık"), Book("Ölü"), Book("Oda"), Book("şiir"), Book("Sabah"))
        assertEquals(listOf("Cam", "Çiçek", "Işık", "İnce", "Oda", "Ölü", "Sabah", "şiir", "Zaman"), titles(sortRows(list, PhoneSort.TITLE)))
    }

    @Test
    fun equalTitlesKeepTheFileOrder() {
        val list = rows(Book("Aynı", "B"), Book("Aynı", "A"))
        assertEquals(listOf(0, 1), sortRows(list, PhoneSort.TITLE).map { it.position })
    }

    @Test
    fun authorsWithBlanksLast() {
        val list = rows(Book("X", ""), Book("Y", "Ülkü Tamer"), Book("Z", "Ahmet Ümit"), Book("W", "Ahmet Ümit"))
        assertEquals(listOf("W", "Z", "Y", "X"), titles(sortRows(list, PhoneSort.AUTHOR)))
    }

    @Test
    fun shelvesNaturalOrderUnshelvedLast() {
        val list = rows(Book("a", shelf = "B10"), Book("b", shelf = ""), Book("c", shelf = "B2"), Book("d", shelf = "a1"), Book("e", shelf = "b2"))
        assertEquals(listOf("d", "c", "e", "a", "b"), titles(sortRows(list, PhoneSort.SHELF)))
    }

    @Test
    fun fileOrderIsTheListItself() {
        val list = rows(Book("B"), Book("A"))
        assertSame(list, sortRows(list, PhoneSort.FILE))
    }

    // ---- the table's columns, up and down

    private fun by(list: List<LibraryRow>, column: BookColumn, ascending: Boolean) = titles(sortRowsBy(list, column, ascending))

    @Test
    fun shelfColumnNaturalOrderBlanksLastBothWays() {
        val list = rows(Book("a", shelf = "A10"), Book("b", shelf = ""), Book("c", shelf = "A2"), Book("d", shelf = "A1"), Book("e", shelf = "a 2"))
        assertEquals(listOf("d", "c", "e", "a", "b"), by(list, BookColumn.SHELF, true))
        assertEquals(listOf("a", "c", "e", "d", "b"), by(list, BookColumn.SHELF, false))
    }

    @Test
    fun authorColumnBlanksLastBothWays() {
        val list = rows(Book("X", ""), Book("Y", "Çetin"), Book("Z", "Cem"), Book("W", "Deniz"))
        assertEquals(listOf("Z", "Y", "W", "X"), by(list, BookColumn.AUTHOR, true))
        assertEquals(listOf("W", "Y", "Z", "X"), by(list, BookColumn.AUTHOR, false))
    }

    @Test
    fun copiesAreNumbersAndSignedBooksComeTogether() {
        val list = rows(Book("a", copies = 10), Book("b", copies = 9, signed = true), Book("c", copies = 1))
        assertEquals(listOf("c", "b", "a"), by(list, BookColumn.COPIES, true))
        assertEquals(listOf("b", "a", "c"), by(list, BookColumn.SIGNED, false))
    }

    /** A key per row, not a comparison of texts each time: on the main thread with thousands of books. */
    @Test
    fun tenThousandRowsSortFast() {
        val list = rows(*Array(10_000) { Book("Kitap ${it * 7919 % 10_000}", "Yazar ${it % 700}", if (it % 9 == 0) "" else "R${it % 300}") })
        BookColumn.entries.forEach { sortRowsBy(list, it, true) } // warm up
        for (column in listOf(BookColumn.TITLE, BookColumn.AUTHOR, BookColumn.SHELF)) {
            val start = System.nanoTime()
            sortRowsBy(list, column, true)
            val millis = (System.nanoTime() - start) / 1_000_000
            println("sort by $column: $millis ms")
            assertTrue("$column took $millis ms", millis < 1_000)
        }
    }
}
