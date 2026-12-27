package com.hesaplarimdijital.kitapbulucu.store

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.model.Wishes
import com.hesaplarimdijital.kitapbulucu.xlsx.SheetSpec
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxReader
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException

/** Written by a second independent review, of what was changed after the first one ([ReviewStoreTest]); every test says what the app should do. */
@RunWith(AndroidJUnit4::class)
class ReviewDeltaTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val dadUri: Uri = Uri.parse("content://test/Babam.xlsx")
    private val library get() = folder.root.resolve("library")

    /** Drive: a write may arrive without anybody hearing of it. */
    private class Docs(val inner: FakeDocuments = FakeDocuments()) : Documents by inner {
        var unconfirmed = false
        override fun writeBytes(uri: Uri, bytes: ByteArray) {
            inner.writeBytes(uri, bytes)
            if (unconfirmed) throw DocumentException(DocumentFailure.IO, "close failed")
        }
    }

    private val docs = Docs()
    private var now = 1_700_000_000_000L
    private var full = false

    private fun disk(file: File, bytes: ByteArray) {
        if (full) throw IOException("no space left")
        file.writeBytes(bytes)
    }

    private fun links() = FileLinks(ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("delta", Context.MODE_PRIVATE))
    private fun store() = LibraryStore(
        links(), docs, LibraryCache(library), CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined, clock = { now += 60_000; now },
        pending = PendingChanges(library.resolve("pending.json"), ::disk), backups = Backups(library.resolve("backups"), write = ::disk), journal = WriteJournal(library, ::disk),
    ).also { it.start() }

    private fun sheet(name: String, vararg books: Book) = BookTable(books.toList()).toSheetSpec(name)
    private fun plain(name: String, vararg rows: List<String>) = SheetSpec.plain(name, rows.toList())
    private fun save(vararg sheets: SheetSpec) { docs.inner.bytes[dadUri] = XlsxWriter.write(sheets.toList()) }
    private fun started(vararg sheets: SheetSpec): LibraryStore {
        links().set(Owner.DAD, dadUri, "Babam.xlsx")
        save(*sheets)
        return store()
    }

    private fun sheets() = XlsxReader.read(docs.inner.bytes.getValue(dadUri).inputStream()).sheets
    private fun inFile(name: String) = BookTable.parse(sheets().first { it.name == name })!!.table.books
    private fun LibraryStore.dad() = state(Owner.DAD)
    private fun LibraryStore.shown() = dad().table?.books

    private val alfa = Book("Alfa Kitabı", "Yazar Bir", "A1")
    private val beta = Book("Beta Kitabı", "Yazar İki", "B2")
    private val gama = Book("Gama Kitabı", "Yazar Üç", "C3")
    private val lent = Book("Ödünç verilen", "Komşu")

    // ------------------------------------------------------------------ the list's sheet

    /** A device updated from a version that remembered no sheet: its cached copy is the file as it is. Only then a sheet is put in front. */
    @Test
    fun aSheetPutFirstAfterTheUpdateIsNotTakenForTheList() {
        started(sheet("Babam", alfa, beta))
        links().setSheetName(Owner.DAD, null) // what 1.4.2 leaves behind
        val updated = store()
        save(sheet("Ödünç", lent), sheet("Babam", alfa, beta))
        updated.refresh()
        assertEquals(listOf(alfa, beta), updated.shown())
        updated.submit(Change.Add(Owner.DAD, gama))
        assertEquals(listOf(lent), inFile("Ödünç"))
        assertEquals(listOf(alfa, beta, gama), inFile("Babam"))
    }

    /** The same, but the sheet was put there while the app was closed for the update. */
    @Test
    fun aSheetPutFirstDuringTheUpdateIsNotTakenForTheList() {
        started(sheet("Babam", alfa, beta))
        links().setSheetName(Owner.DAD, null)
        save(sheet("Ödünç", lent), sheet("Babam", alfa, beta))
        assertEquals(listOf(alfa, beta), store().shown())
    }

    /** The whole list is cut in Excel and pasted into a new sheet; the old sheet stays behind, empty. */
    @Test
    fun aListMovedToANewSheetIsFollowed() {
        val store = started(sheet("Sayfa1", alfa, beta))
        save(plain("Sayfa1"), sheet("Kitaplar", alfa, beta))
        store.refresh()
        assertEquals(listOf(alfa, beta), store.shown())
        store.submit(Change.Add(Owner.DAD, gama))
        assertEquals(listOf(alfa, beta, gama), inFile("Kitaplar"))
    }

    @Test
    fun ordinaryWorkOnTheSheetsStopsNobody() {
        val wish = Wishes.toSheetSpec(BookTable(listOf(Book("Deniz Feneri"))), "Alınacaklar")!!
        val list = sheet("Babam", alfa)
        val files = mapOf(
            "a sheet in front" to listOf(sheet("Ödünç", lent), list),
            "reordered, wishes first" to listOf(wish, sheet("Ödünç", lent), list),
            "renamed, wishes first" to listOf(wish, sheet("Evdekiler", alfa)),
            "an empty one deleted" to listOf(list),
            "another file" to listOf(sheet("Sayfa1", alfa)),
            "an export" to listOf(sheet("MKE", alfa), sheet("Barış", beta)).take(1),
        )
        for ((what, sheets) in files) {
            val store = started(list, plain("Sayfa2"), wish)
            save(*sheets.toTypedArray())
            store.refresh()
            assertEquals(what, listOf(alfa), store.shown())
            store.submit(Change.Add(Owner.DAD, gama))
            assertEquals(what, null, store.dad().writeFailure)
            assertEquals(what, listOf(alfa, gama), store().shown())
            assertTrue(what, !Wishes.isSheetName(links().sheetName(Owner.DAD)!!))
            library.deleteRecursively()
            links().clear(Owner.DAD)
        }
    }

    /** An export of both lists put in the place of the file: nobody can tell which sheet it is, so it is asked, and choosing ends it. */
    @Test
    fun twoStrangeSheetsAreAskedAbout() {
        val store = started(sheet("Babam", alfa))
        save(sheet("MKE", alfa), sheet("Barış", beta))
        store.refresh()
        assertEquals(LoadFailure.SHEET_GONE, store.dad().failure)
        assertEquals(listOf("MKE", "Barış"), store().dad().sheetNames)
        store.chooseSheet(Owner.DAD, "Barış")
        assertEquals(listOf(beta), store.shown())
        // choosing the file anew asks for nothing: the first sheet, as for any new file
        store.relink(Owner.DAD, dadUri, "Babam.xlsx")
        assertEquals(listOf(alfa), store.shown())
    }

    /** Only the to-buy sheet is left, then the list comes back; a workbook with nothing in it, then a list again. */
    @Test
    fun aFileWithoutAListForAWhileComesBack() {
        val wish = Wishes.toSheetSpec(BookTable(listOf(Book("Deniz Feneri"))), "Alınacaklar")!!
        for (gone in listOf(listOf(wish), listOf(plain("Sayfa1")), listOf(plain("Sayfa1"), wish))) for (back in listOf("Babam", "Sayfa1", "Yeni")) {
            val store = started(sheet("Babam", alfa))
            save(*gone.toTypedArray())
            store.refresh()
            assertEquals(listOf(alfa), store.shown()) // the last good list stays
            store.submit(Change.Add(Owner.DAD, gama))
            save(sheet(back, alfa), wish)
            store.refresh()
            assertEquals("$back write=${store.dad().writeFailure}", listOf(alfa, gama), inFile(back))
            library.deleteRecursively()
            links().clear(Owner.DAD)
        }
    }

    /** A text file is named after itself; an .xlsx saved under the same address later is a new list. */
    @Test
    fun aTextFileSettlesOnNoSheet() {
        links().set(Owner.DAD, dadUri, "Babam.csv")
        docs.inner.bytes[dadUri] = "Kitap Adı;Yazar;Raf\nAlfa Kitabı;Yazar Bir;A1\n".toByteArray()
        val store = store()
        assertEquals(listOf(alfa), store.shown())
        assertEquals(null, links().sheetName(Owner.DAD))
        save(sheet("Kitaplar", alfa, beta))
        store.refresh()
        assertEquals(listOf(alfa, beta), store.shown())
        docs.inner.bytes[dadUri] = "Kitap Adı;Yazar;Raf\nAlfa Kitabı;Yazar Bir;A1\n".toByteArray()
        store.refresh()
        assertEquals(listOf(alfa), store.shown())
    }

    /** A backup from before the sheet got its new name is put back. */
    @Test
    fun aBackupWithTheOldSheetNameIsReadAfterItIsPutBack() {
        val store = started(sheet("Ödünç", lent), sheet("Babam", alfa))
        store.chooseSheet(Owner.DAD, "Babam")
        store.submit(Change.Add(Owner.DAD, beta))
        save(sheet("Ödünç", lent), sheet("Evdekiler", alfa, beta))
        store.refresh()
        assertEquals("Evdekiler", links().sheetName(Owner.DAD))
        var ok = false
        store.restore(Owner.DAD, store.backups(Owner.DAD).last().file) { ok = it }
        assertTrue(ok)
        assertEquals(listOf(alfa), store.shown())
    }

    // ------------------------------------------------------------------ while the end of a write is unknown

    /** A write arrived unseen; then the sheet is renamed and another one comes in. The user is asked, so there must be sheets to choose from. */
    @Test
    fun theSheetsAreOfferedWhileTheEndOfAWriteIsUnknown() {
        val store = started(sheet("Babam", alfa))
        docs.unconfirmed = true
        store.submit(Change.Add(Owner.DAD, beta))
        docs.unconfirmed = false
        save(sheet("Ödünç", lent), sheet("Evdekiler", alfa, beta))
        store.refresh()
        assertEquals(LoadFailure.SHEET_GONE, store.dad().failure)
        assertEquals(listOf("Ödünç", "Evdekiler"), store.dad().sheetNames)
        val restarted = store()
        assertEquals(listOf("Ödünç", "Evdekiler"), restarted.dad().sheetNames)
        restarted.chooseSheet(Owner.DAD, "Evdekiler")
        assertEquals(listOf(alfa, beta), restarted.shown()) // and the change is not made twice
        assertEquals(0, restarted.pendingChanges(Owner.DAD).size)
    }

    /** The same with a heading the app does not know: the mapping screen needs the first rows. */
    @Test
    fun theColumnsAreOfferedWhileTheEndOfAWriteIsUnknown() {
        val store = started(sheet("Babam", alfa))
        docs.unconfirmed = true
        store.submit(Change.Add(Owner.DAD, beta))
        docs.unconfirmed = false
        save(plain("Babam", listOf("Neyin nesi", "Kimin"), listOf(alfa.title, alfa.author)))
        store().also { restarted ->
            assertEquals(LoadFailure.NO_HEADER, restarted.dad().failure)
            assertEquals("Neyin nesi", restarted.previews.value[Owner.DAD]?.selectedSheet?.rows?.first()?.first())
        }
    }

    /** A write arrived unseen and the file is view-only from then on, with one more change waiting: what others change must still show. */
    @Test
    fun aListThatMayOnlyBeViewedIsReadAfterAnUnseenWrite() {
        val store = started(sheet("Babam", alfa))
        docs.unconfirmed = true
        store.submit(Change.Add(Owner.DAD, beta))
        docs.unconfirmed = false
        docs.inner.writeFailure = DocumentFailure.NO_PERMISSION
        store.submit(Change.Add(Owner.DAD, gama))
        save(sheet("Babam", alfa, beta, lent))
        store.refresh()
        assertEquals(listOf(alfa, beta, lent, gama), store.shown())
        val restarted = store()
        assertEquals(listOf(alfa, beta, lent, gama), restarted.shown())
        docs.inner.writeFailure = null
        restarted.refresh()
        assertEquals(listOf(alfa, beta, lent, gama), inFile("Babam"))
    }

    // ------------------------------------------------------------------ a full device

    @Test
    fun aFullDeviceHoldsAWriteBackAndNothingIsLostOrMadeTwice() {
        val store = started(sheet("Babam", alfa))
        full = true
        store.submit(Change.Add(Owner.DAD, beta))
        assertEquals(WriteFailure.BACKUP, store.dad().writeFailure)
        assertEquals(listOf(alfa), inFile("Babam"))
        save(sheet("Babam", alfa, lent))
        store.refresh()
        assertEquals(listOf(alfa, lent, beta), store.shown()) // still read
        full = false
        store.refresh()
        assertEquals(listOf(alfa, lent, beta), inFile("Babam"))
        assertEquals(listOf(alfa, lent, beta), store().shown())
        assertEquals(listOf(alfa, lent, beta), inFile("Babam"))
    }

    // ------------------------------------------------------------------ the count

    /** What the cell says, the count read from it and what goes to the note: once, however often the list is saved. */
    @Test
    fun aCountIsReadOnceAndForAll() {
        val cells = listOf(
            Triple("2", 2, ""), Triple("", 1, ""), Triple("02", 2, ""), Triple("2 tane", 2, ""), Triple("2 ADET", 2, ""), Triple("2tane.", 2, ""),
            Triple("iki", 1, "Adet: iki"), Triple("2 (1 ödünç)", 2, "Adet: 2 (1 ödünç)"), Triple("1,5", 1, "Adet: 1,5"), Triple("-1", 1, "Adet: -1"),
            Triple("0", 1, "Adet: 0"), Triple("2.0", 1, "Adet: 2.0"), Triple("9786051234567", 1, "Adet: 9786051234567"), Triple("9".repeat(400), 1, "Adet: " + "9".repeat(400)),
            Triple("2-3", 2, "Adet: 2-3"), Triple("12.05.2020", 1, "Adet: 12.05.2020"), Triple("2147483647", Int.MAX_VALUE, ""), Triple("?", 1, ""),
        )
        val rows = cells.mapIndexed { i, (cell, _, _) -> listOf("Kitap $i", "Yazar", cell, if (i % 2 == 0) "eski not" else "") }
        val expected = cells.mapIndexed { i, (_, copies, remark) -> Book("Kitap $i", "Yazar", copies = copies, note = listOf(if (i % 2 == 0) "eski not" else "", remark).filter { it.isNotEmpty() }.joinToString("; ")) }
        val store = started(plain("Babam", listOf("Kitap Adı", "Yazar", "Adet", "Not"), *rows.toTypedArray(), listOf("", "", "iki", "")))
        assertEquals(expected, store.shown())
        store.submit(Change.Add(Owner.DAD, beta))
        assertEquals(expected + beta, inFile("Babam"))
        store.submit(Change.Add(Owner.DAD, gama))
        assertEquals(expected + beta + gama, inFile("Babam"))
        assertEquals(expected + beta + gama, store().shown())
    }

    /** A move of the only copy 1.4.2 knew of waits; the row says "2 tane". One goes, one stays. */
    @Test
    fun aChangeWaitingFromTheOldVersionMeetsTheNewCount() {
        library.mkdirs()
        PendingChanges(library.resolve("pending.json")).addAll(listOf(Change.Remove(Owner.DAD, alfa.copy(shelf = "")), Change.Edit(Owner.DAD, beta, beta.copy(shelf = "Z9"))))
        started(plain("Babam", listOf("Kitap Adı", "Yazar", "Raf", "Adet"), listOf(alfa.title, alfa.author, "", "2 tane"), listOf(beta.title, beta.author, "B2", "3 tane")))
        assertEquals(listOf(alfa.copy(shelf = ""), beta.copy(shelf = "Z9", copies = 3)), inFile("Babam"))
    }

    /** 1.4.2 showed "2 tane" as one copy, the user made it three there, and that change still waits when the app is updated. */
    @Ignore("D-5: only a change that waits during the update, on a row whose count holds words")
    @Test
    fun aCountSetInTheOldVersionIsNotRaisedByTheNewReading() {
        library.mkdirs()
        PendingChanges(library.resolve("pending.json")).add(Change.Edit(Owner.DAD, alfa, alfa.copy(copies = 3)))
        started(plain("Babam", listOf("Kitap Adı", "Yazar", "Raf", "Adet"), listOf(alfa.title, alfa.author, "A1", "2 tane")))
        assertEquals(3, inFile("Babam")[0].copies)
    }
}
