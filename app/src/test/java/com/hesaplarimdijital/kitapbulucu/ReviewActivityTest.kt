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
import org.junit.Ignore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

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

    /**
     * Search, move one copy of the 3, then Ctrl+Z as the toast says. In 1.5.0 the first press empties
     * the search box and only the second takes the move back.
     */
    @Ignore("R-U2: the first Ctrl+Z takes back the search text, not the change the toast names")
    @Test
    fun moveOneFromSearchThenCtrlZ() {
        launch()
        field().performTextInput("zeytin")
        settle()
        found()
        click("Zeytin")
        click("Öteki listeye taşı")
        click("Birini taşı (2 kalır)")
        assertEquals(listOf("Mavi Defter×1", "Zeytin×1"), dads())
        undoKey()
        assertEquals(listOf("Kar Tanesi×1", "Zeytin×3", "Elma×1"), mine())
    }

    /** What 1.5.0 does today: two presses bring the copy back. */
    @Test
    fun moveOneFromSearchThenCtrlZTwice() {
        launch()
        field().performTextInput("zeytin")
        settle()
        found()
        click("Zeytin")
        click("Öteki listeye taşı")
        click("Birini taşı (2 kalır)")
        undoKey()
        assertEquals("", typed())
        undoKey()
        assertEquals(listOf("Kar Tanesi×1", "Zeytin×3", "Elma×1"), mine())
        assertEquals(listOf("Mavi Defter×1"), dads())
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
