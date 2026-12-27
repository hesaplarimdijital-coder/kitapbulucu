package com.hesaplarimdijital.kitapbulucu.ui.search

import android.content.ClipboardManager
import android.content.Context
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.text.input.ImeAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.Change
import desktopkit.theme.InputMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What can be done with a found book, by keyboard, mouse and finger, and what stays when the screen is left. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "tr-w1280dp-h800dp-mdpi")
class SearchResultsTest {

    /** With a mouse and a keyboard the window is not in touch mode; the kit's buttons take the focus only then. */
    @get:Rule(order = 0)
    val noTouchMode = object : ExternalResource() {
        override fun before() = InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        override fun after() = InstrumentationRegistry.getInstrumentation().resetInTouchMode()
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app by lazy { SearchFixture(compose) }

    private fun mouse(title: String) {
        app.row(title).performMouseInput { click() }
        app.settle()
    }

    private fun button(label: String) = compose.onNode(hasText(label) and hasClickAction())

    private fun clipboard() = (compose.activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.text?.toString()

    // ---- T-6: a long shelf name

    /** Whole, and on two lines at most: broken between words only. */
    private fun assertTitleReadable() {
        val title = app.drawn("Uzun Raflı Roman")
        assertTrue("$title", title.size <= 2 && title.joinToString(" ") { it.trim() } == "Uzun Raflı Roman")
        assertEquals(listOf("DENİZ YALIN"), app.drawn("DENİZ YALIN"))
    }

    @Test
    @Config(qualifiers = "tr-w411dp-h891dp-mdpi")
    fun aLongShelfNameLeavesTheTitleItsRoomOnThePhone() {
        app.open("uzun raflı", InputMode.Touch)
        assertTitleReadable()
        app.row("Uzun Raflı Roman").performClick()
        app.settle()
        assertTitleReadable()
        // the details say the whole name
        assertEquals(SearchFixture.LONG_SHELF, app.drawn(SearchFixture.LONG_SHELF).joinToString(" ") { it.trim() })
    }

    @Test
    @Config(qualifiers = "tr-w620dp-h800dp-mdpi")
    fun aLongShelfNameLeavesTheTitleItsRoomInANarrowWindow() {
        app.open("uzun raflı", InputMode.Pointer)
        assertTitleReadable()
        assertEquals("the shelf wraps", 2, app.drawn("Raf " + SearchFixture.LONG_SHELF).size)
    }

    // ---- D-16: the found book by keyboard

    @Test
    fun arrowsAndEscOnAButtonAreTheSearchKeys() {
        app.open("defter", InputMode.Pointer)
        app.press(KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_TAB)
        assertEquals("Düzenle", app.focus())
        // the first Esc closes the details and gives the cursor back; the search stays
        app.press(KeyEvent.KEYCODE_ESCAPE)
        assertFalse(app.isOpen())
        assertEquals("field", app.focus())
        assertEquals("defter", app.query())
        app.press(KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals("field", app.focus())
        app.press(KeyEvent.KEYCODE_F2)
        assertEquals(listOf("ME Defter 02"), app.edited)
    }

    @Test
    fun f2EditsTheHighlightedBookOnlyWhenItIsInOnePlace() {
        app.open("defter", InputMode.Pointer)
        app.press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_F2)
        assertEquals(listOf("ME Defter 03"), app.edited)
        compose.onNode(hasSetTextAction()).performTextInput("x")
        repeat(8) { app.press(KeyEvent.KEYCODE_DEL) }
        "ortak".forEach { app.press(KeyEvent.keyCodeFromString("KEYCODE_" + it.uppercase(java.util.Locale.ROOT))) }
        assertTrue(app.says("Ortak Kitap"))
        app.press(KeyEvent.KEYCODE_F2)
        assertEquals("two rows hold it: which one to edit is not for the key to choose", 1, app.edited.size)
    }

    /** Down and F2 before the next frame: the book is the one the arrow went to. */
    @Test
    fun quickKeysActOnTheRowHighlightedLast() {
        app.open("defter", InputMode.Pointer)
        compose.runOnUiThread {
            for (code in listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_F2)) {
                compose.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
                compose.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
            }
        }
        app.settle()
        assertEquals(listOf("ME Defter 03"), app.edited)
    }

    @Test
    fun delStaysTheFieldsOwnKey() {
        app.open("defter", InputMode.Pointer)
        app.press(KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_FORWARD_DEL)
        assertFalse(app.says("silinsin mi"))
        app.press(KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_FORWARD_DEL)
        assertFalse(app.says("silinsin mi"))
    }

    @Test
    fun typingWorksAfterAQuestionWasClosed() {
        app.open("defter 03", InputMode.Pointer)
        mouse("Defter 03")
        button("Sil").performMouseInput { click() }
        app.settle()
        compose.onNodeWithText("Vazgeç").performClick()
        app.settle()
        assertEquals("field", app.focus())
        app.press(KeyEvent.KEYCODE_X)
        assertEquals("defter 03x", app.query())
    }

    // ---- D-7: leaving and coming back

    @Test
    fun theOpenedResultIsStillOpenOnReturn() {
        app.open("defter", InputMode.Pointer)
        mouse("Defter 05")
        app.leaveAndReturn()
        assertEquals("defter", app.query())
        assertTrue(app.isOpen())
        assertTrue("the same book", app.says("2015"))
        // the keys go on from it, and typing goes on at the end of the search
        assertEquals("field", app.focus())
        app.press(KeyEvent.KEYCODE_F2)
        assertEquals(listOf("ME Defter 05"), app.edited)
        app.press(KeyEvent.KEYCODE_0)
        assertEquals("defter0", app.query())
        assertFalse("another search starts closed", app.isOpen())
    }

    /** By the book, not by its place: the rows above it can change while the form is open. */
    @Test
    fun theOpenedResultIsFoundAgainAtItsNewPlace() {
        app.open("defter", InputMode.Pointer)
        mouse("Defter 05")
        app.onScreen = false
        app.settle()
        val first = app.store.state(Owner.ME).table!!.books.single { it.title == "Defter 01" }
        app.store.submit(Change.Remove(Owner.ME, first), "x")
        app.onScreen = true
        app.settle()
        assertTrue(app.isOpen())
        assertTrue("the same book", app.says("2015"))
    }

    @Test
    @Config(qualifiers = "tr-w411dp-h891dp-mdpi")
    fun onReturnThePhoneShowsTheOpenedResultWithoutTheKeyboard() {
        app.open("defter", InputMode.Touch)
        assertEquals("field", app.focus())
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(12)
        app.row("Defter 15").performClick()
        app.settle()
        app.leaveAndReturn()
        assertTrue(app.isOpen())
        app.row("Defter 15").assertIsDisplayed()
        assertEquals(null, app.focus())
    }

    private fun highlighted(title: String): Boolean = app.row(title).fetchSemanticsNode().config[SemanticsProperties.Selected]
}
