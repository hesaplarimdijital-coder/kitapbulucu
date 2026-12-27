package com.hesaplarimdijital.kitapbulucu.store

import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookList
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.ChangeApplier.Outcome
import org.junit.Assert.assertEquals
import org.junit.Test

/** The conflict rules of ARCHITECTURE 7, on a table as someone else may have left it. */
class ChangeApplierTest {

    private val sefil = Book("Sefil Fenerciler", "Halit Oruç", "A1", 2)
    private val rasathane = Book("Çatıdaki Rasathane", "Ayşe İnce", "C2", 1, note = "Kapak yırtık")
    private val signedRasathane = rasathane.copy(signed = true, copies = 1, shelf = "C3")
    private val table = BookTable(listOf(sefil, rasathane, signedRasathane), listOf("Dil"))

    private fun outcomes(vararg changes: Change) = ChangeApplier.apply(table, changes.toList()).notes.map { it.outcome }
    private fun books(vararg changes: Change) = ChangeApplier.apply(table, changes.toList()).table.books

    @Test
    fun addAppendsOrRaisesTheCount() {
        val fresh = Book("Kar Tanesi", "Orhan Pamir", "B4", extra = listOf("")) // shaped like the file, as the app adds it
        assertEquals(listOf(Outcome.APPLIED), outcomes(Change.Add(Owner.DAD, fresh)))
        assertEquals(table.books + fresh, books(Change.Add(Owner.DAD, fresh)))

        val again = Book("SEFİL  FENERCİLER", "halit oruc", copies = 3) // the same book, typed differently
        assertEquals(listOf(Outcome.MERGED_INTO_EXISTING), outcomes(Change.Add(Owner.DAD, again)))
        assertEquals(sefil.copy(copies = 5), books(Change.Add(Owner.DAD, again))[0]) // shelf and the rest stay as the file has them
        assertEquals(listOf(Outcome.APPLIED), outcomes(Change.Add(Owner.DAD, again.copy(shelf = "Z9")))) // on another shelf it is a row of its own

        val signedSefil = sefil.copy(signed = true, copies = 1)
        assertEquals(listOf(Outcome.APPLIED), outcomes(Change.Add(Owner.DAD, signedSefil))) // a signed copy is its own row
        assertEquals(4, books(Change.Add(Owner.DAD, signedSefil)).size)
    }

    @Test
    fun anAddFillsTheEmptyFieldsOfTheRowItJoins() {
        val row = Book("Kar", "Orhan Pamir", note = "Ciltli", extra = listOf("", "tr"))
        fun joined(book: Book) = ChangeApplier.apply(BookTable(listOf(row), listOf("Fiyat", "Dil")), listOf(Change.Add(Owner.DAD, book))).table.books
        val full = Book("KAR", "orhan pamir", "a 1", 2, publisher = "Can", year = "1990", isbn = "978-1", note = "Dedemden", extra = listOf("12", ""))
        assertEquals(listOf(Book("Kar", "Orhan Pamir", "a 1", 3, publisher = "Can", year = "1990", isbn = "978-1", note = "Ciltli; Dedemden", extra = listOf("12", "tr"))), joined(full))
        assertEquals("Ciltli", joined(full.copy(note = "Ciltli"))[0].note) // said once
        assertEquals("a; Ciltli", ChangeApplier.folded(row.copy(note = "a; Ciltli"), full.copy(note = "Ciltli")).note)
    }

    @Test
    fun anAddThatContradictsTheRowIsARowOfItsOwn() {
        val row = Book("Kar", "Orhan Pamir", "A1", publisher = "Can", year = "1990", isbn = "978-1", extra = listOf("tr"))
        val file = BookTable(listOf(row), listOf("Dil"))
        fun rows(book: Book) = ChangeApplier.apply(file, listOf(Change.Add(Owner.DAD, book))).table.books.size
        for (other in listOf(row.copy(shelf = "B2"), row.copy(publisher = "YKY"), row.copy(year = "2001"), row.copy(isbn = "978-2"), row.copy(extra = listOf("en")))) {
            assertEquals(2, rows(other))
            assertEquals(null, ChangeApplier.foldsInto(file.books, other))
        }
        for (same in listOf(row, row.copy(shelf = "a 1"), row.copy(publisher = "CAN"), row.copy(isbn = "9781"), row.copy(note = "başka"), Book("Kar", "Orhan Pamir"))) {
            assertEquals(1, rows(same))
            assertEquals(row, ChangeApplier.foldsInto(file.books, same))
        }
    }

