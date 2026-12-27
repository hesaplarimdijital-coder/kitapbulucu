package com.hesaplarimdijital.kitapbulucu.ui.wishes

import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookList
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.Change
import com.hesaplarimdijital.kitapbulucu.ui.add.AddBookFields
import com.hesaplarimdijital.kitapbulucu.ui.add.AddBookForm
import com.hesaplarimdijital.kitapbulucu.ui.add.EditTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WishFormTest {
    private val letter = Book("Hâlâ Bekleyen Mektup", "Şükrü Ilgaz", note = "x", extra = listOf("120 TL"))
    private val station = Book("İstasyon", extra = listOf(""))
    private val wishes = BookTable(listOf(letter, station), listOf("Fiyat"))

    @Test
    fun needsATitle() {
        assertEquals(WishForm.Check.NeedTitle, WishForm.check(WishFields(title = "  ", author = "Nur Akın"), Owner.DAD, wishes))
    }

    @Test
    fun aReadyWishIsTidyAndHasACellPerExtraColumn() {
        val ready = WishForm.check(WishFields("  Mavi   Defter ", " Nur Akın", "Can  Yayınları", " n "), Owner.DAD, wishes)
        assertEquals(WishForm.Check.Ready(Book("Mavi Defter", "Nur Akın", publisher = "Can Yayınları", note = "n", extra = listOf(""))), ready)
    }

    @Test
    fun theSameTitleAndAuthorIsRefused() {
        assertEquals(WishForm.Check.Listed(letter), WishForm.check(WishFields("HALA BEKLEYEN MEKTUP", "şükrü ılgaz"), Owner.DAD, wishes))
    }

    @Test
    fun theSameTitleWithoutAnAuthorOnlyWarns() {
        val fields = WishFields("İstasyon", "Nur Akın")
        val found = WishForm.duplicate(fields, wishes, null)
        assertEquals(station, found)
        assertFalse(WishForm.isSame(fields, found!!))
        assertTrue(WishForm.check(fields, Owner.DAD, wishes) is WishForm.Check.Ready)
    }

    @Test
    fun theEditedWishIsNoDuplicateOfItselfAndKeepsItsOtherColumns() {
        val editing = EditTarget(Owner.DAD, letter)
        val fields = WishFields.of(editing).copy(note = "yeni")
        assertNull(WishForm.duplicate(fields, wishes, editing))
        val ready = WishForm.check(fields, Owner.DAD, wishes, editing) as WishForm.Check.Ready
        assertEquals(letter.copy(note = "yeni"), ready.wish)
        val edit = WishForm.changes(Owner.DAD, ready.wish, editing).single() as Change.Edit
        assertEquals(BookList.WISHES, edit.list)
        assertEquals(letter, edit.before)
        assertEquals("nothing changed, nothing to write", emptyList<Change>(), WishForm.changes(Owner.DAD, letter, editing))
    }

    @Test
    fun theOtherPersonsListAsksFirst() {
        val fields = WishFields("Mavi Defter", owner = Owner.ME)
        assertEquals(Owner.ME, (WishForm.check(fields, Owner.DAD, null) as WishForm.Check.OtherList).owner)
        assertTrue(WishForm.check(fields, Owner.DAD, null, confirmedOther = true) is WishForm.Check.Ready)
        assertTrue(WishForm.check(fields, null, null) is WishForm.Check.Ready)
        // taking a wish from the other list to one's own changes the other list too
        val taken = WishForm.check(WishFields.of(EditTarget(Owner.ME, station)).copy(owner = Owner.DAD), Owner.DAD, null, EditTarget(Owner.ME, station))
        assertEquals(Owner.ME, (taken as WishForm.Check.OtherList).owner)
    }

    @Test
    fun anotherOwnerMovesTheWishAsOneStep() {
        val changes = WishForm.changes(Owner.ME, letter, EditTarget(Owner.DAD, letter))
        val add = changes[0] as Change.Add
        val remove = changes[1] as Change.Remove
        assertEquals(listOf(Owner.ME, Owner.DAD), listOf(add.owner, remove.owner))
        assertTrue(changes.all { it.list == BookList.WISHES })
        assertEquals(letter, add.book)
    }

    @Test
    fun buyingFromTheOtherPersonsListAsksFirst() {
        val fields = AddBookFields(title = "Mavi Defter", owner = Owner.ME)
        assertTrue(AddBookForm.check(fields, Owner.ME, null, wishOwner = Owner.DAD) is AddBookForm.Check.OtherWishes)
        assertTrue(AddBookForm.check(fields, Owner.ME, null, confirmedOther = true, wishOwner = Owner.DAD) is AddBookForm.Check.Ready)
        assertTrue(AddBookForm.check(fields, Owner.ME, null, wishOwner = Owner.ME) is AddBookForm.Check.Ready)
    }
}
