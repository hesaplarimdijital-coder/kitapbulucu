package com.hesaplarimdijital.kitapbulucu

import android.net.Uri
import android.os.SystemClock
import android.view.KeyCharacterMap
import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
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
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import java.io.File

/** Robolectric's keyboard types a letter with Ctrl held too; a real one types nothing then. */
@Implements(KeyCharacterMap::class)
class CtrlTypesNothing {
    companion object {
        @Implementation
        @JvmStatic
        fun load(@Suppress("UNUSED_PARAMETER") device: Int): KeyCharacterMap = Shadow.newInstanceOf(KeyCharacterMap::class.java)

        @Implementation
        @JvmStatic
        fun nativeGetCharacter(@Suppress("UNUSED_PARAMETER") map: Long, keyCode: Int, metaState: Int): Char = when {
            metaState and KeyEvent.META_CTRL_ON != 0 -> 0.toChar()
            keyCode == KeyEvent.KEYCODE_COMMA -> ','
            keyCode == KeyEvent.KEYCODE_SLASH -> '/'
            else -> 0.toChar()
        }
    }
}

/** The keys as the activity gets them: on the setup screens, and Ctrl+Z between a text field and the library. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "tr-w1280dp-h800dp-mdpi", shadows = [CtrlTypesNothing::class])
class MainActivityKeysTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: App get() = ApplicationProvider.getApplicationContext()
    private lateinit var activity: ActivityScenario<MainActivity>
    private val kar = Book("Kar Tanesi", "Orhan Pamir", "B4")

    /** The app with two made-up lists in place of the real files. */
    private fun launch(setupDone: Boolean) {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val documents = FakeDocuments()
        val links = FileLinks(app.getSharedPreferences("keys-links", 0))
        for ((owner, books) in mapOf(Owner.DAD to listOf(Book("Mavi Defter", "Nur Akın")), Owner.ME to listOf(kar, Book("Zeytin", "Leyla Umut")))) {
            val uri = Uri.parse("content://test/${owner.name}.xlsx")
            documents.bytes[uri] = XlsxWriter.write(listOf(BookTable(books).toSheetSpec(owner.label)))
            links.set(owner, uri, "${owner.name}.xlsx")
        }
        val store = LibraryStore(links, documents, LibraryCache(File(app.cacheDir, "keys-library")), CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).also { it.start() }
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

    private fun press(code: Int, meta: Int = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON) {
        activity.onActivity {
            val at = SystemClock.uptimeMillis()
            it.dispatchKeyEvent(KeyEvent(at, at, KeyEvent.ACTION_DOWN, code, 0, meta))
            it.dispatchKeyEvent(KeyEvent(at, at, KeyEvent.ACTION_UP, code, 0, meta))
        }
        settle()
    }

    private fun shows(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    private fun field() = compose.onAllNodes(hasSetTextAction()).onFirst()
    private fun typed() = field().fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
    private fun titles() = app.store.state(Owner.ME).table!!.books.map { it.title }
    private fun delete() {
        activity.onActivity { app.store.submit(Change.Remove(Owner.ME, kar), "“Kar Tanesi” silindi") }
        settle()
        assertEquals(listOf("Zeytin"), titles())
    }

    // --------------------------------------------------------------- setup

    @Test
    fun shortcutsOfTheShellDoNothingOnTheSetupScreen() {
        launch(setupDone = false)
        assertTrue(shows("Kurulum"))
        for (code in listOf(KeyEvent.KEYCODE_K, KeyEvent.KEYCODE_COMMA, KeyEvent.KEYCODE_SLASH, KeyEvent.KEYCODE_N, KeyEvent.KEYCODE_B, KeyEvent.KEYCODE_Z)) press(code)
        press(KeyEvent.KEYCODE_O, KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON)
        press(KeyEvent.KEYCODE_F5, 0)
        assertTrue("still on setup", shows("Kurulum"))
        activity.onActivity { app.settings.updateSetupDone(true) }
        settle()
        assertTrue("on Ara, with no form", shows("Hangi kitabı arıyorsunuz?"))
        press(KeyEvent.KEYCODE_N)
        assertTrue("Ctrl+N works from now on", shows("Diğer bilgiler"))
    }

    // --------------------------------------------------------------- Ctrl+K, Ctrl+,

    @Test
    fun ctrlKLeavesAFormForTheSearch() {
        launch(setupDone = true)
        press(KeyEvent.KEYCODE_N)
        field().performTextInput("Yarım")
        press(KeyEvent.KEYCODE_K)
        assertTrue(shows("Hangi kitabı arıyorsunuz?"))
        field().performTextInput("zeytin")
        assertEquals("zeytin", typed())
        press(KeyEvent.KEYCODE_N)
        assertEquals("what was typed waited", "Yarım", typed())
        press(KeyEvent.KEYCODE_COMMA)
        assertTrue(shows("Bu cihaz kimin?"))
        press(KeyEvent.KEYCODE_SLASH)
        assertTrue(shows("Tabloda"))
    }

    // --------------------------------------------------------------- Ctrl+Z

    @Test
    fun ctrlZInTheSearchTakesBackTheTyping() {
        launch(setupDone = true)
        delete()
        field().performTextInput("zeyti")
        settle()
        press(KeyEvent.KEYCODE_Z)
        assertEquals("the typing goes back", "", typed())
        assertEquals("the deleted book stays deleted", listOf("Zeytin"), titles())
    }

    @Test
    fun ctrlZTakesBackTheChangeItsToastOffers() {
        launch(setupDone = true)
        delete()
        assertTrue(shows("“Kar Tanesi” silindi"))
        press(KeyEvent.KEYCODE_Z)
        assertTrue("Kar Tanesi" in titles())
        assertTrue(shows("Geri alındı: “Kar Tanesi” silindi"))
    }

    @Test
    fun ctrlZInAFieldLeavesTheLibraryAloneOnceTheToastHasGone() {
        launch(setupDone = true)
        delete()
        compose.mainClock.advanceTimeBy(20_000)
        settle()
        assertFalse(shows("“Kar Tanesi” silindi"))
        press(KeyEvent.KEYCODE_Z)
        assertEquals(listOf("Zeytin"), titles())
        // the menu always means the library
        compose.onAllNodes(hasText("Düzen") and hasClickAction()).onFirst().performClick()
        settle()
        compose.onAllNodes(hasText("Geri al") and hasClickAction()).onFirst().performClick()
        settle()
        assertTrue("Kar Tanesi" in titles())
    }

    @Test
    fun ctrlZInAFormTakesBackTheTyping() {
        launch(setupDone = true)
        delete()
        press(KeyEvent.KEYCODE_N)
        field().performTextInput("Yanlış")
        settle()
        press(KeyEvent.KEYCODE_Z)
        assertEquals("", typed())
        assertEquals(listOf("Zeytin"), titles())
    }

    @Test
    fun ctrlZWithoutAFieldTakesBackTheLastChange() {
        launch(setupDone = true)
        delete()
        press(KeyEvent.KEYCODE_COMMA)
        compose.mainClock.advanceTimeBy(20_000)
        settle()
        press(KeyEvent.KEYCODE_Z)
        assertTrue("Kar Tanesi" in titles())
        press(KeyEvent.KEYCODE_Z)
        assertTrue(shows("Geri alınacak bir işlem yok"))
    }
}
