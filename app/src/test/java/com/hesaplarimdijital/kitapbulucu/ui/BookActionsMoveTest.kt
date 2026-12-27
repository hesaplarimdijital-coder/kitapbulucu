package com.hesaplarimdijital.kitapbulucu.ui

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.WindowWidth
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.AppSettings
import com.hesaplarimdijital.kitapbulucu.store.FakeDocuments
import com.hesaplarimdijital.kitapbulucu.store.FileLinks
import com.hesaplarimdijital.kitapbulucu.store.LibraryCache
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import desktopkit.theme.DesktopKitTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The move question and the edit form's change of list: what is asked, and what each answer does. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "tr-w411dp-h891dp-hdpi")
class BookActionsMoveTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private val sefil = Book("Sefil Fenerciler", "Halit Oruç", "A1", 3, note = "Eski baskı")
    private val single = Book("Çatıdaki Rasathane", "Ayşe İnce", "C2")

    private lateinit var store: LibraryStore
    private lateinit var actions: BookActions
    private var saved = false

    private fun open(dad: BookTable = BookTable(listOf(sefil, single)), mine: BookTable = BookTable(emptyList()), me: Owner? = Owner.ME, mineLinked: Boolean = true) {
        val context: Context = ApplicationProvider.getApplicationContext()
        val documents = FakeDocuments()
        val dadUri = Uri.parse("content://test/Babam.xlsx")
        val meUri = Uri.parse("content://test/Benim.xlsx")
        documents.bytes[dadUri] = XlsxWriter.write(listOf(dad.toSheetSpec("Babam")))
        documents.bytes[meUri] = XlsxWriter.write(listOf(mine.toSheetSpec("Benim")))
        val links = FileLinks(context.getSharedPreferences("move-links", Context.MODE_PRIVATE))
        links.set(Owner.DAD, dadUri, "Babam.xlsx")
        if (mineLinked) links.set(Owner.ME, meUri, "Benim.xlsx")
        store = LibraryStore(links, documents, LibraryCache(folder.root), CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).also { it.start() }
        val settings = me?.let { owner -> AppSettings(context.getSharedPreferences("move-app", Context.MODE_PRIVATE)).also { it.updateMe(owner) } }
        actions = BookActions(store, settings, context.resources) { _, _ -> }
        compose.setContent { DesktopKitTheme { WindowWidth { actions.Dialogs() } } }
    }

    private fun books(owner: Owner) = store.state(owner).table!!.books

    /** The form of [before], saved with [after] for my list. */
    private fun save(before: Book, after: Book) = compose.runOnUiThread { actions.saveEdit(Owner.DAD, before, Owner.ME, after) { saved = true } }

    private fun move(book: Book) = compose.runOnUiThread { actions.move(Owner.DAD, book) }
    private fun click(label: String) {
        compose.onNodeWithText(label).performClick()
        compose.waitForIdle()
    }

    private fun says(part: String) = compose.onNodeWithText(part, substring = true).assertIsDisplayed()
    private fun silentAbout(part: String) = assertTrue(compose.onAllNodesWithText(part, substring = true).fetchSemanticsNodes().isEmpty())

    @Test
    fun oneOfSeveralCopiesMoves() {
        open()
        move(sefil)
        says("“Sefil Fenerciler” taşınsın mı?")
        says("MKE'nin listesinde bu kitaptan 3 adet var.")
        says("Yeni listede rafı boş gelir")
        says("Bu MKE'nin listesi, yine de değiştirilsin mi?")
        click("Birini taşı (2 kalır)")
        assertEquals(listOf(sefil.copy(copies = 1, shelf = "")), books(Owner.ME))
        assertEquals(listOf(sefil.copy(copies = 2), single), books(Owner.DAD))
        assertEquals("“Sefil Fenerciler” kitabından 1 adet taşındı", store.lastStep.value!!.label)
        compose.runOnUiThread { store.undo() }
        assertEquals(emptyList<Book>(), books(Owner.ME))
        assertEquals(listOf(sefil, single), books(Owner.DAD))
    }

    @Test
    fun allCopiesMove() {
        open()
        move(sefil)
        click("Hepsini taşı (3)")
        assertEquals(listOf(sefil.copy(shelf = "")), books(Owner.ME))
        assertEquals(listOf(single), books(Owner.DAD))
        assertEquals("“Sefil Fenerciler” taşındı", store.lastStep.value!!.label)
    }

    @Test
    fun aSingleCopyIsAskedAsBefore() {
        open()
        move(single)
        silentAbout("adet var")
        click("Taşı")
        assertEquals(listOf(single.copy(shelf = "")), books(Owner.ME))
        assertEquals(listOf(sefil), books(Owner.DAD))
    }

    @Test
    fun cancelMovesNothing() {
        open()
        move(sefil)
        click("Vazgeç")
        assertEquals(emptyList<Book>(), books(Owner.ME))
        assertEquals(listOf(sefil, single), books(Owner.DAD))
    }

    @Test
    fun aRowWithoutABookIsNotMovedAway() {
        val divider = Book("", shelf = "B2")
        open(dad = BookTable(listOf(sefil, divider)))
        move(divider)
        says("Bu satır taşınamaz")
        click("Tamam")
        assertEquals(listOf(sefil, divider), books(Owner.DAD))
        assertEquals(emptyList<Book>(), books(Owner.ME))
    }

    @Test
    fun aBookAlreadyThereKeepsItsShelf() {
        val there = sefil.copy(shelf = "1B", copies = 1, note = "")
        open(mine = BookTable(listOf(there)))
        move(sefil)
        says("Bu kitap Barış'ın listesinde zaten var")
        silentAbout("rafı boş gelir")
        click("Birini taşı (2 kalır)")
        assertEquals(listOf(there.copy(copies = 2, note = "Eski baskı")), books(Owner.ME)) // what the row did not say comes along
    }

    @Test
    fun theFormAsksWhenTheCountWasLeftAlone() {
        open()
        val edited = sefil.copy(title = "Sefil Fenerciler 1", shelf = "3C")
        save(sefil, edited)
        assertFalse(saved)
        silentAbout("rafı boş gelir")
        click("Birini taşı (2 kalır)")
        assertTrue(saved)
        assertEquals(listOf(edited.copy(copies = 1)), books(Owner.ME)) // the shelf the form showed
        assertEquals(listOf(sefil.copy(copies = 2), single), books(Owner.DAD)) // the old row, not the edited one
    }

    @Test
    fun theFormMovesAsManyAsWereTyped() {
        open()
        save(sefil, sefil.copy(copies = 2, shelf = "3C"))
        silentAbout("Hepsini taşı")
        click("Taşı")
        assertTrue(saved)
        assertEquals(listOf(sefil.copy(copies = 2, shelf = "3C")), books(Owner.ME))
        assertEquals(listOf(sefil.copy(copies = 1), single), books(Owner.DAD))
        assertEquals("“Sefil Fenerciler” kitabından 2 adet taşındı", store.lastStep.value!!.label)
    }

    @Test
    fun theFormMovesTheWholeRowWhenTheCountWasRaised() {
        open()
        save(sefil, sefil.copy(copies = 4))
        click("Taşı")
        assertEquals(listOf(sefil.copy(copies = 4)), books(Owner.ME))
        assertEquals(listOf(single), books(Owner.DAD))
    }

    @Test
    fun cellsWithoutAColumnInTheNewFileAreNamed() {
        val priced = sefil.copy(extra = listOf("10", "tr"))
        open(dad = BookTable(listOf(priced), listOf("Fiyat", "Dil")), mine = BookTable(listOf(single.copy(extra = listOf("en"))), listOf("Dil")))
        move(priced)
        says("Yeni listede “Fiyat” sütunu yok; hepsini taşırsanız oradaki bilgi taşınmaz.")
        click("Hepsini taşı (3)")
        assertEquals(priced.copy(shelf = "", extra = listOf("tr")), books(Owner.ME)[1])
        assertEquals(0, store.pendingChanges(Owner.ME).size + store.pendingChanges(Owner.DAD).size) // both files were written
        compose.runOnUiThread { store.undo() }
        assertEquals(listOf(priced), books(Owner.DAD))
    }

    @Test
    fun theFormNeverLeavesACellBehindSilently() {
        val priced = single.copy(extra = listOf("10", "7"))
        open(dad = BookTable(listOf(priced), listOf("Fiyat", "Sıra No")), me = null) // nobody chosen: no question about the other's list
        save(priced, priced.copy(shelf = "3C"))
        assertFalse(saved)
        says("Yeni listede “Fiyat”, “Sıra No” sütunları yok; oradaki bilgiler taşınmaz.")
        click("Taşı")
        assertTrue(saved)
        assertEquals(listOf(single.copy(shelf = "3C")), books(Owner.ME))
    }

    @Test
    fun theFormAsksNothingWhenNothingNeedsAsking() {
        open(me = null)
        save(single, single.copy(shelf = "3C"))
        assertTrue(saved)
        assertEquals(listOf(single.copy(shelf = "3C")), books(Owner.ME))
        assertEquals(listOf(sefil), books(Owner.DAD))
    }

    /** S-7: the book would leave its list and be on none. */
    @Test
    fun aListWithoutAFileTakesNoBook() {
        open(mineLinked = false)
        move(single)
        says("Barış'ın listesi için dosya seçilmemiş")
        click("Tamam")
        save(sefil, sefil.copy(copies = 1))
        says("Barış'ın listesi için dosya seçilmemiş")
        click("Tamam")
        assertTrue(!saved)
        assertEquals(listOf(sefil, single), books(Owner.DAD))
        assertEquals(0, store.state(Owner.ME).pendingChanges)
    }

    /** X-1: an edit is saved, not added. */
    @Test
    fun anEditInTheOtherListIsConfirmedAsASave() {
        open()
        compose.runOnUiThread { actions.saveEdit(Owner.DAD, single, Owner.DAD, single.copy(shelf = "C3")) { saved = true } }
        click("Evet, kaydet")
        assertTrue(saved)
        assertEquals("C3", books(Owner.DAD)[1].shelf)
    }
}
