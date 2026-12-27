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
import com.hesaplarimdijital.kitapbulucu.xlsx.Sheet
import com.hesaplarimdijital.kitapbulucu.xlsx.SheetSpec
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxReader
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.util.zip.ZipInputStream

/** The to-buy list as a second sheet of each person's file, through the real write path. */
@RunWith(AndroidJUnit4::class)
class WishesStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val dadUri: Uri = Uri.parse("content://test/Babam.xlsx")
    private val meUri: Uri = Uri.parse("content://test/Benim.xlsx")
    private val documents = FakeDocuments()
    private var now = 1_700_000_000_000L

    private fun links() = FileLinks(ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("wishes-test", Context.MODE_PRIVATE))
    private fun store() = LibraryStore(links(), documents, LibraryCache(folder.root.resolve("library")), CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined, clock = { now })

    private val dadBooks = listOf(Book("Sefil Fenerciler", "Halit Oruç", "A1", 2), Book("Çatıdaki Rasathane", "Ayşe İnce", "C2"))
    private val myBooks = listOf(Book("Sessiz Harita", "Leyla Umut", "1"))
    private val snow = Book("Kar Tanesi", "Orhan Pamir", publisher = "Pusula", note = "Ali önerdi")
    private val sea = Book("Deniz Feneri", "Ferit Ağaoğlu")

    private fun library(books: List<Book> = myBooks, name: String = "Benim") = BookTable(books).toSheetSpec(name)
    private fun wishSheet(vararg books: Book, name: String = "Alınacaklar") = Wishes.toSheetSpec(BookTable(books.toList()), name)!!
    private fun plain(vararg rows: List<String>, name: String = "Alınacaklar") = SheetSpec.plain(name, rows.toList())
    private fun file(vararg sheets: SheetSpec) = XlsxWriter.write(sheets.toList())

    private fun sheets(uri: Uri = meUri): List<Sheet> = XlsxReader.read(documents.bytes.getValue(uri).inputStream()).sheets
    private fun sheetNames(uri: Uri = meUri) = sheets(uri).map { it.name }
    private fun books(uri: Uri = meUri) = BookTable.parse(sheets(uri).first { !Wishes.isSheetName(it.name) })!!.table.books
    private fun wishes(uri: Uri = meUri) = Wishes.parse(sheets(uri).first { Wishes.isSheetName(it.name) }).table

    private fun LibraryStore.wishTitles(owner: Owner = Owner.ME) = state(owner).wishes!!.books.map { it.title }
    private fun add(book: Book, owner: Owner = Owner.ME) = Change.Add(owner, book, list = BookList.WISHES)
    private fun remove(book: Book, owner: Owner = Owner.ME) = Change.Remove(owner, book, list = BookList.WISHES)

    @Before
    fun linkBothFiles() {
        links().set(Owner.DAD, dadUri, "Babam.xlsx")
        links().set(Owner.ME, meUri, "Benim.xlsx")
        documents.bytes[dadUri] = file(library(dadBooks, "Babam"))
        documents.bytes[meUri] = file(library())
    }

    // ------------------------------------------------------------------ add, edit, delete, undo

    @Test
    fun theFirstWishAddsTheSheetAndLeavesTheLibraryAlone() {
        val store = store()
        assertNull(store.state(Owner.ME).wishes)
        store.start()
        assertEquals(emptyList<Book>(), store.state(Owner.ME).wishes!!.books)
        assertNull(store.state(Owner.ME).wishesBlocked)
        val library = store.state(Owner.ME).table
        val index = store.index.value
        val dadFile = documents.bytes[dadUri]

        assertTrue(store.submit(add(snow.copy(title = " Kar  Tanesi", shelf = "A1", copies = 3)), "Eklendi"))
        assertEquals(1, documents.writes)
        assertEquals(listOf("Benim", "Alınacaklar"), sheetNames())
        assertEquals(listOf(listOf("Kitap Adı", "Yazar", "Yayınevi", "Not"), listOf("Kar Tanesi", "Orhan Pamir", "Pusula", "Ali önerdi")), sheets()[1].rows)
        assertEquals(myBooks, books())
        assertEquals(listOf(snow), store.state(Owner.ME).wishes!!.books) // a wish has no shelf and no count
        assertEquals(LoadStatus.READY, store.state(Owner.ME).status)
        assertEquals(0, store.state(Owner.ME).pendingChanges)
        assertSame(library, store.state(Owner.ME).table) // nothing of the library was rebuilt
        assertSame(index, store.index.value)
        assertSame(dadFile, documents.bytes[dadUri])
        val xml = ZipInputStream(documents.bytes.getValue(meUri).inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.first { it.name == "xl/worksheets/sheet2.xml" }
            zip.readBytes().toString(Charsets.UTF_8)
        }
        assertTrue(xml.contains("state=\"frozen\"") && xml.contains("""<c r="A1" s="1"""") && xml.contains("""<col min="1" max="1" width="44"""))

        // a file that never used the list never gets the sheet
        store.submit(Change.Add(Owner.DAD, snow))
        assertEquals(listOf("Babam"), sheetNames(dadUri))
    }

    @Test
    fun theLastWishTakesTheSheetWithItAndUndoBringsItBack() {
        documents.bytes[meUri] = file(library(), wishSheet(snow))
        val store = store()
        store.start()
        assertEquals(listOf("Kar Tanesi"), store.wishTitles())
        store.submit(remove(store.state(Owner.ME).wishes!!.books.single()), "Silindi")
        assertEquals(listOf("Benim"), sheetNames())
        assertEquals(myBooks, books())
        assertEquals(emptyList<String>(), store.wishTitles())
        assertTrue(store.undo())
        assertEquals(listOf("Benim", "Alınacaklar"), sheetNames())
        assertEquals(listOf(snow), wishes().books)
        assertTrue(store.notices.value.none { it is StoreNotice.ChangesLanded })
    }

    @Test
    fun editsAndUndoesInItsOwnSheet() {
        documents.bytes[meUri] = file(library(), wishSheet(snow, sea))
        val store = store()
        store.start()
        store.submit(Change.Edit(Owner.ME, sea, sea.copy(note = "ikinci el"), list = BookList.WISHES), "Düzenlendi")
        assertEquals(listOf(snow, sea.copy(note = "ikinci el")), wishes().books)
        assertEquals(myBooks, books())
        store.undo()
        assertEquals(listOf(snow, sea), wishes().books)
        store.submit(add(Book("Yeni Kitap")), "Eklendi")
        assertEquals(listOf("Kar Tanesi", "Deniz Feneri", "Yeni Kitap"), store.wishTitles())
        store.undo()
        assertEquals(listOf(snow, sea), wishes().books)
        assertEquals(listOf(snow, sea), store.state(Owner.ME).wishes!!.books)
        // the same book in the library is another matter: neither list touches the other
        store.submit(Change.Add(Owner.ME, snow))
        assertEquals(myBooks + snow, books())
        assertEquals(listOf(snow, sea), wishes().books)
        store.submit(Change.Remove(Owner.ME, snow))
        assertEquals(myBooks, books())
        assertEquals(listOf(snow, sea), wishes().books)
    }

    @Test
    fun aWishAlreadyListedIsNotAddedAgain() {
        documents.bytes[meUri] = file(library(), wishSheet(snow))
        val store = store()
        store.start()
        assertTrue(store.submit(add(Book("KAR TANESİ", "orhan pamir", signed = true, note = "başka")), "Eklendi"))
        assertEquals(listOf(snow), wishes().books)
        assertEquals(0, store.state(Owner.ME).pendingChanges)
        assertTrue(store.notices.value.none { it is StoreNotice.ChangesLanded })
        store.undo() // nothing was added, so nothing is taken back
        assertEquals(listOf(snow), wishes().books)
        store.submit(add(Book("Kar Tanesi", "Başka Biri")))
        assertEquals(2, wishes().books.size)
    }

    // ------------------------------------------------------------------ bought

    @Test
    fun aBoughtWishIsOneWriteAndOneUndo() {
        documents.bytes[meUri] = file(BookTable(myBooks.map { it.copy(extra = listOf("Türkçe")) }, listOf("Dil")).toSheetSpec("Benim"), wishSheet(snow, sea))
        val store = store()
        store.start()
        val wish = store.state(Owner.ME).wishes!!.books.first()
        val book = Wishes.toLibraryBook(wish, store.state(Owner.ME).table)
        store.submitAll(listOf(Change.Add(Owner.ME, book), remove(wish)), "Alındı")
        assertEquals(1, documents.writes)
        assertEquals(listOf("Sessiz Harita", "Kar Tanesi"), books().map { it.title })
        assertEquals(snow.copy(extra = listOf("")), books()[1])
        assertEquals(listOf(sea), wishes().books)
        assertEquals(2, store.state(Owner.ME).bookCount)
        assertEquals(listOf("Deniz Feneri"), store.wishTitles())
        assertEquals(1, store.index.value!!.search("kar tanesi").size)
        assertEquals("Alındı", store.lastStep.value!!.label)

        assertTrue(store.undo())
        assertEquals(2, documents.writes)
        assertEquals(listOf("Sessiz Harita"), books().map { it.title })
        assertEquals(listOf(sea, snow), wishes().books)
        assertFalse(store.canUndo)
        assertTrue(store.notices.value.none { it is StoreNotice.ChangesLanded })
        assertEquals(0, store.pendingChanges(Owner.ME).size)
    }

    @Test
    fun buyingFromBothListsAtOnceWaitsForNothing() {
        documents.bytes[dadUri] = file(library(dadBooks, "Babam"), wishSheet(sea))
        documents.bytes[meUri] = file(library(), wishSheet(snow))
        links().clear(Owner.DAD) // even when one of the two files cannot be written at all
        val store = store()
        store.start()
        store.submitAll(listOf(Change.Add(Owner.DAD, sea), remove(sea, Owner.DAD), Change.Add(Owner.ME, snow), remove(snow)), "Alındı")
        assertEquals(1, documents.writes)
        assertEquals(myBooks + snow, books())
        assertEquals(listOf("Benim"), sheetNames())
        assertTrue(store.pendingChanges(Owner.DAD).all { it.waitFor == null })
        store.undo()
        assertEquals(myBooks, books())
        assertEquals(listOf(snow), wishes().books)
    }

    @Test
    fun aWishBoughtForTheOtherLibraryLeavesOnlyOnceTheBookIsThere() {
        documents.bytes[meUri] = file(library(), wishSheet(snow))
        val store = store()
        store.start()
        documents.failures[dadUri] = DocumentFailure.IO
        store.submitAll(listOf(Change.Add(Owner.DAD, snow), remove(snow)), "Alındı")
        assertEquals(listOf(snow), wishes().books)
        documents.failures.remove(dadUri)
        store.refresh()
        assertEquals(dadBooks + snow, books(dadUri))
        assertEquals(listOf("Benim"), sheetNames())
        store.undo()
        assertEquals(dadBooks, books(dadUri))
        assertEquals(listOf(snow), wishes().books)
    }

    // ------------------------------------------------------------------ the sheet in the workbook

    @Test
    fun aChangeMadeInExcelIsPickedUp() {
        documents.bytes[meUri] = file(library(), wishSheet(snow))
        val store = store()
        store.start()
        val library = store.state(Owner.ME).table
        val index = store.index.value
        now += 60_000
        documents.bytes[meUri] = file(library(), wishSheet(snow, sea))
        store.refresh()
        assertEquals(listOf("Kar Tanesi", "Deniz Feneri"), store.wishTitles())
        assertEquals(setOf(Owner.ME), store.updated.value!!.owners)
        assertSame(library, store.state(Owner.ME).table)
        assertSame(index, store.index.value)

        // what was typed in Excel right before the app writes stays too
        documents.bytes[meUri] = file(library(), wishSheet(snow, sea, Book("Excel'de Yazılan")))
        store.submit(add(Book("Uygulamada Yazılan")))
        assertEquals(listOf("Kar Tanesi", "Deniz Feneri", "Excel'de Yazılan", "Uygulamada Yazılan"), wishes().books.map { it.title })
    }

    @Test
    fun aSheetAnOlderVersionCarriedAsPlainTextIsStillTheList() {
        val rows = listOf(listOf("Kitap Adı", "Yazar", "Yayınevi", "Not"), listOf("Kar Tanesi", "Orhan Pamir", "Pusula", "Ali önerdi"))
        documents.bytes[meUri] = file(library(), SheetSpec.plain("Alınacaklar", rows))
        val store = store()
        store.start()
        assertEquals(listOf(snow), store.state(Owner.ME).wishes!!.books)
        assertNull(store.state(Owner.ME).wishesBlocked)
        store.submit(Change.Add(Owner.ME, sea)) // any write makes it a proper sheet again
        assertEquals(listOf(snow), wishes().books)
        assertEquals(rows, sheets()[1].rows)
    }

    @Test
    fun theListIsNeverTakenForTheLibrary() {
        // first in the workbook, typed in capitals, and even chosen as the library's sheet once
        documents.bytes[meUri] = file(wishSheet(snow, name = "ALINACAKLAR"), library())
        links().setSheetName(Owner.ME, "ALINACAKLAR")
        val store = store()
        store.start()
        assertEquals(myBooks, store.state(Owner.ME).table!!.books)
        assertEquals(emptyList<String>(), store.state(Owner.ME).sheetNames) // nothing to choose from
        assertEquals(listOf("Benim"), store.previews.value.getValue(Owner.ME).sheets.map { it.name })
        store.submit(add(sea))
        assertEquals(listOf("ALINACAKLAR", "Benim"), sheetNames()) // its place and its name stay
        assertEquals(listOf(snow, sea), wishes().books)
        assertEquals(myBooks, books())
        assertTrue(store.notices.value.none { it is StoreNotice.OtherSheetsKept })
    }

    @Test
    fun aForeignSheetIsStillCarriedAndReported() {
        val foreign = listOf(listOf("Ödünç", "Kime"), listOf("Kar Tanesi", "Ayşe"))
        documents.bytes[meUri] = file(library(), wishSheet(snow), SheetSpec.plain("Ödünç", foreign))
        val store = store()
        store.start()
        assertEquals(listOf("Benim", "Ödünç"), store.state(Owner.ME).sheetNames)
        store.submit(add(sea))
        assertEquals(listOf("Benim", "Alınacaklar", "Ödünç"), sheetNames())
        assertEquals(foreign, sheets()[2].rows)
        assertEquals(listOf("Ödünç"), store.notices.value.filterIsInstance<StoreNotice.OtherSheetsKept>().single().names)
    }

    @Test
    fun aWorkbookWithNothingButTheListIsNotAnEmptyLibrary() {
        val bytes = file(wishSheet(snow))
        val store = store()
        store.start()
        documents.bytes[meUri] = bytes // the library sheet was deleted in Excel
        store.submit(Change.Add(Owner.ME, sea))
        assertEquals(LoadStatus.FAILED, store.state(Owner.ME).status)
        assertEquals(LoadFailure.NO_HEADER, store.state(Owner.ME).failure)
        assertEquals(myBooks + sea, store.state(Owner.ME).table!!.books) // the last good list stays on screen
        assertSame(bytes, documents.bytes[meUri])
    }

    @Test
    fun columnsAndCellsTypedInExcelSurviveAWrite() {
        documents.bytes[meUri] = file(
            library(),
            plain(
                listOf("Kitap Adı", "Adet", "Yazar", "Fiyat", "Raf", "ISBN"),
                listOf("Kar Tanesi", "2 tane", "Orhan Pamir", "120", "", "007"),
                listOf("Deniz Feneri", "", "Ferit Ağaoğlu", "", "", "", "satır\nsonu"),
            ),
        )
        val store = store()
        store.start()
        store.submit(add(Book("Yeni Kitap", "Can Er")), "Eklendi")
        val expected = listOf(
            listOf("Kitap Adı", "Yazar", "Yayınevi", "Not", "Adet", "Fiyat", "ISBN"), // Raf held nothing
            listOf("Kar Tanesi", "Orhan Pamir", "", "", "2 tane", "120", "007"),
            listOf("Deniz Feneri", "Ferit Ağaoğlu", "", "", "", "", "", "satır\nsonu"),
            listOf("Yeni Kitap", "Can Er"),
        )
        assertEquals(expected, sheets()[1].rows)
        // and through an edit and the removal of the new one, both matched exactly
        val wish = store.state(Owner.ME).wishes!!.books[0]
        store.submit(Change.Edit(Owner.ME, wish, wish.copy(note = "acil"), list = BookList.WISHES))
        store.submit(remove(store.state(Owner.ME).wishes!!.books[2]))
        assertEquals(listOf(expected[0], expected[1].toMutableList().also { it[3] = "acil" }, expected[2]), sheets()[1].rows)
        assertTrue(store.notices.value.none { it is StoreNotice.ChangesLanded })
    }

    @Test
    fun undoPutsBackEverythingARemovedRowHeld() {
        // the column leaves the sheet with the only row that fills it, and comes back with it
        documents.bytes[meUri] = file(library(), plain(listOf("Kitap Adı", "Yazar", "Adet", "Fiyat"), listOf("Kar Tanesi", "Orhan Pamir", "2 tane", "120"), listOf("Deniz Feneri", "Ferit Ağaoğlu", "", "90")))
        val store = store()
        store.start()
        val wish = store.state(Owner.ME).wishes!!.books[0]
        store.submitAll(listOf(Change.Add(Owner.ME, Wishes.toLibraryBook(wish, store.state(Owner.ME).table)), remove(wish)), "Alındı")
        assertEquals(listOf("Fiyat"), wishes().extraHeaders)
        store.undo()
        assertEquals(listOf("Fiyat", "Adet"), wishes().extraHeaders)
        assertEquals(listOf("Deniz Feneri" to listOf("90", ""), "Kar Tanesi" to listOf("120", "2 tane")), wishes().books.map { it.title to it.extra })
        assertEquals(myBooks, books())
    }

    @Test
    fun undoPutsBackOneOfTwoRowsOfTheSameBook() {
        val other = snow.copy(note = "ciltlisi")
        documents.bytes[meUri] = file(library(), wishSheet(snow, other))
        val store = store()
        store.start()
        store.submit(remove(other), "Silindi")
        assertEquals(listOf(snow), wishes().books)
        store.undo()
        assertEquals(listOf(snow, other), wishes().books)
        store.submitAll(listOf(remove(snow), remove(other)), "Silindi")
        assertEquals(listOf("Benim"), sheetNames())
        store.undo()
        assertEquals(setOf(snow, other), wishes().books.toSet())
    }

    @Test
    fun aWishThatLooksLikeTheHeaderRowDoesNotStopTheWrites() {
        val store = store()
        store.start()
        store.submit(add(Book("Kitap", "Yazar")))
        assertNull(store.state(Owner.ME).writeFailure)
        assertEquals(listOf(Book("Kitap", "Yazar")), wishes().books)
    }

    // ------------------------------------------------------------------ a sheet that cannot be changed

    @Test
    fun anUnreadableSheetIsCarriedUnchangedAndTakesNoWishes() {
        val rows = listOf(listOf("Kar Tanesi", "Orhan Pamir"), emptyList(), listOf("", "kitapçıya sor"))
        documents.bytes[meUri] = file(library(), SheetSpec.plain("Alınacaklar", rows))
        val store = store()
        store.start()
        val state = store.state(Owner.ME)
        assertEquals(LoadStatus.READY, state.status)
        assertEquals(WishesBlocked.UNREADABLE_SHEET, state.wishesBlocked)
        assertEquals(emptyList<Book>(), state.wishes!!.books)
        assertNull(store.state(Owner.DAD).wishesBlocked)

        assertFalse(store.submit(add(snow), "Eklendi"))
        // the whole step is refused, the library half too
        assertFalse(store.submitAll(listOf(Change.Add(Owner.ME, snow), remove(snow)), "Alındı"))
        assertEquals(0, documents.writes)
        assertEquals(0, store.pendingChanges(Owner.ME).size)
        assertFalse(store.canUndo)
        assertNull(store.lastStep.value)

        assertTrue(store.submit(Change.Add(Owner.ME, sea))) // the library goes on as before
        assertEquals(myBooks + sea, books())
        assertEquals(listOf("Benim", "Alınacaklar"), sheetNames())
        assertEquals(rows, sheets()[1].rows)
        assertEquals(WishesBlocked.UNREADABLE_SHEET, store.state(Owner.ME).wishesBlocked)
        assertTrue(store.notices.value.none { it is StoreNotice.OtherSheetsKept })

        // a header row typed in Excel is all it takes
        documents.bytes[meUri] = file(library(), plain(listOf("Kitap Adı", "Yazar"), *rows.toTypedArray()))
        store.refresh()
        assertNull(store.state(Owner.ME).wishesBlocked)
        assertEquals(2, store.state(Owner.ME).wishes!!.books.size)
        assertTrue(store.submit(add(sea)))
        assertEquals(3, wishes().books.size)
    }

    @Test
    fun aLineAboveTheHeaderIsNotLost() {
        val rows = listOf(listOf("Fuarda bakılacaklar"), listOf("Kitap Adı", "Yazar"), listOf("Kar Tanesi", "Orhan Pamir"))
        documents.bytes[meUri] = file(library(), SheetSpec.plain("Alınacaklar", rows))
        val store = store()
        store.start()
        assertEquals(WishesBlocked.UNREADABLE_SHEET, store.state(Owner.ME).wishesBlocked)
        assertEquals(listOf("Kar Tanesi"), store.wishTitles()) // shown, but not changed
        assertFalse(store.submit(add(sea)))
        store.submit(Change.Add(Owner.ME, sea))
        assertEquals(rows, sheets()[1].rows)
        assertEquals(listOf("Kar Tanesi"), store.wishTitles())
    }

    @Test
    fun twoSheetsOfTheSameNameAreBothLeftAlone() {
        documents.bytes[meUri] = file(library(), wishSheet(snow), wishSheet(sea, name = "Alinacaklar"))
        val store = store()
        store.start()
        assertEquals(WishesBlocked.UNREADABLE_SHEET, store.state(Owner.ME).wishesBlocked)
        store.submit(Change.Add(Owner.ME, Book("Yeni Kitap")))
        assertEquals(listOf("Benim", "Alınacaklar", "Alinacaklar"), sheetNames())
        assertEquals(listOf("Kar Tanesi", "Deniz Feneri"), sheets().drop(1).map { it.rows[1][0] })
    }

    @Test
    fun wishesWaitWhileTheSheetIsUnreadableAndTheLibraryDoesNot() {
        documents.bytes[meUri] = file(library(), wishSheet(snow))
        val store = store()
        store.start()
        val broken = listOf(listOf("başlık silindi"), listOf("Kar Tanesi", "Orhan Pamir"))
        documents.bytes[meUri] = file(library(), SheetSpec.plain("Alınacaklar", broken)) // changed in Excel a moment ago
        store.submitAll(listOf(Change.Add(Owner.ME, snow), remove(snow)), "Alındı")
        assertEquals(myBooks + snow, books())
        assertEquals(broken, sheets()[1].rows)
        var state = store.state(Owner.ME)
        assertEquals(WishesBlocked.UNREADABLE_SHEET, state.wishesBlocked)
        assertEquals(1, state.pendingChanges)
        assertNull(state.writeFailure)
        assertTrue(store.canUndo)
        assertFalse(store.undo()) // cannot put the wish back now; the step is kept

        // held back, it neither writes the file again nor stops it from being read
        val writes = documents.writes
        now += 60_000
        documents.bytes[meUri] = file(library(myBooks + snow + sea), SheetSpec.plain("Alınacaklar", broken))
        store.refresh()
        assertEquals(writes, documents.writes)
        assertEquals(3, store.state(Owner.ME).bookCount)

        documents.bytes[meUri] = file(library(myBooks + snow), wishSheet(snow, sea))
        store.refresh()
        state = store.state(Owner.ME)
        assertNull(state.wishesBlocked)
        assertEquals(0, state.pendingChanges)
        assertEquals(listOf(sea), wishes().books)
        assertTrue(store.undo())
        assertEquals(myBooks, books())
        assertEquals(listOf(sea, snow), wishes().books)
    }

    @Test
    fun onlyWishesWaitingForAnUnreadableSheetLeaveTheFileAlone() {
        val store = store()
        store.start()
        val broken = file(library(myBooks + sea), plain(listOf("Kar Tanesi")))
        documents.bytes[meUri] = broken
        store.submit(add(snow))
        assertSame(broken, documents.bytes[meUri])
        val state = store.state(Owner.ME)
        assertEquals(WishesBlocked.UNREADABLE_SHEET, state.wishesBlocked)
        assertEquals(LoadStatus.READY, state.status)
        assertEquals(1, state.pendingChanges)
        assertEquals(2, state.bookCount) // the file was still read
        assertEquals(listOf("Kar Tanesi"), store.wishTitles()) // the waiting wish is not forgotten
        assertEquals(emptyList<Backups.Backup>(), store.backups(Owner.ME))
    }

    @Test
    fun aTextFileHoldsNoSecondList() {
        val csv = "Kitap Adı;Yazar\nSessiz Harita;Leyla Umut\n".toByteArray()
        documents.bytes[meUri] = csv
        documents.infos[meUri] = DocumentInfo("Alınacaklar.csv", null, null) // whatever its name
        val store = store()
        store.start()
        val state = store.state(Owner.ME)
        assertEquals(listOf("Sessiz Harita"), state.table!!.books.map { it.title })
        assertEquals(WishesBlocked.NOT_XLSX, state.wishesBlocked)
        assertEquals(emptyList<Book>(), state.wishes!!.books)
        assertFalse(store.submit(add(snow)))
        assertEquals(0, store.pendingChanges(Owner.ME).size)
        assertSame(csv, documents.bytes[meUri])
        // relinked to a workbook, the list is open again
        documents.infos.clear()
        val fresh = Uri.parse("content://test/Benim2.xlsx")
        documents.bytes[fresh] = file(library())
        store.relink(Owner.ME, fresh, "Benim2.xlsx")
        assertNull(store.state(Owner.ME).wishesBlocked)
        assertTrue(store.submit(add(snow)))
        assertEquals(listOf(snow), wishes(fresh).books)
    }

    @Test
    fun wishesFromBeforeATextFileWasLinkedWaitForAWorkbook() {
        links().clear(Owner.ME)
        val store = store()
        store.start()
        store.submit(add(snow)) // no file yet: it waits, as a book would
        val csv = Uri.parse("content://test/Benim.csv")
        documents.bytes[csv] = "Kitap Adı;Yazar\nSessiz Harita;Leyla Umut\n".toByteArray()
        store.relink(Owner.ME, csv, "Benim.csv")
        assertEquals(WishesBlocked.NOT_XLSX, store.state(Owner.ME).wishesBlocked)
        assertEquals(1, store.state(Owner.ME).bookCount) // the list is read all the same
        store.submit(Change.Add(Owner.ME, sea))
        assertEquals(WriteFailure.NOT_XLSX, store.state(Owner.ME).writeFailure)
        assertFalse(store.submit(add(sea)))
        store.relink(Owner.ME, meUri, "Benim.xlsx")
        assertEquals(myBooks + sea, books())
        assertEquals(listOf(snow), wishes().books)
        assertEquals(0, store.pendingChanges(Owner.ME).size)
    }

    // ------------------------------------------------------------------ failures, restarts, backups

    @Test
    fun aFailedWriteKeepsBothListsPendingAcrossARestart() {
        documents.bytes[meUri] = file(library(), wishSheet(sea))
        store().start()
        documents.writeFailure = DocumentFailure.IO
        val first = store()
        first.start()
        first.submitAll(listOf(Change.Add(Owner.ME, sea), remove(sea)), "Alındı")
        first.submit(add(snow))
        assertEquals(WriteFailure.CANNOT_WRITE, first.state(Owner.ME).writeFailure)
        assertEquals(3, first.pendingChanges(Owner.ME).size)
        assertEquals(listOf("Kar Tanesi"), first.wishTitles())

        documents.failures[meUri] = DocumentFailure.NO_PERMISSION
        val second = store()
        second.start() // the cached copy brings both lists, the waiting changes on top
        assertEquals(listOf("Sessiz Harita", "Deniz Feneri"), second.state(Owner.ME).table!!.books.map { it.title })
        assertEquals(listOf("Kar Tanesi"), second.wishTitles())
        assertEquals(listOf(BookList.LIBRARY, BookList.WISHES, BookList.WISHES), second.pendingChanges(Owner.ME).map { it.list })

        documents.failures.clear()
        documents.writeFailure = null
        second.refresh()
        assertEquals(myBooks + sea, books())
        assertEquals(listOf(snow), wishes().books)
        assertEquals(0, second.state(Owner.ME).pendingChanges)
    }

    @Test
    fun aWishSheetThatReadsBackWrongIsReported() {
        val store = store()
        store.start()
        documents.corruptWrites = true
        store.submit(add(snow))
        assertEquals(WriteFailure.READ_BACK, store.state(Owner.ME).writeFailure)
        assertEquals(1, store.pendingChanges(Owner.ME).size)
        assertNotNull(store.backups(Owner.ME).firstOrNull())
    }

    @Test
    fun aRestoredBackupBringsItsOwnWishes() {
        documents.bytes[meUri] = file(library(), wishSheet(sea))
        val store = store()
        store.start()
        store.submit(remove(sea))
        assertEquals(listOf("Benim"), sheetNames())
        documents.writeFailure = DocumentFailure.IO
        now += 60_000 // so that the first backup is the oldest by name
        store.submit(add(snow))
        documents.writeFailure = null
        store.restore(Owner.ME, store.backups(Owner.ME).last().file)
        assertEquals(listOf(sea), wishes().books)
        assertEquals(listOf("Deniz Feneri"), store.wishTitles())
        assertEquals(0, store.pendingChanges(Owner.ME).size)
    }

    @Test
    fun theFirstWishFitsAnEmptyDocumentToo() {
        documents.bytes[meUri] = ByteArray(0)
        val store = store()
        store.start()
        store.submit(add(snow))
        assertEquals(listOf("Benim", "Alınacaklar"), sheetNames())
        assertEquals(BookTable.HEADERS, sheets()[0].rows.single())
        assertEquals(listOf(snow), wishes().books)
    }
}