    @Test
    fun ofTwoRowsOfABookTheOneMostLikeItIsMeant() {
        val a = Book("Kar", "Orhan Pamir", "A1", note = "ilk")
        val b = Book("Kar", "Orhan Pamir", "B2", note = "ikinci")
        val twins = BookTable(listOf(a, b))
        fun after(change: Change) = ChangeApplier.apply(twins, listOf(change)).table.books
        val stale = b.copy(note = "eski") // the note changed in Excel meanwhile
        assertEquals(listOf(a, b.copy(shelf = "C3")), after(Change.Edit(Owner.DAD, stale, stale.copy(shelf = "C3"))))
        assertEquals(listOf(a), after(Change.Remove(Owner.DAD, stale)))
        assertEquals(listOf(a, b.copy(copies = 2)), after(Change.Add(Owner.DAD, b.copy(note = ""))))
        // and the same once a removal has shifted the rows
        val c = Book("Deniz", "Leyla Umut")
        val result = ChangeApplier.apply(BookTable(listOf(c, a, b)), listOf(Change.Remove(Owner.DAD, c), Change.Remove(Owner.DAD, stale)))
        assertEquals(listOf(a), result.table.books)
    }

    @Test
    fun aRowPutBackIsNeverFolded() {
        val twins = BookTable(listOf(sefil), listOf("Dil"))
        val back = ChangeApplier.apply(twins, listOf(Change.Add(Owner.DAD, sefil.copy(extra = listOf("tr", "12")), headings = listOf("Dil", "Fiyat"))))
        assertEquals(listOf("Dil", "Fiyat"), back.table.extraHeaders) // its column comes back with it
        assertEquals(listOf(sefil.copy(extra = listOf("", "")), sefil.copy(extra = listOf("tr", "12"))), back.table.books)
    }

    @Test
    fun thousandsOfEditsOfTwinsStayQuick() {
        val rows = List(3_500) { Book("Kitap $it", "Yazar", "A$it") } + List(3_500) { Book("Kitap $it", "Yazar", "B$it") }
        val edits = rows.map { Change.Edit(Owner.ME, it.copy(note = "eski"), it.copy(note = "eski", shelf = it.shelf + "x")) }
        val adds = rows.map { Change.Add(Owner.ME, it.copy(shelf = "C")) }
        val started = System.nanoTime()
        val books = ChangeApplier.apply(BookTable(rows), edits + adds).table.books
        val millis = (System.nanoTime() - started) / 1_000_000
        assertEquals(rows.map { it.shelf + "x" }, books.take(7_000).map { it.shelf })
        assertEquals(10_500, books.size) // the second twin's copy joins the first one's on shelf C
        assertEquals(true, millis < 2_000)
    }

    @Test
    fun aWishIsListedOnceWhateverItsDetails() {
        val wishes = BookTable(listOf(Book("Kar Tanesi", "Orhan Pamir", note = "Ali önerdi", extra = listOf("120"))), listOf("Fiyat"))
        fun land(vararg changes: Change) = ChangeApplier.apply(wishes, changes.toList(), BookList.WISHES)
        val again = Change.Add(Owner.ME, Book("KAR TANESİ", "orhan pamir", copies = 3, signed = true, note = "başka"), list = BookList.WISHES)
        assertEquals(wishes.books, land(again).table.books)
        assertEquals(emptyList<ChangeApplier.Note>(), land(again).surprises)
        // found without the signed mark, and the title alone is not enough
        assertEquals(0, land(Change.Remove(Owner.ME, Book("Kar Tanesi", "Orhan Pamir", signed = true), list = BookList.WISHES)).table.books.size)
        assertEquals(listOf(Outcome.ALREADY_GONE), land(Change.Remove(Owner.ME, Book("Kar Tanesi"), list = BookList.WISHES)).notes.map { it.outcome })
        // put back by undo: a row of its own unless the very same row is there, its cells under their own headings
        val back = Change.Add(Owner.ME, Book("Kar Tanesi", "Orhan Pamir", extra = listOf("2", "90")), list = BookList.WISHES, headings = listOf("Adet", "Fiyat"))
        assertEquals(listOf("Fiyat", "Adet"), land(back).table.extraHeaders)
        assertEquals(listOf("90", "2"), land(back).table.books[1].extra)
        val same = Change.Add(Owner.ME, wishes.books[0], list = BookList.WISHES, headings = listOf("Fiyat"))
        assertEquals(1, land(same).table.books.size)
    }

