package com.hesaplarimdijital.kitapbulucu.store

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxReader
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

/**
 * One of several copies goes to the other list: at no moment, whatever fails, is the copy missing
 * from both files. The documents are watched: every write checks that the copies in the two files
 * together never fall below what there was.
 */
@RunWith(AndroidJUnit4::class)
class PartialMoveTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val dadUri: Uri = Uri.parse("content://test/Babam.xlsx")
    private val meUri: Uri = Uri.parse("content://test/Benim.xlsx")
    private val documents = FakeDocuments()
    private val sefil = Book("Sefil Fenerciler", "Halit Oruç", "A1", 3)
    private val rasathane = Book("Çatıdaki Rasathane", "Ayşe İnce", "C2")
    private val mine = Book("SEFİL FENERCİLER", "Halit Oruç", "1B", 1, note = "Benimki")
    private var now = 1_700_000_000_000L

    /** The fewest copies of Sefil the two files held together after any write. */
    private var fewest = Int.MAX_VALUE
    private val writes = ArrayList<Uri>()

    private val watched = object : Documents by documents {
        override fun writeBytes(uri: Uri, bytes: ByteArray) {
            documents.writeBytes(uri, bytes)
            writes.add(uri)
            fewest = minOf(fewest, copies(dadUri) + copies(meUri))
        }
    }

    private fun workbook(books: List<Book>, extraHeaders: List<String> = emptyList()): ByteArray =
        XlsxWriter.write(listOf(BookTable(books, extraHeaders).toSheetSpec("Liste")))

    private fun fileBooks(uri: Uri): List<Book> =
        BookTable.parse(XlsxReader.read(documents.bytes.getValue(uri).inputStream()).sheets.single())!!.table.books

    private fun copies(uri: Uri) = fileBooks(uri).filter { ChangeApplier.identity(it) == ChangeApplier.identity(sefil) }.sumOf { it.copies }

    private fun open(): LibraryStore {
        val links = FileLinks(ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("partial-move", Context.MODE_PRIVATE))
        links.set(Owner.DAD, dadUri, "Babam.xlsx")
        links.set(Owner.ME, meUri, "Benim.xlsx")
        return LibraryStore(links, watched, LibraryCache(folder.root.resolve("library")), CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined, clock = { now }).also { it.start() }
    }

    private fun store(dad: List<Book> = listOf(sefil, rasathane), me: List<Book> = emptyList()): LibraryStore {
        documents.bytes[dadUri] = workbook(dad)
        documents.bytes[meUri] = workbook(me)
        return open()
    }

    private val arrived = sefil.copy(copies = 1, shelf = "")
    private val rest = sefil.copy(copies = 2)

    private fun LibraryStore.moveOne() = submitAll(BookMove.changes(Owner.DAD, sefil, Owner.ME, arrived, stay = 2), "taşındı")
    private fun LibraryStore.moveAll() = submitAll(BookMove.changes(Owner.DAD, sefil, Owner.ME, sefil.copy(shelf = ""), stay = 0), "taşındı")
    private fun LibraryStore.waiting() = pendingChanges(Owner.DAD).size + pendingChanges(Owner.ME).size
    private fun LibraryStore.shown(owner: Owner) = state(owner).table!!.books

    @Test
    fun theTargetIsWrittenFirst() {
        val store = store()
        store.moveOne()
        assertEquals(listOf(meUri, dadUri), writes)
        assertEquals(listOf(arrived), fileBooks(meUri))
        assertEquals(listOf(rest, rasathane), fileBooks(dadUri))
        assertEquals(3, fewest)
        assertEquals(0, store.waiting())
    }

    @Test
    fun aFailedTargetWriteLeavesTheSourceAlone() {
        val store = store()
        documents.failures[meUri] = DocumentFailure.IO
        store.moveOne()
        store.submit(Change.Edit(Owner.DAD, rasathane, rasathane.copy(shelf = "D1"))) // behind the held change, so it waits as well
        store.refresh()
        assertEquals(emptyList<Uri>(), writes)
        assertEquals(listOf(sefil, rasathane), fileBooks(dadUri))
        assertEquals(listOf(rest, rasathane.copy(shelf = "D1")), store.shown(Owner.DAD)) // shown as moved
        assertEquals(1, store.pendingChanges(Owner.ME).size)
        assertEquals(2, store.pendingChanges(Owner.DAD).size)

        documents.failures.clear()
        open() // the app was closed meanwhile
        assertEquals(listOf(meUri, dadUri), writes)
        assertEquals(listOf(arrived), fileBooks(meUri))
        assertEquals(listOf(rest, rasathane.copy(shelf = "D1")), fileBooks(dadUri))
        assertEquals(3, fewest)
    }

    @Test
    fun undoPutsTheCopyBackBeforeItLeaves() {
        val store = store()
        store.moveOne()
        writes.clear()
        documents.failures[dadUri] = DocumentFailure.IO // the old file cannot be written just now
        store.undo()
        assertEquals(listOf(arrived), fileBooks(meUri))
        assertEquals(listOf(rest, rasathane), fileBooks(dadUri))
        documents.failures.clear()
        store.refresh()
        assertEquals(listOf(dadUri, meUri), writes)
        assertEquals(listOf(sefil, rasathane), fileBooks(dadUri))
        assertEquals(emptyList<Book>(), fileBooks(meUri))
        assertEquals(3, fewest)
        assertEquals(0, store.waiting())
    }

    @Test
    fun undoOfACopyThatJoinedARowWaitsToo() {
        val store = store(me = listOf(mine))
        store.moveOne()
        assertEquals(listOf(mine.copy(copies = 2)), fileBooks(meUri)) // its own shelf and note stay
        writes.clear()
        documents.failures[dadUri] = DocumentFailure.IO
        store.undo()
        store.refresh()
        assertEquals(listOf(mine.copy(copies = 2)), fileBooks(meUri))
        documents.failures.clear()
        store.refresh()
        assertEquals(listOf(dadUri, meUri), writes)
        assertEquals(listOf(sefil, rasathane), fileBooks(dadUri))
        assertEquals(listOf(mine), fileBooks(meUri))
        assertEquals(4, fewest)
    }

    @Test
    fun undoBeforeAnythingWasWrittenEndsWhereItBegan() {
        val store = store(me = listOf(mine))
        documents.failures[meUri] = DocumentFailure.IO
        store.moveOne()
        store.undo()
        assertEquals(listOf(sefil, rasathane), store.shown(Owner.DAD))
        documents.failures.clear()
        store.refresh()
        assertEquals(listOf(sefil, rasathane), fileBooks(dadUri))
        assertEquals(listOf(mine), fileBooks(meUri))
        assertEquals(0, store.waiting())
        assertTrue(fewest >= 4)
    }

    @Test
    fun aWholeMoveAndItsUndoKeepTheOrder() {
        val store = store(me = listOf(mine))
        store.moveAll()
        assertEquals(listOf(rasathane), fileBooks(dadUri))
        assertEquals(listOf(mine.copy(copies = 4)), fileBooks(meUri))
        documents.failures[dadUri] = DocumentFailure.IO
        store.undo()
        assertEquals(listOf(mine.copy(copies = 4)), fileBooks(meUri)) // an Edit undoes the Add here, and it waits for the book to be back
        documents.failures.clear()
        store.refresh()
        assertEquals(setOf(sefil, rasathane), fileBooks(dadUri).toSet()) // with its old shelf
        assertEquals(listOf(mine), fileBooks(meUri))
        assertEquals(4, fewest)
    }

    @Test
    fun aCopyDroppedByARestoreStaysWhereItWas() {
        for (whole in listOf(false, true)) {
            val store = store()
            now += 60_000
            store.submit(Change.Add(Owner.ME, rasathane)) // so that my list has a backup
            val backup = store.backups(Owner.ME).first()
            documents.failures[meUri] = DocumentFailure.IO
            if (whole) store.moveAll() else store.moveOne()
            assertEquals(1, store.pendingChanges(Owner.DAD).size)

            documents.failures.clear()
            var ok: Boolean? = null
            store.restore(Owner.ME, backup.file) { ok = it }
            assertEquals(true, ok)
            assertEquals(0, store.waiting())
            assertEquals(emptyList<Book>(), fileBooks(meUri))
            assertEquals(listOf(sefil, rasathane), fileBooks(dadUri))
            assertEquals(listOf(sefil, rasathane), store.shown(Owner.DAD)) // the screen says so too
        }
    }

    @Test
    fun unlinkingTheTargetHoldsTheMove() {
        val store = store()
        documents.failures[meUri] = DocumentFailure.IO
        store.moveOne()
        documents.failures.clear()
        store.unlink(Owner.ME)
        store.refresh()
        assertEquals(listOf(sefil, rasathane), fileBooks(dadUri))
        store.relink(Owner.ME, meUri, "Benim.xlsx")
        assertEquals(listOf(arrived), fileBooks(meUri))
        assertEquals(listOf(rest, rasathane), fileBooks(dadUri))
    }

    /** Queued by an older version: the cells of my father's own column went along to a file without it, and no write succeeded. */
    @Test
    fun aMoveStuckOnAForeignColumnLands() {
        val priced = sefil.copy(extra = listOf("10"))
        documents.bytes[dadUri] = workbook(listOf(priced), listOf("Fiyat"))
        documents.bytes[meUri] = workbook(listOf(rasathane))
        val add = Change.Add(Owner.ME, priced)
        PendingChanges(folder.root.resolve("library").resolve("pending.json")).addAll(listOf(add, Change.Remove(Owner.DAD, priced, waitFor = add.id)))
        val store = open()
        assertNull(store.state(Owner.ME).writeFailure)
        assertEquals(listOf(rasathane, sefil), fileBooks(meUri))
        assertEquals(emptyList<Book>(), fileBooks(dadUri))
        assertEquals(0, store.waiting())
    }
}
