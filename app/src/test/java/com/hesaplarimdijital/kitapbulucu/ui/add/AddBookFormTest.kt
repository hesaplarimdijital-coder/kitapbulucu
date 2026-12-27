package com.hesaplarimdijital.kitapbulucu.ui.add

import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddBookFormTest {
    private val dad = BookTable(listOf(Book("Hâlâ Bekleyen Mektup", "Şükrü Ilgaz", "A2"), Book("Kar", "Orhan Pamir", "", signed = true)), listOf("Dil"))

    @Test
    fun needsATitleAndASensibleCount() {
        assertEquals(AddBookForm.Check.NeedTitle, AddBookForm.check(AddBookFields(title = "  "), Owner.DAD, dad))
        assertEquals(AddBookForm.Check.BadCopies, AddBookForm.check(AddBookFields(title = "Kar Tanesi", copies = "0"), Owner.DAD, dad))
        assertEquals(AddBookForm.Check.BadCopies, AddBookForm.check(AddBookFields(title = "Kar Tanesi", copies = "iki"), Owner.DAD, dad))
        val empty = AddBookForm.check(AddBookFields(title = "Kar Tanesi", copies = ""), Owner.DAD, dad)
        assertEquals(1, (empty as AddBookForm.Check.Ready).book.copies)
    }

    @Test
    fun readyBooksAreTidyAndCarryTheExtraColumns() {
        val ready = AddBookForm.check(
            AddBookFields(title = "  Kar   Tanesi ", author = "Orhan  Pamir", owner = Owner.DAD, shelf = " B4 ", copies = "2", isbn = " 978 ", note = "x"),
            Owner.DAD, dad,
        ) as AddBookForm.Check.Ready
        assertEquals(Book("Kar Tanesi", "Orhan Pamir", "B4", 2, isbn = "978", note = "x", extra = listOf("")), ready.book)
    }

    @Test
    fun warnsAboutABookAlreadyThere() {
        val exists = AddBookForm.check(AddBookFields(title = "HALA BEKLEYEN MEKTUP", author = "şükrü ılgaz"), Owner.DAD, dad)
        assertTrue(exists is AddBookForm.Check.Exists)
        assertEquals("A2", (exists as AddBookForm.Check.Exists).existing.shelf)
        assertTrue(AddBookForm.check(AddBookFields(title = "Hâlâ Bekleyen Mektup", author = "Şükrü Ilgaz"), Owner.DAD, dad, confirmedDuplicate = true) is AddBookForm.Check.Ready)
        // a signed copy is a different book from an unsigned one
        assertTrue(AddBookForm.check(AddBookFields(title = "Kar", author = "Orhan Pamir"), Owner.DAD, dad) is AddBookForm.Check.Ready)
        assertTrue(AddBookForm.check(AddBookFields(title = "Kar", author = "Orhan Pamir", signed = true), Owner.DAD, dad) is AddBookForm.Check.Exists)
    }

    @Test
    fun asksBeforeAddingToTheOtherList() {
        val fields = AddBookFields(title = "Kar Tanesi", owner = Owner.ME)
        assertTrue(AddBookForm.check(fields, Owner.DAD, null) is AddBookForm.Check.OtherList)
        assertTrue(AddBookForm.check(fields, Owner.DAD, null, confirmedOther = true) is AddBookForm.Check.Ready)
        assertTrue(AddBookForm.check(fields, Owner.ME, null) is AddBookForm.Check.Ready)
        assertTrue(AddBookForm.check(fields, null, null) is AddBookForm.Check.Ready) // nobody chosen yet: no question
    }

    @Test
    fun theNextBookKeepsListAndShelf() {
        val next = AddBookFields(title = "Kar", author = "Orhan Pamir", owner = Owner.ME, shelf = "B4", copies = "3", signed = true, note = "x").next()
        assertEquals(AddBookFields(owner = Owner.ME, shelf = "B4"), next)
    }

    @Test
    fun warnsWhenOnlyMarksDiffer() {
        val table = BookTable(listOf(Book("İstanbul’un Kedileri", "A.Hamdi Pamir", "B1"), Book("İstanbul'un Kedileri", "A. Hamdi Pamir", "B2")))
        fun shelfOf(title: String, author: String) = (AddBookForm.check(AddBookFields(title = title, author = author), Owner.DAD, table) as AddBookForm.Check.Exists).existing.shelf
        assertEquals("B1", shelfOf("Istanbulun kedileri", "a hamdi pamir"))
        assertEquals("B2", shelfOf("İstanbul'un Kedileri", "A. Hamdi Pamir")) // the row the copy would join comes first
        assertTrue(AddBookForm.check(AddBookFields(title = "İstanbul'un Kedileri", author = "A. Hamdi Pamir", signed = true), Owner.DAD, table) is AddBookForm.Check.Ready)
    }

    @Test
    fun aListWithoutAFileTakesNoBook() {
        val fields = AddBookFields(title = "Kar Tanesi", owner = Owner.ME)
        assertEquals(AddBookForm.Check.NotLinked(Owner.ME), AddBookForm.check(fields, Owner.DAD, null, confirmedOther = true, confirmedDuplicate = true, linked = false))
        // what is wrong in the form itself comes first
        assertEquals(AddBookForm.Check.NeedTitle, AddBookForm.check(AddBookFields(), Owner.DAD, null, linked = false))
    }

    @Test
    fun theFormKnowsWhenSomethingWouldBeLost() {
        val form = AddFormState.adding(Owner.ME, "Kar")
        assertFalse("a title from the search is not typed here", form.changed)
        form.fields = form.fields.copy(owner = Owner.DAD)
        assertFalse("nor is the list", form.changed)
        form.fields = form.fields.copy(shelf = "B4")
        assertTrue(form.changed)
        form.next("eklendi")
        assertFalse("saved", form.changed)
        assertEquals(AddBookFields(owner = Owner.DAD, shelf = "B4"), form.fields)
        form.fields = form.fields.copy(title = "Kar")
        form.clear()
        assertFalse(form.changed)

        val edit = AddFormState.editing(EditTarget(Owner.ME, Book("Kar", "Orhan Pamir")))
        edit.fields = edit.fields.copy(owner = Owner.DAD)
        assertTrue("for an edit the list is the move", edit.changed)
        edit.finish()
        assertFalse(edit.changed)
    }

    @Test
    fun aChangedFieldDropsTheOldAnswer() {
        val form = AddFormState.adding(Owner.ME, "Kar")
        form.check = AddBookForm.Check.BadCopies
        form.refused = true
        form.fields = form.fields.copy(copies = "2")
        assertEquals(null, form.check)
        assertFalse(form.refused)
    }

    /** As the store will file it: the count goes up only when the two can be the same row. */
    @Test
    fun theAnswerSaysWhetherTheCountGoesUp() {
        fun found(fields: AddBookFields) = AddBookForm.check(fields, Owner.DAD, dad) as AddBookForm.Check.Exists
        val same = AddBookFields(title = "Hâlâ Bekleyen Mektup", author = "Şükrü Ilgaz")
        assertTrue("no shelf typed", found(same).joins)
        assertTrue("the same shelf", found(same.copy(shelf = "a2")).joins)
        assertFalse("another shelf", found(same.copy(shelf = "B4")).joins)
    }
}