    @Test
    fun editFindsTheRowExactlyThenLoosely() {
        val moved = sefil.copy(shelf = "B2")
        assertEquals(listOf(Outcome.APPLIED), outcomes(Change.Edit(Owner.DAD, sefil, moved)))
        assertEquals(moved, books(Change.Edit(Owner.DAD, sefil, moved))[0])

        // someone changed the note in Excel meanwhile; the user only moved the shelf
        val stale = sefil.copy(note = "eski not")
        val edit = Change.Edit(Owner.DAD, stale, stale.copy(shelf = "B2"))
        assertEquals(listOf(Outcome.EDITED_LOOSE_MATCH), outcomes(edit))
        assertEquals(sefil.copy(shelf = "B2"), books(edit)[0]) // the file's note survives, the shelf changes

        // the signed and unsigned rows are different books to an edit too
        val signedEdit = Change.Edit(Owner.DAD, signedRasathane.copy(note = "x"), signedRasathane.copy(note = "x", shelf = "D1"))
        assertEquals("D1", books(signedEdit)[2].shelf)
        assertEquals("C2", books(signedEdit)[1].shelf)
    }

    @Test
    fun editOfAVanishedRowAddsItBack() {
        val gone = Book("Kar Tanesi", "Orhan Pamir", "B4", extra = listOf("")) // shaped like the file, as the app adds it
        val edit = Change.Edit(Owner.DAD, gone, gone.copy(shelf = "B5"))
        assertEquals(listOf(Outcome.ADDED_INSTEAD_OF_EDIT), outcomes(edit))
        assertEquals(gone.copy(shelf = "B5"), books(edit).last())
    }

    @Test
    fun removeTakesTheRowOrReportsItGone() {
        assertEquals(listOf(Outcome.APPLIED), outcomes(Change.Remove(Owner.DAD, sefil)))
        assertEquals(listOf(rasathane, signedRasathane), books(Change.Remove(Owner.DAD, sefil)))

        val loose = Change.Remove(Owner.DAD, rasathane.copy(note = "başka not"))
        assertEquals(listOf(Outcome.APPLIED), outcomes(loose))
        assertEquals(listOf(sefil, signedRasathane), books(loose)) // the unsigned one goes, the signed one stays

        val gone = Change.Remove(Owner.DAD, Book("Kar Tanesi", "Orhan Pamir"))
        assertEquals(listOf(Outcome.ALREADY_GONE), outcomes(gone))
        assertEquals(table.books, books(gone))
    }

    @Test
    fun copiesAddedByOthersMeanwhileStay() {
        val stale = sefil.copy(copies = 1) // the list on screen; the file has 2 by now
        assertEquals(listOf(Outcome.REMOVED_SOME), outcomes(Change.Remove(Owner.DAD, stale)))
        assertEquals(sefil.copy(copies = 1), books(Change.Remove(Owner.DAD, stale))[0])
        assertEquals(2, books(Change.Remove(Owner.DAD, sefil.copy(copies = 5))).size) // fewer than thought: the row goes
        val three = sefil.copy(copies = 3)
        assertEquals(1, books(Change.Edit(Owner.DAD, three, three.copy(copies = 2)))[0].copies) // one less, whatever the count is now
        assertEquals(4, books(Change.Edit(Owner.DAD, stale, stale.copy(copies = 3)))[0].copies)
        assertEquals(1, books(Change.Edit(Owner.DAD, three, three.copy(copies = 1)))[0].copies) // never none
    }

    @Test
    fun aMoveIsAnAddThenARemove() {
        val target = ChangeApplier.apply(BookTable(emptyList()), listOf(Change.Add(Owner.ME, sefil)))
        assertEquals(listOf(sefil), target.table.books)
        val source = ChangeApplier.apply(table, listOf(Change.Remove(Owner.DAD, sefil)))
        assertEquals(2, source.table.books.size)
    }

