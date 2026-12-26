package com.hesaplarimdijital.kitapbulucu.store

import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.Owner
import org.junit.Assert.assertEquals
import org.junit.Test

/** What a move changes, and which of the app-unknown cells can go along. */
class BookMoveTest {

    private val book = Book("Sefil Fenerciler", "Halit Oruç", "A1", 3)

    @Test
    fun theSourceWaitsForTheTarget() {
        val one = BookMove.changes(Owner.DAD, book, Owner.ME, book.copy(copies = 1, shelf = ""), stay = 2)
        val add = one[0] as Change.Add
        assertEquals(Owner.ME to book.copy(copies = 1, shelf = ""), add.owner to add.book)
        val edit = one[1] as Change.Edit
        assertEquals(listOf(Owner.DAD, book, book.copy(copies = 2), add.id), listOf(edit.owner, edit.before, edit.after, edit.waitFor))

        val all = BookMove.changes(Owner.DAD, book, Owner.ME, book, stay = 0)
        val remove = all[1] as Change.Remove
        assertEquals(listOf(Owner.DAD, book, all[0].id), listOf(remove.owner, remove.before, remove.waitFor))
    }

    private fun fit(extra: List<String>, from: List<String>, to: List<String>) = BookMove.fitExtra(extra, from, to).let { it.extra to it.left }

    @Test
    fun cellsGoUnderTheSameHeading() {
        assertEquals(listOf("tr", "", "10") to emptyList<String>(), fit(listOf("10", "tr"), listOf("Fiyat", "DİL"), listOf("Dil", "Tür", "fiyat ")))
        assertEquals(emptyList<String>() to emptyList<String>(), fit(emptyList(), emptyList(), emptyList()))
        assertEquals(listOf("") to emptyList<String>(), fit(emptyList(), emptyList(), listOf("Dil")))
    }

    @Test
    fun aFilledCellWithoutAColumnIsNamedAndABlankOneIsNot() {
        assertEquals(emptyList<String>() to listOf("Fiyat"), fit(listOf("10", " "), listOf("Fiyat", "Sıra No"), emptyList()))
        assertEquals(listOf("") to listOf("Fiyat", "Sıra No"), fit(listOf("10", "7"), listOf("Fiyat", "Sıra No"), listOf("Dil")))
    }

    @Test
    fun repeatedAndUnnamedHeadingsNeverMixUp() {
        assertEquals(listOf("a") to listOf("Dil"), fit(listOf("a", "b"), listOf("Dil", "Dil"), listOf("Dil")))
        assertEquals(listOf("") to listOf(""), fit(listOf("a"), listOf(""), listOf("")))
    }
}
