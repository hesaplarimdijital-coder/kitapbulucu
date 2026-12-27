package com.hesaplarimdijital.kitapbulucu.store

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookList
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.model.Wishes
import com.hesaplarimdijital.kitapbulucu.xlsx.SheetSpec
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxReader
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.IOException

/**
 * The ways a file, a provider, another person or a second tap can come between the app and a safe
 * write (ARCHITECTURE 7). Everything runs inline; [Docs] fails where a real provider could.
 */
@RunWith(AndroidJUnit4::class)
class StoreSafetyTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val dadUri: Uri = Uri.parse("content://test/Babam.xlsx")
    private val meUri: Uri = Uri.parse("content://test/Benim.xlsx")

    /** [FakeDocuments] plus the ways a real provider fails half-way; each hook works once. */
    private class Docs(private val inner: FakeDocuments = FakeDocuments()) : Documents by inner {
        val bytes get() = inner.bytes
        val infos get() = inner.infos
        val readOnly = HashSet<Uri>()
        /** The next write empties the document and fails, as "wt" does when the space runs out. */
        var emptyOnWrite = false
        /** The next write arrives, but the document cannot be read right after it. */
        var failReadBack = false
        /** The next read gives the bytes as they are, then runs this before anything else happens. */
        var afterRead: (() -> Unit)? = null
        var afterWrite: (() -> Unit)? = null
        var crash: RuntimeException? = null
        private var failNextRead = false

        override fun readBytes(uri: Uri, maxBytes: Int): ByteArray {
            crash?.let { throw it }
            if (failNextRead) {
                failNextRead = false
                throw DocumentException(DocumentFailure.IO, "read back failed")
            }
            val result = inner.readBytes(uri, maxBytes)
            afterRead?.let { hook -> afterRead = null; hook() }
            return result
        }

        override fun writeBytes(uri: Uri, bytes: ByteArray) {
            if (uri in readOnly) throw DocumentException(DocumentFailure.NO_PERMISSION, "view only")
            if (emptyOnWrite) {
                emptyOnWrite = false
                inner.bytes[uri] = ByteArray(0)
                throw DocumentException(DocumentFailure.IO, "no space left")
            }
            inner.writeBytes(uri, bytes)
            afterWrite?.let { hook -> afterWrite = null; hook() }
            if (failReadBack) {
                failReadBack = false
                failNextRead = true
            }
        }
    }

    private val docs = Docs()
    private var now = 1_700_000_000_000L
    private val escaped = ArrayList<Throwable>()

    private fun links() = FileLinks(ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("safety", Context.MODE_PRIVATE))
    private fun cache() = LibraryCache(folder.root.resolve("library"))
    private fun store() = LibraryStore(
        links(), docs, cache(), CoroutineScope(Dispatchers.Unconfined + CoroutineExceptionHandler { _, e -> escaped.add(e) }), io = Dispatchers.Unconfined, clock = { now },
    )

    private fun workbook(vararg books: Book, sheet: String = "Babam", extra: List<String> = emptyList()): ByteArray =
        XlsxWriter.write(listOf(BookTable(books.toList(), extra).toSheetSpec(sheet)))

    /** A sheet written by hand: the cells as given, no header row of the app's own. */
    private fun rawSheet(vararg rows: List<String>): ByteArray = XlsxWriter.write(listOf(SheetSpec.plain("Liste", rows.toList())))

    private fun put(owner: Owner, bytes: ByteArray) {
        val uri = if (owner == Owner.DAD) dadUri else meUri
        links().set(owner, uri, uri.lastPathSegment)
        docs.bytes[uri] = bytes
    }

    private fun started(dad: ByteArray? = null, me: ByteArray? = null): LibraryStore {
        dad?.let { put(Owner.DAD, it) }
        me?.let { put(Owner.ME, it) }
        return store().also { it.start() }
    }

    private fun file(uri: Uri = dadUri): BookTable = BookTable.parse(XlsxReader.read(docs.bytes.getValue(uri).inputStream()).filledSheets.first())!!.table
    private fun fileBooks(uri: Uri = dadUri): List<Book> = file(uri).books

    private fun moved(from: Owner, book: Book, to: Owner): List<Change> {
        val add = Change.Add(to, book)
        return listOf(add, Change.Remove(from, book, waitFor = add.id))
    }

    /** From another thread, as the screen would while the store works. */
    private fun meanwhile(action: () -> Unit) = Thread(action).run { start(); join() }

    private val alfa = Book("Alfa Kitabı", "Yazar Bir", "A1")
    private val beta = Book("Beta Kitabı", "Yazar İki", "B2")
    private val gama = Book("Gama Kitabı", "Yazar Üç", "C3")

    // ------------------------------------------------------------------ columns without a name

    @Test
    fun anUnnamedColumnMayLoseItsLastText() {
        val store = started(rawSheet(listOf("Kitap Adı", "Yazar", "", "Dil"), listOf("Alfa", "Bir", "ödünç", "tr"), listOf("Beta", "İki", "", "en")))
        store.submit(Change.Remove(Owner.DAD, store.state(Owner.DAD).table!!.books[0]))
        assertNull(store.state(Owner.DAD).writeFailure)
        assertEquals(listOf(Book("Beta", "İki", extra = listOf("en"))), fileBooks())
        assertEquals(listOf("Dil"), store.state(Owner.DAD).table!!.extraHeaders)
    }

    // ------------------------------------------------------------------ a document that lost its content

    @Test
    fun anEmptiedDocumentIsNotTakenForANewList() {
        val store = started(workbook(alfa, beta))
        docs.bytes[dadUri] = ByteArray(0) // outside the app
        store.submit(Change.Add(Owner.DAD, gama))
        assertEquals(WriteFailure.CANNOT_READ, store.state(Owner.DAD).writeFailure)
        assertEquals(LoadFailure.DAMAGED, store.state(Owner.DAD).failure)
        assertEquals(0, docs.bytes.getValue(dadUri).size) // nothing was written over it
        assertEquals(listOf(alfa, beta, gama), store.state(Owner.DAD).table!!.books)
        assertEquals(1, store.pendingChanges(Owner.DAD).size)
    }

    @Test
    fun anEmptiedDocumentKeepsItsWishesToo() {
        val wish = Book("Deniz Feneri", "Ferit Ağaoğlu")
        val store = started(XlsxWriter.write(listOf(BookTable(emptyList()).toSheetSpec("Babam"), Wishes.toSheetSpec(BookTable(listOf(wish)), "Alınacaklar")!!)))
        docs.infos[dadUri] = DocumentInfo("Babam", null, null) // no ".xlsx" to go by either
        docs.bytes[dadUri] = ByteArray(0)
        store.refresh()
        assertEquals(LoadFailure.DAMAGED, store.state(Owner.DAD).failure)
        store.submit(Change.Add(Owner.DAD, gama))
        assertEquals(0, docs.bytes.getValue(dadUri).size)
        assertEquals(listOf(wish), store.state(Owner.DAD).wishes!!.books)
    }

    // ------------------------------------------------------------------ other people's copies

    @Test
    fun undoingAnAddLeavesTheCopyTheOtherPersonAdded() {
        val store = started(workbook(alfa))
        docs.bytes[dadUri] = workbook(alfa, gama.copy(shelf = "")) // the father added the book meanwhile
        store.submit(Change.Add(Owner.DAD, gama.copy(shelf = "")), "ekle")
        assertEquals(2, fileBooks().first { it.title == gama.title }.copies)
        store.undo()
        assertEquals(listOf(alfa, gama.copy(shelf = "")), fileBooks())
    }

    @Test
    fun deletingABookLeavesTheCopiesAddedMeanwhile() {
        val store = started(workbook(alfa, beta))
        docs.bytes[dadUri] = workbook(alfa.copy(copies = 3), beta)
        store.submit(Change.Remove(Owner.DAD, alfa))
        assertEquals(listOf(alfa.copy(copies = 2), beta), fileBooks())
        assertEquals(1, store.notices.value.filterIsInstance<StoreNotice.ChangesLanded>().size) // and the user is told
    }

    // ------------------------------------------------------------------ links

    @Test
    fun oneFileCannotBeBothLists() {
        val store = started(workbook(alfa, beta))
        assertFalse(store.relink(Owner.ME, dadUri, "Babam.xlsx"))
        assertNull(links().link(Owner.ME))
        assertEquals(LoadStatus.NOT_LINKED, store.state(Owner.ME).status)
        var created: Boolean? = null
        store.createEmpty(Owner.ME, dadUri) { created = it }
        assertEquals(false, created)
        assertEquals(listOf(alfa, beta), fileBooks()) // not emptied for a new list
    }

    @Test
    fun oneFileLinkedAsBothListsByAnOlderVersionTakesNoMoves() {
        links().set(Owner.ME, dadUri, "Babam.xlsx")
        val store = started(workbook(alfa, beta))
        assertFalse(store.submitAll(moved(Owner.DAD, alfa, Owner.ME), "taşı"))
        assertNull(store.lastStep.value)
        assertEquals(listOf(alfa, beta), fileBooks())
        assertTrue(store.submit(Change.Remove(Owner.DAD, alfa))) // one list at a time is fine
    }

    @Test
    fun aBookMovedToAListWithoutAFileStaysInSight() {
        val store = started(me = workbook(beta, sheet = "Benim"))
        store.submitAll(moved(Owner.ME, beta, Owner.DAD), "taşı")
        assertEquals(listOf(beta), store.state(Owner.ME).table!!.books)
        assertEquals(1, store.index.value!!.search("beta").size)
        assertEquals(listOf(beta), fileBooks(meUri))
        docs.bytes[dadUri] = workbook(alfa)
        store.relink(Owner.DAD, dadUri, null) // now it can go
        assertEquals(listOf(alfa, beta), store.state(Owner.DAD).table!!.books)
        assertEquals(emptyList<Book>(), store.state(Owner.ME).table!!.books)
        assertEquals(emptyList<Book>(), fileBooks(meUri))
    }

    @Test
    fun aFileChosenDuringAReadIsNotForgotten() {
        val right = Uri.parse("content://test/Dogru.xlsx")
        docs.bytes[right] = workbook(beta)
        docs.bytes[dadUri] = workbook(alfa)
        docs.infos[dadUri] = DocumentInfo("Yanlış.xlsx", null, null)
        docs.infos[right] = DocumentInfo("Dogru.xlsx", null, null)
        val store = started()
        docs.afterRead = { meanwhile { store.relink(Owner.DAD, right, null) } }
        store.relink(Owner.DAD, dadUri, null)
        assertEquals(right, links().link(Owner.DAD)!!.uri)
        assertEquals("Dogru.xlsx", links().link(Owner.DAD)!!.displayName)
        assertEquals(listOf(beta), store.state(Owner.DAD).table!!.books)
        assertNull(store.updated.value) // another file, not a changed one
    }

    @Test
    fun aSheetChosenDuringAReadIsShown() {
        val bytes = XlsxWriter.write(listOf(BookTable(listOf(alfa)).toSheetSpec("Bir"), BookTable(listOf(beta)).toSheetSpec("İki")))
        val store = started(bytes)
        docs.afterRead = { meanwhile { store.chooseSheet(Owner.DAD, "İki") } }
        store.refresh()
        assertEquals(listOf(beta), store.state(Owner.DAD).table!!.books)
    }

    @Test
    fun aSheetChosenDuringAWriteIsNotWrittenInto() {
        val store = started(XlsxWriter.write(listOf(BookTable(listOf(alfa)).toSheetSpec("Bir"), BookTable(listOf(beta)).toSheetSpec("İki"))))
        docs.afterRead = { meanwhile { store.chooseSheet(Owner.DAD, "İki") } }
        store.submit(Change.Add(Owner.DAD, gama)) // made to the list on "Bir"
        assertEquals(listOf(listOf(alfa, gama), listOf(beta)), XlsxReader.read(docs.bytes.getValue(dadUri).inputStream()).sheets.map { BookTable.parse(it)!!.table.books })
        assertEquals(listOf(beta), store.state(Owner.DAD).table!!.books)
    }

    @Test
    fun aFileChosenDuringAWriteGetsNeitherTheOldListNorTheChange() {
        val right = Uri.parse("content://test/Dogru.xlsx")
        docs.bytes[right] = workbook(beta)
        val store = started(workbook(alfa))
        docs.afterWrite = { meanwhile { store.relink(Owner.DAD, right, null) } }
        store.submit(Change.Add(Owner.DAD, gama))
        assertEquals(listOf(alfa, gama), fileBooks()) // the write had already gone to the first file
        assertEquals(listOf(beta), fileBooks(right))
        assertEquals(listOf(beta), store.state(Owner.DAD).table!!.books)
        assertEquals(0, store.state(Owner.DAD).pendingChanges)
        assertEquals(listOf(beta), BookTable.parse(XlsxReader.read(cache().load(Owner.DAD)!!.bytes.inputStream()).sheets.single())!!.table.books)
    }

    @Test
    fun anUnlinkedListStaysUnlinkedWhenAReadComesBack() {
        val store = started(workbook(alfa))
        docs.bytes[dadUri] = workbook(alfa, beta)
        docs.afterRead = { meanwhile { store.unlink(Owner.DAD) } }
        store.refresh()
        assertEquals(LoadStatus.NOT_LINKED, store.state(Owner.DAD).status)
        assertNull(cache().load(Owner.DAD))
    }

    // ------------------------------------------------------------------ unexpected errors

    @Test
    fun anUnexpectedErrorIsAFailedReadNotACrash() {
        val store = started(workbook(alfa))
        docs.crash = IllegalStateException("provider")
        store.refresh()
        assertEquals(LoadStatus.FAILED, store.state(Owner.DAD).status)
        store.submit(Change.Add(Owner.DAD, gama))
        assertNotNull(store.state(Owner.DAD).writeFailure)
        assertEquals(emptyList<Throwable>(), escaped)
        docs.crash = null
        store.refresh()
        assertEquals(LoadStatus.READY, store.state(Owner.DAD).status)
        assertEquals(listOf(alfa, gama), fileBooks())
    }

    // ------------------------------------------------------------------ writes that keep failing

    @Test
    fun aListThatCannotBeWrittenIsStillRead() {
        val store = started(workbook(alfa))
        docs.readOnly.add(dadUri)
        store.submit(Change.Add(Owner.DAD, gama))
        docs.bytes[dadUri] = workbook(alfa, beta)
        store.refresh()
        val state = store.state(Owner.DAD)
        assertEquals(listOf(alfa, beta, gama), state.table!!.books)
        assertEquals(WriteFailure.NO_PERMISSION, state.writeFailure)
        assertEquals(1, state.pendingChanges)
        assertEquals(LoadStatus.READY, state.status)
    }

    @Test
    fun aCsvChosenWhileChangesWaitIsShown() {
        val store = started(workbook(alfa))
        docs.readOnly.add(dadUri)
        store.submit(Change.Add(Owner.DAD, gama))
        val csv = Uri.parse("content://test/liste.csv")
        docs.bytes[csv] = "Kitap Adı;Yazar\nBeta;İki\n".toByteArray()
        store.relink(Owner.DAD, csv, "liste.csv")
        assertEquals(listOf(Book("Beta", "İki"), gama), store.state(Owner.DAD).table!!.books)
        assertEquals(WriteFailure.NOT_XLSX, store.state(Owner.DAD).writeFailure)
    }

    @Test
    fun theOtherListsTroubleDoesNotHoldUpMine() {
        val store = started(workbook(alfa), workbook(beta, sheet = "Benim"))
        docs.readOnly.add(dadUri)
        store.submitAll(moved(Owner.ME, beta, Owner.DAD), "taşı")
        store.submit(Change.Add(Owner.ME, gama))
        assertEquals(listOf(beta, gama), fileBooks(meUri)) // the moved book stays until the father's file has it
        assertEquals(1, store.pendingChanges(Owner.ME).size)
        val again = beta.copy(shelf = "", note = "yenisi")
        store.submit(Change.Add(Owner.ME, again)) // the same book waits its turn
        assertEquals(listOf(beta, gama), fileBooks(meUri))
        docs.readOnly.clear()
        store.refresh()
        assertEquals(listOf(alfa, beta), fileBooks())
        assertEquals(listOf(gama, again), fileBooks(meUri))
        assertEquals(0, store.pendingChanges(Owner.ME).size)
    }

    @Test
    fun aPastedControlCharacterDoesNotBlockTheList() {
        val store = started(workbook(alfa))
        store.submit(Change.Add(Owner.DAD, Book("Yapış\u0002tırma \uD83D", "PDF\u0000", note = "\uFFFEnot")))
        assertNull(store.state(Owner.DAD).writeFailure)
        assertEquals(listOf(alfa, Book("Yapıştırma", "PDF", note = "not")), fileBooks())
        store.submit(Change.Add(Owner.DAD, Book("Sayfa\u000C", "Yeni\u0007"), list = BookList.WISHES))
        assertNull(store.state(Owner.DAD).writeFailure)
        assertEquals(listOf(Book("Sayfa", "Yeni")), store.state(Owner.DAD).wishes!!.books)
    }

    @Test
    fun aCharacterThatBlockedAnOlderVersionGoesWithTheUpdate() {
        val pending = folder.root.resolve("library/pending.json")
        PendingChanges(pending).add(Change.Add(Owner.DAD, Book("Yapış\u0002tırma", "PDF")))
        val store = started(workbook(alfa))
        assertNull(store.state(Owner.DAD).writeFailure)
        assertEquals(listOf(alfa, Book("Yapıştırma", "PDF")), fileBooks())
    }

    @Test
    fun undoingAStepThatWasNeverWrittenLeavesNothingWaiting() {
        val store = started(workbook(alfa), workbook(beta, sheet = "Benim"))
        docs.readOnly.add(dadUri)
        store.submit(Change.Add(Owner.DAD, gama), "ekle")
        assertTrue(store.undo())
        assertEquals(0, store.pendingChanges(Owner.DAD).size)
        assertEquals(0, store.state(Owner.DAD).pendingChanges)
        assertEquals(listOf(alfa), store.state(Owner.DAD).table!!.books)
        store.submitAll(moved(Owner.ME, beta, Owner.DAD), "taşı")
        store.undo()
        assertEquals(0, store.pendingChanges(Owner.DAD).size + store.pendingChanges(Owner.ME).size)
        assertEquals(listOf(beta), store.state(Owner.ME).table!!.books)
        assertEquals(listOf(beta), fileBooks(meUri))
    }

    @Test
    fun undoingAStepThatMayBeInTheFileTakesItBack() {
        val store = started(workbook(alfa))
        docs.failReadBack = true
        store.submit(Change.Add(Owner.DAD, gama), "ekle")
        assertEquals(WriteFailure.READ_BACK, store.state(Owner.DAD).writeFailure)
        assertEquals(listOf(alfa, gama), fileBooks()) // it did arrive
        store.undo()
        assertEquals(0, store.pendingChanges(Owner.DAD).size)
        assertEquals(listOf(alfa), fileBooks())
    }

    @Test
    fun undoDuringTheWriteTakesTheChangeBack() {
        val store = started(workbook(alfa))
        docs.afterRead = { meanwhile { store.undo() } }
        store.submit(Change.Add(Owner.DAD, gama), "ekle")
        assertEquals(listOf(alfa), fileBooks())
        assertEquals(listOf(alfa), store.state(Owner.DAD).table!!.books)
        assertEquals(0, store.pendingChanges(Owner.DAD).size)
    }

    // ------------------------------------------------------------------ backups and undo

    @Test
    fun aRestoredBackupEndsTheUndoHistory() {
        val store = started(workbook(alfa, beta))
        store.submit(Change.Remove(Owner.DAD, alfa), "sil")
        store.restore(Owner.DAD, store.backups(Owner.DAD).first().file)
        assertNull(store.lastStep.value)
        assertFalse(store.canUndo)
        assertFalse(store.undo())
        assertEquals(listOf(alfa, beta), fileBooks())
    }

    @Test
    fun anotherFileEndsTheUndoHistory() {
        val store = started(workbook(alfa, beta))
        store.submit(Change.Remove(Owner.DAD, alfa), "sil")
        val other = Uri.parse("content://test/Baska.xlsx")
        docs.bytes[other] = workbook(alfa)
        store.relink(Owner.DAD, other, null)
        assertNull(store.lastStep.value)
        assertFalse(store.undo())
        assertEquals(listOf(alfa), fileBooks(other))
    }

    @Test
    fun stepsOfTheOtherListAloneStayInTheHistory() {
        val store = started(workbook(alfa, beta), workbook(beta, sheet = "Benim"))
        assertNull(store.undoLabel.value)
        store.submit(Change.Add(Owner.ME, gama), "ekle")
        store.submit(Change.Remove(Owner.DAD, alfa), "sil")
        assertEquals("sil", store.undoLabel.value)
        store.dismissLastStep()
        assertEquals("sil", store.undoLabel.value) // the bar goes, the step stays
        store.restore(Owner.DAD, store.backups(Owner.DAD).first().file)
        assertEquals("ekle", store.undoLabel.value)
        assertTrue(store.undo())
        assertEquals(listOf(beta), fileBooks(meUri))
        assertNull(store.undoLabel.value)
    }

    @Test
    fun aBackupRestoredDuringAWriteStays() {
        val store = started(workbook(alfa, beta))
        store.submit(Change.Remove(Owner.DAD, alfa))
        val backup = store.backups(Owner.DAD).first().file
        var restored: Boolean? = null
        docs.afterRead = { meanwhile { store.restore(Owner.DAD, backup) { restored = it } } }
        store.submit(Change.Add(Owner.DAD, gama))
        assertEquals(true, restored)
        assertEquals(listOf(alfa, beta), fileBooks())
        assertEquals(listOf(alfa, beta), store.state(Owner.DAD).table!!.books)
        assertEquals(0, store.pendingChanges(Owner.DAD).size)
    }

    // ------------------------------------------------------------------ export and notices

    @Test
    fun anExportWaitsForTheLists() {
        put(Owner.DAD, workbook(alfa))
        val store = store() // the app was closed behind the file picker: nothing is read yet
        val target = Uri.parse("content://test/Kitaplar.xlsx")
        docs.bytes[target] = ByteArray(0)
        var done: Boolean? = null
        store.exportTo(target) { done = it }
        assertEquals(true, done)
        assertEquals(listOf(alfa), fileBooks(target))
    }

    @Test
    fun aListThatCannotBeReadIsNotExportedAsEmpty() {
        put(Owner.DAD, workbook(alfa))
        docs.bytes.remove(dadUri)
        val store = started()
        val target = Uri.parse("content://test/Kitaplar.xlsx")
        var done: Boolean? = null
        store.exportTo(target) { done = it }
        assertEquals(false, done)
        assertNull(docs.bytes[target])
    }

    @Test
    fun aWriteEndsTheProblemsItReplaced() {
        val store = started(rawSheet(listOf("Kitap Adı", "Yazar", "Adet"), listOf("Alfa", "Bir", "iki tane")))
        assertEquals(1, store.state(Owner.DAD).problems.size)
        store.submit(Change.Add(Owner.DAD, gama))
        assertEquals(emptyList<BookTable.Problem>(), store.state(Owner.DAD).problems)
    }

    @Test
    fun anUnreadableListOfWaitingChangesIsSaidOnce() {
        put(Owner.DAD, workbook(alfa))
        folder.root.resolve("library").mkdirs()
        folder.root.resolve("library/pending.json").writeText("{bozuk")
        assertEquals(listOf(StoreNotice.PendingUnreadable), store().also { it.start() }.notices.value)
        assertEquals(emptyList<StoreNotice>(), store().also { it.start() }.notices.value)
    }

    // ------------------------------------------------------------------ the same book in two rows

    @Test
    fun undoingADeletePutsTheRowBackNextToItsTwin() {
        val twin = alfa.copy(shelf = "Z9", note = "ikinci", isbn = "9780000000001")
        val store = started(workbook(alfa, twin))
        store.submit(Change.Remove(Owner.DAD, twin), "sil")
        assertEquals(listOf(alfa), fileBooks())
        store.undo()
        assertEquals(setOf(alfa, twin), fileBooks().toSet())
        assertEquals(2, fileBooks().size)
    }

    @Test
    fun aBookMovedOntoItsTwinBringsItsDetails() {
        val book = Book("Kar", "X", "A1", isbn = "978", note = "Dedemden kaldı")
        val mine = Book("Kar", "X", note = "Ciltli")
        val store = started(workbook(book), workbook(mine, sheet = "Benim"))
        store.submitAll(moved(Owner.DAD, book, Owner.ME), "taşı")
        assertEquals(listOf(Book("Kar", "X", "A1", copies = 2, isbn = "978", note = "Ciltli; Dedemden kaldı")), fileBooks(meUri))
        store.undo()
        assertEquals(listOf(mine), fileBooks(meUri))
        assertEquals(listOf(book), fileBooks())
    }

    /** After delete + undo and after add + undo the file holds exactly the rows it had, whatever rows of one book it has. */
    @Test
    fun undoGivesBackExactlyTheRowsOfBefore() {
        val kar = Book("Kar", "X", "A1", extra = listOf("", "tr"))
        val tables = listOf(
            listOf(kar, kar.copy(shelf = "B2", publisher = "Can")),
            listOf(kar, kar), // two rows that say the same
            listOf(kar, kar.copy(shelf = "")),
            listOf(kar.copy(note = "a"), kar.copy(note = "b", copies = 2), beta.copy(extra = listOf("ödünç", ""))),
            listOf(kar.copy(extra = listOf("ödünç", "tr")), kar.copy(shelf = "B2")), // the only text of an unnamed column
        )
        for (rows in tables) {
            val sheet = rawSheet(
                listOf("Kitap Adı", "Yazar", "Raf", "Adet", "Yayınevi", "Not", "", "Dil"),
                *rows.map { listOf(it.title, it.author, it.shelf, it.copies.toString(), it.publisher, it.note) + it.extra }.toTypedArray(),
            )
            val store = started(sheet)
            /** Each row with how often it is there; a column that left the file and came back may stand in another place. */
            fun rows(table: BookTable) = table.books.groupingBy { book ->
                book.copy(extra = emptyList()) to table.extraHeaders.zip(book.extra).filter { it.second.isNotEmpty() }.toSet()
            }.eachCount()
            val table = store.state(Owner.DAD).table!!
            val before = table.books
            repeat(before.size) { // the row put back goes to the end, so the first one is a different one each time
                store.submit(Change.Remove(Owner.DAD, store.state(Owner.DAD).table!!.books[0]), "sil")
                assertEquals(before.size - 1, fileBooks().size)
                store.undo()
                assertNull(store.state(Owner.DAD).writeFailure)
                assertEquals(rows(table), rows(file()))
            }
            val added = listOf(Book("Kar", "X"), Book("KAR", "x", "A1", 2, note = "yeni"), Book("Kar", "X", "C9"), Book("Kar", "X", publisher = "YKY"))
            for (book in added) {
                store.submit(Change.Add(Owner.DAD, book.copy(extra = List(before[0].extra.size) { "" })), "ekle")
                store.undo()
                assertNull(store.state(Owner.DAD).writeFailure)
                assertEquals(book.toString(), rows(table), rows(file()))
            }
            folder.root.resolve("library").deleteRecursively()
        }
    }

    // ------------------------------------------------------------------ writes that were not confirmed

    @Test
    fun anAddThatReachedTheFileIsNotMadeTwice() {
        val store = started(workbook(alfa, beta))
        docs.failReadBack = true
        store.submit(Change.Add(Owner.DAD, gama))
        store.refresh()
        assertEquals(listOf(alfa, beta, gama), fileBooks())
        assertEquals(listOf(alfa, beta, gama), store.state(Owner.DAD).table!!.books)
        assertNull(store.state(Owner.DAD).writeFailure)
        assertEquals(0, store.state(Owner.DAD).pendingChanges)
    }

    @Test
    fun aRemoveThatReachedTheFileDoesNotTakeTheTwin() {
        val twin = alfa.copy(shelf = "Z9", note = "ikinci")
        val store = started(workbook(alfa, twin, beta))
        docs.failReadBack = true
        store.submit(Change.Remove(Owner.DAD, alfa))
        store.refresh()
        assertEquals(listOf(twin, beta), fileBooks())
    }

    @Test
    fun aNewTitleThatReachedTheFileIsNotAddedAgain() {
        val store = started(workbook(alfa, beta))
        docs.failReadBack = true
        store.submit(Change.Edit(Owner.DAD, alfa, alfa.copy(title = "Bambaşka")))
        store.refresh()
        assertEquals(listOf(alfa.copy(title = "Bambaşka"), beta), fileBooks())
    }

    @Test
    fun aKilledAppDoesNotWriteTheSameChangeAgain() {
        val library = folder.root.resolve("library")
        val atDeath = folder.root.resolve("at-death")
        started(workbook(alfa, beta)).apply {
            docs.afterWrite = { library.copyRecursively(atDeath) }
            submit(Change.Add(Owner.DAD, gama))
        }
        library.deleteRecursively()
        atDeath.copyRecursively(library) // the app's own storage as it was when the process died
        store().start()
        assertEquals(listOf(alfa, beta, gama), fileBooks())
    }

    /** The device was full when a written change was to be taken off the waiting list, had room again for the next write, and then the app was killed. */
    @Test
    fun aChangeTheWaitingListStillNamesIsNotMadeAgain() {
        val twin = alfa.copy(shelf = "Z9", note = "ikinci")
        put(Owner.DAD, workbook(beta))
        put(Owner.ME, workbook(alfa, twin, beta, sheet = "Benim"))
        docs.readOnly.add(dadUri)
        val library = folder.root.resolve("library")
        val atDeath = folder.root.resolve("at-death")
        var full = false
        val pending = PendingChanges(library.resolve("pending.json")) { file, bytes -> if (full) throw IOException("no space left") else file.writeBytes(bytes) }
        val store = LibraryStore(links(), docs, cache(), CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined, clock = { now }, pending = pending)
        store.start()
        store.submitAll(moved(Owner.ME, beta, Owner.DAD), "taşı") // waits for my father's file all along
        docs.afterWrite = { full = true }
        store.submit(Change.Remove(Owner.ME, alfa))
        assertEquals(listOf(twin, beta), fileBooks(meUri))
        val before = docs.bytes.getValue(meUri)
        store.submit(Change.Add(Owner.ME, gama))
        assertTrue(before.contentEquals(docs.bytes.getValue(meUri))) // nothing is written while it cannot be noted what waits
        assertEquals(WriteFailure.BACKUP, store.state(Owner.ME).writeFailure)
        full = false
        docs.afterWrite = { library.copyRecursively(atDeath) }
        store.refresh()
        assertEquals(listOf(twin, beta, gama), fileBooks(meUri))
        library.deleteRecursively()
        atDeath.copyRecursively(library)
        store().start()
        assertEquals(listOf(twin, beta, gama), fileBooks(meUri))
    }

    @Test
    fun aWriteCutShortIsFinishedByTheNextOne() {
        val store = started(workbook(alfa, beta))
        docs.emptyOnWrite = true
        store.submit(Change.Add(Owner.DAD, gama))
        assertEquals(WriteFailure.CANNOT_WRITE, store.state(Owner.DAD).writeFailure)
        store.refresh()
        assertEquals(listOf(alfa, beta, gama), fileBooks())
        assertNull(store.state(Owner.DAD).writeFailure)
    }

    @Test
    fun aWriteCutShortIsFinishedAfterARestart() {
        started(workbook(alfa, beta)).apply {
            docs.emptyOnWrite = true
            submit(Change.Add(Owner.DAD, gama))
        }
        val store = store()
        store.start()
        assertEquals(listOf(alfa, beta, gama), fileBooks())
        assertNotNull(store.state(Owner.DAD).table)
    }

    @Test
    fun aSaveOnTopOfAnUnconfirmedWriteKeepsBoth() {
        val store = started(workbook(alfa, beta))
        val delta = Book("Delta Kitabı", "Yazar Dört")
        docs.failReadBack = true
        store.submit(Change.Add(Owner.DAD, gama))
        docs.bytes[dadUri] = workbook(alfa, beta, gama, delta)
        store.refresh()
        assertEquals(listOf(alfa, beta, gama, delta), fileBooks())
    }

    @Test
    fun aHalfWrittenWishListIsFinishedToo() {
        val wish = Book("Deniz Feneri", "Ferit Ağaoğlu")
        val store = started(workbook(alfa))
        docs.failReadBack = true
        store.submit(Change.Add(Owner.DAD, wish, list = BookList.WISHES))
        docs.emptyOnWrite = true
        store.submitAll(listOf(Change.Add(Owner.DAD, wish), Change.Remove(Owner.DAD, wish, list = BookList.WISHES)))
        store.refresh()
        assertEquals(listOf(alfa, wish), fileBooks())
        assertEquals(emptyList<Book>(), store.state(Owner.DAD).wishes!!.books)
        assertEquals(1, XlsxReader.read(docs.bytes.getValue(dadUri).inputStream()).sheets.size)
        assertNull(store.state(Owner.DAD).writeFailure)
    }

    /** Only what the app's own write left behind is replaced; a file somebody put there is not. */
    @Test
    fun anotherFileInThePlaceOfAHalfWrittenOneIsLeftAlone() {
        for (other in listOf("Kitap Adı;Yazar\nBeta;İki\n".toByteArray(), rawSheet(listOf("bir", "iki"), listOf("üç", "dört")), byteArrayOf(0, 1, 2, 3))) {
            val store = started(workbook(alfa))
            docs.emptyOnWrite = true
            store.submit(Change.Add(Owner.DAD, gama))
            docs.bytes[dadUri] = other
            store.refresh()
            assertTrue(other.contentEquals(docs.bytes.getValue(dadUri)))
            assertEquals(1, store.pendingChanges(Owner.DAD).size)
            folder.root.resolve("library").deleteRecursively()
        }
    }

    @Test
    fun aMergeOfThousandsIsJudgedQuickly() {
        val books = List(5_000) { Book("Kitap $it", "Yazar ${it % 300}", "A${it % 40}") }
        val store = started(workbook(alfa))
        docs.failReadBack = true
        store.submitAll(books.map { Change.Add(Owner.DAD, it) })
        docs.bytes[dadUri] = XlsxWriter.write(listOf(BookTable(fileBooks() + beta).toSheetSpec("Babam")))
        val started = System.nanoTime()
        store.refresh()
        val millis = (System.nanoTime() - started) / 1_000_000
        assertEquals(5_002, fileBooks().size)
        assertEquals(0, store.pendingChanges(Owner.DAD).size)
        assertTrue("5,000 changes took $millis ms", millis < 5_000)
    }

    /** The copy arrived unseen, and the next try does not get far enough to find out: the list must not count it twice meanwhile. */
    @Test
    fun aChangeInTheFileAndStillWaitingShowsOnce() {
        val store = started(workbook(alfa, beta))
        docs.failReadBack = true
        store.submit(Change.Add(Owner.DAD, alfa))
        docs.readOnly.add(dadUri)
        store.submit(Change.Add(Owner.DAD, gama))
        assertEquals(WriteFailure.NO_PERMISSION, store.state(Owner.DAD).writeFailure)
        assertEquals(listOf(alfa.copy(copies = 2), beta, gama), store.state(Owner.DAD).table!!.books)
        docs.readOnly.clear()
        store.refresh()
        assertEquals(listOf(alfa.copy(copies = 2), beta, gama), fileBooks())
    }

    @Test
    fun aSaveInsteadOfAnUnconfirmedWriteStillGetsTheChange() {
        val store = started(workbook(alfa, beta))
        val delta = Book("Delta Kitabı", "Yazar Dört")
        docs.failReadBack = true
        store.submit(Change.Add(Owner.DAD, gama))
        docs.bytes[dadUri] = workbook(alfa, beta, delta)
        store.refresh()
        assertEquals(listOf(alfa, beta, delta, gama), fileBooks())
    }

    @Test
    fun aSaveBetweenTheReadAndTheWriteIsKept() {
        val store = started(workbook(alfa))
        docs.afterRead = { docs.bytes[dadUri] = workbook(alfa, beta) }
        store.submit(Change.Add(Owner.DAD, gama))
        assertEquals(listOf(alfa, beta, gama), fileBooks())
    }

    @Test
    fun aDocumentThatNeverStandsStillIsNotWrittenOver() {
        val store = started(workbook(alfa))
        var saves = 0
        fun saveAgain() {
            docs.bytes[dadUri] = workbook(alfa, beta.copy(copies = ++saves))
            docs.afterRead = ::saveAgain
        }
        docs.afterRead = ::saveAgain
        store.submit(Change.Add(Owner.DAD, gama))
        docs.afterRead = null
        assertEquals(WriteFailure.CANNOT_WRITE, store.state(Owner.DAD).writeFailure)
        assertEquals(listOf(alfa, beta.copy(copies = saves)), fileBooks()) // nobody's save was lost
        store.refresh()
        assertEquals(listOf(alfa, beta.copy(copies = saves), gama), fileBooks())
    }

    // ------------------------------------------------------------------ sheets

    @Test
    fun aRenamedSheetIsNotReplacedByAnother() {
        val old = BookTable(listOf(beta)).toSheetSpec("Eski")
        fun file(name: String) = XlsxWriter.write(listOf(old, BookTable(listOf(alfa)).toSheetSpec(name)))
        val store = started(file("Kitaplar"))
        store.chooseSheet(Owner.DAD, "Kitaplar")
        assertEquals(listOf(alfa), store.state(Owner.DAD).table!!.books)
        docs.bytes[dadUri] = file("Kitaplar 2026")
        store.refresh()
        assertEquals(listOf(alfa), store.state(Owner.DAD).table!!.books)
        assertEquals("Kitaplar 2026", links().sheetName(Owner.DAD)) // the choice goes with it
        docs.bytes[dadUri] = file("Kitaplar 2027")
        store.submit(Change.Add(Owner.DAD, gama)) // renamed again right before a write
        val sheets = XlsxReader.read(docs.bytes.getValue(dadUri).inputStream()).sheets
        assertEquals(listOf(listOf(beta), listOf(alfa, gama)), sheets.map { BookTable.parse(it)!!.table.books })
        assertEquals("Kitaplar 2027", links().sheetName(Owner.DAD))
    }

    @Test
    fun aChosenSheetThatIsGoneIsAskedAboutNotGuessed() {
        fun sheet(name: String, vararg books: Book) = BookTable(books.toList()).toSheetSpec(name)
        val wish = Wishes.toSheetSpec(BookTable(listOf(Book("Deniz Feneri"))), "Alınacaklar")!!
        for (left in listOf(listOf(sheet("Eski", beta), wish), listOf(sheet("Eski", beta), sheet("Yeni", gama), sheet("Daha yeni", gama), wish))) {
            val store = started(XlsxWriter.write(listOf(sheet("Eski", beta), sheet("Kitaplar", alfa), wish)))
            store.chooseSheet(Owner.DAD, "Kitaplar")
            docs.bytes[dadUri] = XlsxWriter.write(left)
            store.refresh()
            val state = store.state(Owner.DAD)
            assertEquals(LoadFailure.SHEET_GONE, state.failure)
            assertEquals(listOf(alfa), state.table!!.books) // the last good list stays
            assertEquals(left.dropLast(1).map { it.name }, state.sheetNames) // the to-buy sheet is not offered

            store.submit(Change.Add(Owner.DAD, gama))
            assertEquals(WriteFailure.CANNOT_READ, store.state(Owner.DAD).writeFailure)
            assertEquals(LoadFailure.SHEET_GONE, store.state(Owner.DAD).failure)
            assertEquals(left.dropLast(1).map { it.name }, store.state(Owner.DAD).sheetNames)
            assertEquals(left.size, XlsxReader.read(docs.bytes.getValue(dadUri).inputStream()).sheets.size)
            assertEquals(listOf(beta), fileBooks()) // nothing went into another sheet

            store.chooseSheet(Owner.DAD, "Eski")
            assertEquals(listOf(beta, gama), store.state(Owner.DAD).table!!.books)
            folder.root.resolve("library").deleteRecursively()
            links().clear(Owner.DAD)
        }
    }

    @Test
    fun aChosenSheetThatWasEmptiedStaysChosen() {
        val old = BookTable(listOf(beta)).toSheetSpec("Eski")
        val store = started(XlsxWriter.write(listOf(old, BookTable(listOf(alfa)).toSheetSpec("Kitaplar"))))
        store.chooseSheet(Owner.DAD, "Kitaplar")
        docs.bytes[dadUri] = XlsxWriter.write(listOf(old, SheetSpec.plain("Kitaplar", emptyList())))
        store.refresh()
        assertEquals(emptyList<Book>(), store.state(Owner.DAD).table!!.books)
        store.submit(Change.Add(Owner.DAD, gama))
        assertEquals(listOf(beta), fileBooks())
        assertEquals(listOf(gama), store.state(Owner.DAD).table!!.books)
    }
}