    @Test
    fun changesApplyInOrderAndKeepExtraHeaders() {
        val fresh = Book("Kar Tanesi", "Orhan Pamir", "B4", extra = listOf("")) // shaped like the file, as the app adds it
        val result = ChangeApplier.apply(
            table,
            listOf(Change.Add(Owner.DAD, fresh), Change.Edit(Owner.DAD, fresh, fresh.copy(shelf = "B5")), Change.Remove(Owner.DAD, sefil)),
        )
        assertEquals(listOf(Outcome.APPLIED, Outcome.APPLIED, Outcome.APPLIED), result.notes.map { it.outcome })
        assertEquals(listOf(rasathane, signedRasathane, fresh.copy(shelf = "B5")), result.table.books)
        assertEquals(listOf("Dil"), result.table.extraHeaders)
        assertEquals(emptyList<ChangeApplier.Note>(), result.surprises)
    }

    @Test
    fun previewIsTheSameTableWithoutChanges() {
        assertEquals(table, ChangeApplier.preview(table, emptyList()))
        assertEquals(null, ChangeApplier.preview(null, listOf(Change.Add(Owner.DAD, sefil))))
        assertEquals(4, ChangeApplier.preview(table, listOf(Change.Add(Owner.DAD, Book("Kar", "Orhan Pamir"))))!!.books.size)
    }

    @Test
    fun identityIgnoresCaseLettersAndSpacing() {
        assertEquals(ChangeApplier.identity(Book("Çatıdaki Rasathane", "Ayşe İnce")), ChangeApplier.identity(Book("  CATIDAKI  RASATHANE ", "ayse ince")))
        assert(ChangeApplier.identity(rasathane) != ChangeApplier.identity(signedRasathane))
        assert(ChangeApplier.identity(Book("Kar", "Orhan Pamir")) != ChangeApplier.identity(Book("Kar", "Leyla Umut")))
    }

    @Test
    fun aMergeOfThousandsOfBooksStaysQuick() {
        val existing = BookTable(List(7_000) { Book("Kitap $it", "Yazar ${it % 300}", "R${it % 50}") })
        val changes = List(7_000) { Change.Add(Owner.ME, Book("Yeni kitap $it", "Yazar ${it % 300}")) } +
            List(500) { Change.Edit(Owner.ME, existing.books[it], existing.books[it].copy(shelf = "Z1")) } +
            List(500) { Change.Remove(Owner.ME, existing.books[6_000 + it]) }
        val started = System.nanoTime()
        val result = ChangeApplier.apply(existing, changes)
        val millis = (System.nanoTime() - started) / 1_000_000
        println("7000 adds, 500 edits, 500 removes on 7000 rows: $millis ms")
        assertEquals(13_500, result.table.books.size)
        assertEquals(true, result.notes.all { it.outcome == Outcome.APPLIED })
        assertEquals("Z1", result.table.books[0].shelf)
        assertEquals(true, millis < 2_000)
    }

    @Test
    fun theSameIdentityTwiceIsCountedRight() {
        // two rows of one book (different shelves): removing one leaves the other findable
        val twice = BookTable(listOf(sefil, sefil.copy(shelf = "B9")))
        val result = ChangeApplier.apply(twice, listOf(Change.Remove(Owner.DAD, sefil), Change.Add(Owner.DAD, sefil.copy(copies = 1, shelf = ""))))
        assertEquals(listOf(sefil.copy(shelf = "B9", copies = 3)), result.table.books)
    }

    @Test
    fun anAppendedBookTakesTheShapeOfTheFilesOwnColumns() {
        val two = BookTable(emptyList(), listOf("Dil", "Fiyat"))
        fun added(vararg cells: String) = ChangeApplier.apply(two, listOf(Change.Add(Owner.ME, Book("Kar Tanesi", extra = cells.toList())))).table.books.single().extra
        assertEquals(listOf("tr", "10"), added("tr", "10"))
        assertEquals(listOf("tr", ""), added("tr"))
        assertEquals(listOf("", ""), added("7", "tr", "10")) // which heading each belonged to is unknown: none goes under a wrong one
    }
}
