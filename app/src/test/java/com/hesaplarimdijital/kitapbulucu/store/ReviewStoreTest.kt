package com.hesaplarimdijital.kitapbulucu.store

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.importing.MergePlan
import com.hesaplarimdijital.kitapbulucu.model.BookColumn
import com.hesaplarimdijital.kitapbulucu.model.ColumnMapping
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.xlsx.SheetSpec
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxReader
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

/** Written by the independent review of 1.5.0; every test says what the app should do, an ignored one what it does not do yet (the finding of that number). */
@RunWith(AndroidJUnit4::class)
class ReviewStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val dadUri: Uri = Uri.parse("content://test/Babam.xlsx")
    private val meUri: Uri = Uri.parse("content://test/Benim.xlsx")
    private val library get() = folder.root.resolve("library")

    private class Docs(val inner: FakeDocuments = FakeDocuments()) : Documents by inner {
        val bytes get() = inner.bytes
        var onInfo: (() -> Unit)? = null
        var afterWrite: (() -> Unit)? = null
        /** A write leaves only the first half and fails, as when the connection to the provider is lost. */
        var cutWrites = false
        var emptyWrites = false
        val log = ArrayList<String>()

        override fun info(uri: Uri): DocumentInfo? {
            onInfo?.let { onInfo = null; it() }
            return inner.info(uri)
        }

        override fun readBytes(uri: Uri, maxBytes: Int): ByteArray {
            log.add("read ${uri.lastPathSegment}")
            return inner.readBytes(uri, maxBytes)
        }

        override fun writeBytes(uri: Uri, bytes: ByteArray) {
            log.add("write ${uri.lastPathSegment}")
            if (cutWrites || emptyWrites) {
                inner.bytes[uri] = if (emptyWrites) ByteArray(0) else bytes.copyOf(bytes.size / 2)
                throw DocumentException(DocumentFailure.IO, "lost the connection")
            }
            inner.writeBytes(uri, bytes)
            afterWrite?.let { afterWrite = null; it() }
        }
    }

    private val docs = Docs()
    private var now = 1_700_000_000_000L

    private fun links() = FileLinks(ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("review", Context.MODE_PRIVATE))
    private fun store() = LibraryStore(links(), docs, LibraryCache(library), CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined, clock = { now += 60_000; now })

    private fun workbook(vararg books: Book, sheet: String = "Babam", extra: List<String> = emptyList()): ByteArray =
        XlsxWriter.write(listOf(BookTable(books.toList(), extra).toSheetSpec(sheet)))

    private fun plain(name: String, vararg rows: List<String>) = SheetSpec.plain(name, rows.toList())

    private fun started(dad: ByteArray? = null, me: ByteArray? = null): LibraryStore {
        dad?.let { links().set(Owner.DAD, dadUri, "Babam.xlsx"); docs.bytes[dadUri] = it }
        me?.let { links().set(Owner.ME, meUri, "Benim.xlsx"); docs.bytes[meUri] = it }
        return store().also { it.start() }
    }

    private fun file(uri: Uri = dadUri): BookTable = BookTable.parse(XlsxReader.read(docs.bytes.getValue(uri).inputStream()).filledSheets.first())!!.table

    private val alfa = Book("Alfa Kitabı", "Yazar Bir", "A1")
    private val beta = Book("Beta Kitabı", "Yazar İki", "B2")
    private val gama = Book("Gama Kitabı", "Yazar Üç", "C3")

    // ------------------------------------------------------------------ an undo that carries cells of the file's own columns

    /** A move fills the empty "Dil" of the row it joins; afterwards somebody adds a column in Excel; then "Geri al". */
    @Test
    fun undoingAMoveAfterAColumnWasAddedDoesNotBlockTheList() {
        val store = started(workbook(alfa.copy(extra = listOf("")), beta.copy(extra = listOf("en")), extra = listOf("Dil")), workbook(alfa.copy(shelf = "", extra = listOf("tr")), sheet = "Benim", extra = listOf("Dil")))
        val mine = store.state(Owner.ME).table!!.books[0]
        store.submitAll(BookMove.changes(Owner.ME, mine, Owner.DAD, mine, 0), "taşındı")
        assertEquals(listOf("tr"), file().books[0].extra)
        val there = file()
        docs.bytes[dadUri] = workbook(*there.books.map { it.copy(extra = it.extra + "") }.toTypedArray(), extra = listOf("Dil", "Fiyat"))
        store.refresh()
        store.undo()
        val restarted = store()
        restarted.start()
        restarted.submit(Change.Add(Owner.DAD, gama), "eklendi")
        assertEquals("write=${restarted.state(Owner.DAD).writeFailure}", 3, file().books.size)
    }

    /** The same undo, but somebody typed something into another column of that row meanwhile. */
    @Test
    fun undoingAMoveLeavesWhatOthersTypedIntoAnotherColumn() {
        val columns = listOf("Dil", "Fiyat")
        val store = started(workbook(alfa.copy(extra = listOf("", "")), extra = columns), workbook(alfa.copy(shelf = "", extra = listOf("tr", "")), sheet = "Benim", extra = columns))
        val mine = store.state(Owner.ME).table!!.books[0]
        store.submitAll(BookMove.changes(Owner.ME, mine, Owner.DAD, mine, 0), "taşındı")
        docs.bytes[dadUri] = workbook(*file().books.map { it.copy(extra = listOf(it.extra[0], "50 TL")) }.toTypedArray(), extra = columns)
        store.refresh()
        store.undo()
        assertEquals("50 TL", file().books[0].extra[1])
    }

    /** A move waits (offline); somebody inserts a column before "Dil" in the target; the cell must not land under it. */
    @Ignore("R-12")
    @Test
    fun aMovedCellStaysUnderItsHeadingWhenAColumnIsInsertedMeanwhile() {
        val store = started(workbook(beta.copy(extra = listOf("en")), extra = listOf("Dil")), workbook(alfa.copy(extra = listOf("tr")), sheet = "Benim", extra = listOf("Dil")))
        docs.bytes[dadUri] = workbook(beta.copy(extra = listOf("10", "en")), extra = listOf("Fiyat", "Dil"))
        val mine = store.state(Owner.ME).table!!.books[0]
        store.submitAll(BookMove.changes(Owner.ME, mine, Owner.DAD, mine, 0), "taşındı")
        val moved = file().books.first { it.title == alfa.title }
        assertEquals(listOf("", "tr"), moved.extra)
    }

    // ------------------------------------------------------------------ values that never read back

    /** A row of Babam.xlsx with nothing but a shelf (a divider), or nothing but a cell beside the table, is moved as the screens do it. */
    @Test
    fun movingARowWithNothingButAShelfDoesNotBlockTheOtherList() {
        val store = started(workbook(alfa, Book("", shelf = "B2")), workbook(beta, sheet = "Benim"))
        val divider = store.state(Owner.DAD).table!!.books[1]
        store.submitAll(BookMove.changes(Owner.DAD, divider, Owner.ME, divider.copy(shelf = ""), 0), "taşındı")
        val restarted = store()
        restarted.start()
        restarted.submit(Change.Add(Owner.ME, gama), "eklendi")
        assertEquals("write=${restarted.state(Owner.ME).writeFailure}", listOf(beta, gama), file(meUri).books)
    }

    @Test
    fun aHugeCountDoesNotBlockTheList() {
        val store = started(workbook(beta))
        store.submit(Change.Add(Owner.DAD, alfa.copy(copies = 1_402_894_627)), "eklendi") // an ISBN-10 typed into Adet
        store.submit(Change.Add(Owner.DAD, alfa.copy(copies = 1_402_894_627)), "eklendi")
        assertNull(store.state(Owner.DAD).writeFailure)
    }

    /** The columns of this row were filled by someone else after the move: the same undo, through a restart, with only an unnamed column gone. */
    @Test
    fun undoingAMoveAfterAColumnLeftTheFileDoesNotBlockTheList() {
        val store = started(workbook(alfa.copy(extra = listOf("")), extra = listOf("Dil")), workbook(alfa.copy(shelf = "", extra = listOf("tr")), sheet = "Benim", extra = listOf("Dil")))
        val mine = store.state(Owner.ME).table!!.books[0]
        store.submitAll(BookMove.changes(Owner.ME, mine, Owner.DAD, mine, 0), "taşındı")
        docs.bytes[dadUri] = workbook(*file().books.map { it.copy(extra = emptyList()) }.toTypedArray())
        store.refresh()
        store.undo()
        assertNull(store.state(Owner.DAD).writeFailure)
    }

    /** One cell far below the end of another sheet (Ctrl+End, a stray key) must not stop the list from being written. */
    @Test
    fun aStrayCellAtTheEndOfAnotherSheetDoesNotBlockTheList() {
        val rows = List(1_048_575) { emptyList<String>() } + listOf(listOf("", "", "", "x"))
        val one = XlsxWriter.write(listOf(BookTable(listOf(alfa)).toSheetSpec("Babam"), plain("Notlar", listOf("", "", "", "x"))))
        // the same workbook with the cell on row 1048576, as Excel stores it: one <row>, not a million
        val bytes = rezip(one) { name, xml -> if (name.endsWith("sheet2.xml")) xml.replace("r=\"1\"", "r=\"1048576\"").replace(Regex("(r=\"[A-Z]+)1\""), "$11048576\"") else xml }
        assertEquals(rows.size, XlsxReader.read(bytes.inputStream()).sheets[1].rows.size)
        val store = started(bytes)
        var error: Throwable? = null
        try {
            store.submit(Change.Add(Owner.DAD, beta))
        } catch (e: OutOfMemoryError) {
            error = e
        }
        assertNull("$error", error)
        assertNull(store.state(Owner.DAD).writeFailure)
    }

    private fun rezip(bytes: ByteArray, change: (String, String) -> String): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { zip ->
            java.util.zip.ZipInputStream(bytes.inputStream()).use { input ->
                generateSequence { input.nextEntry }.forEach { entry ->
                    zip.putNextEntry(java.util.zip.ZipEntry(entry.name))
                    zip.write(change(entry.name, input.readBytes().toString(Charsets.UTF_8)).toByteArray())
                    zip.closeEntry()
                }
            }
        }
        return out.toByteArray()
    }

    // ------------------------------------------------------------------ the write journal

    /** Killed after pending.json was saved and before the note was deleted. Much later a sync leaves the file empty. */
    @Test
    fun aStaleNoteDoesNotBringBackAnOldList() {
        val store = started(workbook(alfa))
        val atDeath = folder.root.resolve("note")
        docs.afterWrite = { library.listFiles { f -> f.name.startsWith("writing-") }!!.forEach { it.copyTo(File(atDeath, it.name)) } }
        store.submit(Change.Add(Owner.DAD, beta))
        atDeath.listFiles()!!.forEach { it.copyTo(File(library, it.name), overwrite = true) }
        // the father adds a book from his device, this one reads it
        docs.bytes[dadUri] = workbook(alfa, beta, gama)
        store().apply { start() }
        docs.bytes[dadUri] = ByteArray(0)
        val later = store()
        later.start()
        later.submit(Change.Add(Owner.DAD, Book("Yeni")))
        // either everything is there or nothing was written: never an old list presented as the current one
        val titles = if (docs.bytes.getValue(dadUri).isEmpty()) null else file().books.map { it.title }
        assertTrue("$titles", titles == null || titles.containsAll(listOf(alfa.title, beta.title, gama.title)))
    }

    private val blocked get() = listOf("", "-a", "-b").map { File(library, "writing-DAD-after$it.xlsx") }

    /** No room for the new bytes of the next note: every free name for them is taken by a folder. */
    private fun blockNote() = blocked.forEach { file ->
        if (file.isFile && file.name != "writing-DAD-after.xlsx") return@forEach
        file.delete()
        file.mkdirs()
    }
    private fun unblockNote() = blocked.forEach { if (it.isDirectory) it.delete() }

    /** The write was cut short; at the retry the device is full, so the new note cannot be saved. Once there is room again the list must repair itself. */
    @Test
    fun aRetryThatCannotNoteItselfDoesNotForgetTheHalfWrite() {
        val store = started(workbook(alfa))
        docs.emptyWrites = true
        store.submit(Change.Add(Owner.DAD, beta))
        docs.emptyWrites = false
        docs.onInfo = { blockNote() } // after the note was read, before the next one is written
        store.refresh()
        assertEquals(WriteFailure.BACKUP, store.state(Owner.DAD).writeFailure)
        unblockNote()
        store.refresh()
        assertNull("${store.state(Owner.DAD).writeFailure} ${store.state(Owner.DAD).failure}", store.state(Owner.DAD).writeFailure)
        assertEquals(listOf(alfa, beta), file().books)
    }

    /** The write arrived but was not confirmed; the retry cannot note itself; the app restarts. The deleted twin must not take the other row along. */
    @Test
    fun aRetryThatCannotNoteItselfDoesNotRepeatTheChange() {
        val twin = alfa.copy(shelf = "Z9", note = "imzasız kopya")
        val store = started(workbook(alfa, twin))
        docs.afterWrite = { throw DocumentException(DocumentFailure.IO, "close failed") }
        store.submit(Change.Remove(Owner.DAD, alfa))
        assertEquals(listOf(twin), file().books)
        docs.onInfo = { blockNote() }
        store.submit(Change.Add(Owner.DAD, beta))
        unblockNote()
        store().start()
        assertEquals(listOf(twin, beta), file().books)
    }

    // ------------------------------------------------------------------ backups

    /** The write is cut short on every retry (one a minute): the ten backups must not all become copies of the same two files. */
    @Test
    fun retriesOfACutWriteDoNotPushOutTheBackups() {
        val store = started(workbook(alfa))
        repeat(9) { store.submit(Change.Add(Owner.DAD, Book("Kitap $it"))) }
        val before = store.backups(Owner.DAD).map { LibraryCache.hashOf(it.file.readBytes()) }.toSet()
        docs.cutWrites = true
        store.submit(Change.Add(Owner.DAD, gama))
        repeat(10) { store.refresh() }
        val left = store.backups(Owner.DAD).map { LibraryCache.hashOf(it.file.readBytes()) }.toSet()
        assertTrue("of ${before.size} backups ${before.intersect(left).size} are left", before.intersect(left).size >= before.size - 2)
    }

    /** The oldest backup is chosen; the write fails. It must still be there to try again. */
    @Test
    fun aFailedRestoreKeepsTheChosenBackup() {
        val store = started(workbook(alfa))
        repeat(12) { store.submit(Change.Add(Owner.DAD, Book("Kitap $it"))) }
        val chosen = store.backups(Owner.DAD).last()
        docs.cutWrites = true
        var ok: Boolean? = null
        store.restore(Owner.DAD, chosen.file) { ok = it }
        assertEquals(false, ok)
        assertTrue(chosen.file.exists())
    }

    // ------------------------------------------------------------------ choosing files

    /** "Tek Excel olarak dışa aktar" and the picker's own "replace this file?" on Benim.xlsx. */
    @Test
    fun anExportNeverReplacesAListsOwnFile() {
        val store = started(workbook(alfa), workbook(beta, sheet = "Benim"))
        store.exportTo(meUri)
        store.refresh()
        assertEquals(listOf(beta), store.state(Owner.ME).table!!.books)
    }

    @Test
    fun aNewListNeverReplacesTheListsOwnFile() {
        val store = started(workbook(alfa))
        store.createEmpty(Owner.DAD, dadUri)
        assertEquals(listOf(alfa), file().books)
    }

    /** No sheet was ever chosen (there was one). In Excel a sheet of lent books is put before it; then a book is edited in the app. */
    @Test
    fun aSheetPutFirstInExcelIsNotTakenForTheList() {
        val list = BookTable(listOf(alfa, beta)).toSheetSpec("Babam")
        val store = started(XlsxWriter.write(listOf(list)))
        docs.bytes[dadUri] = XlsxWriter.write(listOf(BookTable(listOf(Book("Ödünç verilen"))).toSheetSpec("Ödünç"), list))
        store.refresh()
        assertEquals(listOf(alfa, beta), store.state(Owner.DAD).table?.books)

        // the same after a restart with the sheet renamed meanwhile, and for what is written
        docs.bytes[dadUri] = XlsxWriter.write(listOf(BookTable(listOf(Book("Ödünç verilen"))).toSheetSpec("Ödünç"), BookTable(listOf(alfa, beta)).toSheetSpec("Evdekiler")))
        val restarted = store()
        restarted.start()
        assertEquals(listOf(alfa, beta), restarted.state(Owner.DAD).table?.books)
        restarted.submit(Change.Add(Owner.DAD, gama))
        val sheets = XlsxReader.read(docs.bytes.getValue(dadUri).inputStream()).sheets
        assertEquals(listOf("Ödünç", "Evdekiler"), sheets.map { it.name })
        assertEquals(listOf(alfa, beta, gama), BookTable.parse(sheets[1])!!.table.books)
    }

    /** The first sheet of the file was empty when it was linked; the list comes later, on another sheet. */
    @Test
    fun anEmptySheetIsNotSettledOn() {
        val store = started(XlsxWriter.write(listOf(plain("Sayfa1"))))
        docs.bytes[dadUri] = XlsxWriter.write(listOf(plain("Sayfa1"), BookTable(listOf(alfa)).toSheetSpec("Kitaplar")))
        store.refresh()
        assertEquals(listOf(alfa), store.state(Owner.DAD).table!!.books)
    }

    /** Columns mapped by hand on a file that has the app's own headings (title and author typed the wrong way round); then somebody saves it. */
    @Ignore("R-14: no screen offers a mapping for a file with headings the app knows")
    @Test
    fun aMappingIsNotAppliedAgainToWhatTheAppWrote() {
        val store = started(workbook(Book("Yazar Bir", "Alfa Kitabı", "A1")))
        val columns = BookColumn.entries.associateBy { it.ordinal } + mapOf(0 to BookColumn.AUTHOR, 1 to BookColumn.TITLE)
        store.setMapping(Owner.DAD, ColumnMapping.of(XlsxReader.read(docs.bytes.getValue(dadUri).inputStream()).sheets[0], 0, columns))
        assertEquals(listOf(alfa), store.state(Owner.DAD).table!!.books)
        store.submit(Change.Add(Owner.DAD, beta))
        docs.bytes[dadUri] = workbook(*file().books.toTypedArray(), gama)
        store.refresh()
        assertEquals(listOf(alfa, beta, gama), store.state(Owner.DAD).table!!.books)
    }

    /** What a write takes from a sheet typed by hand, without a word: the line above the headings and a count that is not a number. */
    @Ignore("R-10: the line above the headings; the count is in BookTableTest")
    @Test
    fun theFirstWriteKeepsWhatWasTypedByHand() {
        val store = started(XlsxWriter.write(listOf(plain("Babam", listOf("Dedemin kitapları, 2024"), listOf("Kitap Adı", "Yazar", "Adet"), listOf("Alfa", "Bir", "2 tane")))))
        store.submit(Change.Add(Owner.DAD, beta))
        val cells = XlsxReader.read(docs.bytes.getValue(dadUri).inputStream()).sheets[0].rows.flatten()
        assertTrue("${cells.filter { it.isNotEmpty() }}", cells.any { "Dedemin" in it } && cells.any { "2 tane" in it || it == "2" })
    }

    /** The list has one signed copy; the father's file has the book, unsigned, on two shelves. The same file is merged twice. */
    @Test
    fun mergingTheSameFileTwiceAddsNothingTheSecondTime() {
        val file = BookTable(listOf(Book("Kar", "Yazar", "A1", 3), Book("Kar", "Yazar", "B2", 3)))
        var list = listOf(Book("Kar", "Yazar", signed = true))
        val seen = ArrayList<List<Book>>()
        repeat(2) {
            val plan = MergePlan.plan(Owner.ME, list, file)
            list = ChangeApplier.apply(BookTable(list), MergePlan.changes(plan, MergePlan.Choices())!!.first).table.books
            seen.add(list)
        }
        assertEquals(seen[0].sumOf { it.copies }, seen[1].sumOf { it.copies })
    }

    // ------------------------------------------------------------------ cost

    /** A save reads its file three times (before, right before writing, after) and writes it once; the other list is read once. */
    @Test
    fun costOfOneSave() {
        val store = started(workbook(alfa), workbook(beta, sheet = "Benim"))
        docs.log.clear()
        store.submit(Change.Add(Owner.DAD, gama))
        assertEquals(listOf("read Babam.xlsx", "read Babam.xlsx", "write Babam.xlsx", "read Babam.xlsx", "read Benim.xlsx"), docs.log)
    }
}
