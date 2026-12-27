package com.hesaplarimdijital.kitapbulucu

import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.Change
import com.hesaplarimdijital.kitapbulucu.store.FakeDocuments
import com.hesaplarimdijital.kitapbulucu.store.FileLinks
import com.hesaplarimdijital.kitapbulucu.store.LibraryCache
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Title, author, shelf. */
private const val SHELF_FIELD = 2

/** Review of 1.5.0: keys through the real activity (DesktopKitRoot and all). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "tr-w1280dp-h800dp-mdpi", shadows = [CtrlTypesNothing::class])
class ReviewActivityTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: App get() = ApplicationProvider.getApplicationContext()
    private lateinit var activity: ActivityScenario<MainActivity>

    private fun launch(setupDone: Boolean = true) {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val documents = FakeDocuments()
        val links = FileLinks(app.getSharedPreferences("review-links", 0))
        val dad = listOf(Book("Mavi Defter", "Nur Akın", "A1"))
        val mine = listOf(Book("Kar Tanesi", "Orhan Pamir", "B4"), Book("Zeytin", "Leyla Umut", "B1", copies = 3), Book("Elma", "Deniz Yalın"))
        for ((owner, books) in mapOf(Owner.DAD to dad, Owner.ME to mine)) {
            val uri = Uri.parse("content://test/${owner.name}.xlsx")
            documents.bytes[uri] = XlsxWriter.write(listOf(BookTable(books).toSheetSpec(owner.label)))
            links.set(owner, uri, "${owner.name}.xlsx")
        }
        val store = LibraryStore(links, documents, LibraryCache(File(app.cacheDir, "review-library")), CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).also { it.start() }
        App::class.java.getDeclaredField("store").apply { isAccessible = true }.set(app, store)
        app.settings.updateMe(Owner.ME)
        app.settings.updateSetupDone(setupDone)
        activity = ActivityScenario.launch(MainActivity::class.java)
        settle()
    }

    @After
    fun close() {
        activity.close()
        InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
    }

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun press(code: Int, meta: Int = 0) {
        activity.onActivity {
            val at = SystemClock.uptimeMillis()
            it.dispatchKeyEvent(KeyEvent(at, at, KeyEvent.ACTION_DOWN, code, 0, meta))
            it.dispatchKeyEvent(KeyEvent(at, at, KeyEvent.ACTION_UP, code, 0, meta))
        }
        settle()
    }

    private val ctrl = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
    private fun undoKey() = press(KeyEvent.KEYCODE_Z, ctrl)
    private fun shows(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    private fun field() = compose.onAllNodes(hasSetTextAction()).onFirst()
    private fun typed() = field().fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
    private fun mine() = app.store.state(Owner.ME).table!!.books.map { it.title + "×" + it.copies }
    private fun dads() = app.store.state(Owner.DAD).table!!.books.map { it.title + "×" + it.copies }
    private fun click(text: String) {
        compose.onAllNodes(hasText(text) and hasClickAction()).onFirst().performClick()
        settle()
    }
    private fun mouse(text: String) {
        compose.onAllNodes(hasText(text) and hasClickAction()).onFirst().performMouseInput { click() }
        settle()
    }
    private fun focused() = compose.onAllNodes(isFocused()).fetchSemanticsNodes().map { n ->
        (n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } ?: "") + "|" + (n.config.getOrNull(SemanticsProperties.EditableText)?.text ?: "") + "|" + (n.config.getOrNull(SemanticsProperties.ContentDescription) ?: "")
    }

    /** D-1. */
    @Test
    fun setupKeysDoNotCrash() {
        launch(setupDone = false)
        for (code in listOf(KeyEvent.KEYCODE_K, KeyEvent.KEYCODE_COMMA, KeyEvent.KEYCODE_SLASH)) press(code, ctrl)
        assertTrue(shows("Kurulum"))
    }

    private fun found() {
        compose.waitUntil(10_000) { shows("1 kitap bulundu") }
        settle()
    }

    private fun moveOneFromSearch() {
        launch()
        field().performTextInput("zeytin")
        settle()
        found()
        click("Zeytin")
        click("Öteki listeye taşı")
        click("Birini taşı (2 kalır)")
        assertEquals(listOf("Mavi Defter×1", "Zeytin×1"), dads())
    }

    /** Search, move one copy of the 3, then Ctrl+Z as the toast says. */
    @Test
    fun moveOneFromSearchThenCtrlZ() {
        moveOneFromSearch()
        undoKey()
        assertEquals(listOf("Kar Tanesi×1", "Zeytin×3", "Elma×1"), mine())
        assertEquals(listOf("Mavi Defter×1"), dads())
        assertEquals("the search stays", "zeytin", typed())
        assertTrue(shows("Geri alındı: “Zeytin” kitabından 1 adet taşındı"))
    }

    /** The first press takes back the move, the second (no offer any more) the search text, and never a second change. */
    @Test
    fun moveOneFromSearchThenCtrlZTwice() {
        moveOneFromSearch()
        undoKey()
        undoKey()
        assertEquals("", typed())
        assertEquals(listOf("Kar Tanesi×1", "Zeytin×3", "Elma×1"), mine())
        assertEquals(listOf("Mavi Defter×1"), dads())
    }

    /** Typing in the search after the move: the key is the field's again. */
    @Test
    fun moveOneFromSearchTypeThenCtrlZ() {
        moveOneFromSearch()
        field().performTextInput("x")
        settle()
        undoKey()
        assertTrue("typing taken back: ${typed()}", typed() != "zeytinx")
        assertEquals(listOf("Mavi Defter×1", "Zeytin×1"), dads())
    }

    /** The toast has gone: the field has the key, the move stays. */
    @Test
    fun moveOneFromSearchThenCtrlZAfterTheToast() {
        moveOneFromSearch()
        compose.mainClock.advanceTimeBy(20_000)
        settle()
        assertFalse(shows("“Zeytin” kitabından 1 adet taşındı"))
        undoKey()
        assertEquals("", typed())
        assertEquals(listOf("Mavi Defter×1", "Zeytin×1"), dads())
    }

    private fun addABook() {
        launch()
        press(KeyEvent.KEYCODE_N, ctrl)
        field().performTextInput("Yeni Kitap")
        settle()
        click("Kaydet")
        assertTrue("Yeni Kitap×1" in mine())
        assertEquals("the form is empty again", "", typed())
    }

    /** The add form empties its own fields after "Kaydet": that is not typing. */
    @Test
    fun addThenCtrlZAtOnce() {
        addABook()
        undoKey()
        assertFalse("Yeni Kitap×1" in mine())
        assertTrue(shows("Geri alındı: “Yeni Kitap” eklendi"))
        assertEquals("the title does not come back into the form", "", typed())
    }

    /** The next title is being typed: Ctrl+Z is for the typo, the book added a moment ago stays. */
    @Test
    fun addTypeThenCtrlZ() {
        addABook()
        field().performTextInput("Y")
        field().performTextInput("a")
        settle()
        assertTrue("the toast is still up", shows("“Yeni Kitap” eklendi"))
        undoKey()
        assertTrue("typing taken back: ${typed()}", typed() != "Ya")
        assertTrue("Yeni Kitap×1" in mine())
    }

    /** Another shelf for the next book, chosen from the field's own list (↓): the user's edit, as typing is. */
    @Test
    fun addChooseAShelfThenCtrlZ() {
        addABook()
        compose.onAllNodes(hasSetTextAction())[SHELF_FIELD].performClick()
        settle()
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        click("B4")
        assertEquals("B4", shelf())
        assertTrue("the toast is still up", shows("“Yeni Kitap” eklendi"))
        undoKey()
        assertTrue("Yeni Kitap×1" in mine())
    }

    private fun shelf() = compose.onAllNodes(hasSetTextAction())[SHELF_FIELD].fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text

    /** On the phone no toast is up over the add form, so a keyboard's Ctrl+Z does not take back the book. */
    @Test
    @Config(qualifiers = "tr-w411dp-h891dp-hdpi")
    fun addOnThePhoneThenCtrlZ() {
        addABook()
        assertFalse(shows("“Yeni Kitap” eklendi"))
        undoKey()
        assertTrue("Yeni Kitap×1" in mine())
    }

    /** Table: three deleted, Ctrl+Z. */
    @Test
    fun deleteThreeInTableThenCtrlZ() {
        launch()
        click("Kütüphane")
        mouse("Kar Tanesi")
        press(KeyEvent.KEYCODE_A, ctrl)
        press(KeyEvent.KEYCODE_FORWARD_DEL)
        assertTrue(shows("3 kitap silinsin mi?"))
        click("Sil")
        assertTrue(mine().isEmpty())
        undoKey()
        assertEquals(listOf("Kar Tanesi×1", "Zeytin×3", "Elma×1"), mine())
        assertTrue(shows("Geri alındı: 3 kitap silindi"))
    }

    /** D-2: typing in a form with a library change behind. */
    @Test
    fun ctrlZWhileTypingKeepsTheLibrary() {
        launch()
        activity.onActivity { app.store.submit(Change.Remove(Owner.ME, Book("Kar Tanesi", "Orhan Pamir", "B4")), "“Kar Tanesi” silindi") }
        settle()
        press(KeyEvent.KEYCODE_N, ctrl)
        field().performTextInput("Yanlış")
        settle()
        undoKey()
        assertEquals("", typed())
        assertEquals(listOf("Zeytin×3", "Elma×1"), mine())
    }

    /** D-3: restore a backup, then Ctrl+Z. */
    @Test
    fun ctrlZAfterRestoreChangesNothing() {
        launch()
        activity.onActivity { app.store.submit(Change.Remove(Owner.ME, Book("Kar Tanesi", "Orhan Pamir", "B4")), "“Kar Tanesi” silindi") }
        settle()
        val backup = app.store.backups(Owner.ME).first().file
        var ok: Boolean? = null
        activity.onActivity { app.store.restore(Owner.ME, backup) { ok = it } }
        settle()
        val after = mine()
        assertEquals(true, ok)
        press(KeyEvent.KEYCODE_COMMA, ctrl)
        undoKey()
        assertEquals(after, mine())
    }

    /** D-16: keys alone from the search to the buttons, in the real root. */
    @Test
    fun searchByKeys() {
        launch()
        field().performTextInput("zeytin")
        settle()
        found()
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_ENTER)
        press(KeyEvent.KEYCODE_TAB)
        assertEquals(listOf("Düzenle||"), focused())
        press(KeyEvent.KEYCODE_ENTER)
        assertTrue("the edit form", shows("Kitabı düzenle"))
        press(KeyEvent.KEYCODE_ESCAPE)
        press(KeyEvent.KEYCODE_F2)
        assertTrue("F2", shows("Kitabı düzenle"))
        assertEquals("Zeytin", typed())
    }

    /** T-8: Back leaves setup opened again from Settings, not the app. */
    @Test
    fun backFromReopenedSetup() {
        launch()
        press(KeyEvent.KEYCODE_COMMA, ctrl)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Kurulumu yeniden aç"))
        click("Kurulumu yeniden aç")
        assertTrue(shows("Kurulum"))
        activity.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settle()
        assertTrue(shows("Listeler"))
    }
}
