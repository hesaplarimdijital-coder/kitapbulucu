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
    fun tabReachesTheActionsOfTheOpenedResult() {
        app.open("defter", InputMode.Pointer)
        app.press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_ENTER)
        assertTrue(app.isOpen())
        assertEquals("field", app.focus())
        val reached = List(5) {
            app.press(KeyEvent.KEYCODE_TAB)
            app.focus()
        }
        assertEquals(listOf("Düzenle", "Rafa koy…", "Öteki listeye taşı", "Kopyala", "Sil"), reached)
        repeat(4) { app.press(KeyEvent.KEYCODE_TAB, meta = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON) }
        assertEquals("Düzenle", app.focus())
        app.press(KeyEvent.KEYCODE_ENTER)
        assertEquals(listOf("ME Defter 02"), app.edited)
        app.press(KeyEvent.KEYCODE_TAB, meta = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON)
        assertEquals("field", app.focus())
    }

    /** A tablet with a keyboard, used by touch until now: the field has its × then. */
    @Test
    fun tabSkipsTheClearButton() {
        app.open("defter", InputMode.Touch)
        app.press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_TAB)
        assertEquals("Düzenle", app.focus())
    }

    @Test
    fun lettersTypedOnAButtonGoToTheSearch() {
        app.open("defter", InputMode.Pointer)
        app.press(KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_TAB)
        assertEquals("Rafa koy…", app.focus())
        app.press(KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_3)
        assertEquals("defter03", app.query())
        assertEquals("field", app.focus())
        app.press(KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_DEL)
        assertEquals("defter", app.query())
    }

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
    fun aClickLeavesTheCursorInTheField() {
        app.open("defter", InputMode.Pointer)
        mouse("Defter 03")
        assertTrue(app.isOpen())
        assertEquals("field", app.focus())
        app.press(KeyEvent.KEYCODE_0)
        assertEquals("defter0", app.query())
        // and so does a click on one of the opened result's buttons
        mouse("Defter 03")
        button("Kopyala").performMouseInput { click() }
        app.settle()
        assertEquals("field", app.focus())
        app.press(KeyEvent.KEYCODE_3)
        assertEquals("defter03", app.query())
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

    @Test
    fun spacePressesTheButtonInsteadOfTyping() {
        app.open("defter 03", InputMode.Pointer)
        app.press(KeyEvent.KEYCODE_ENTER)
        repeat(4) { app.press(KeyEvent.KEYCODE_TAB) }
        app.press(KeyEvent.KEYCODE_SPACE)
        assertEquals("Defter 03 — Deniz Yalın — Barış · Raf A4", clipboard())
        assertEquals("Kopyala", app.focus())
        app.press(KeyEvent.KEYCODE_COMMA)
        assertEquals("defter 03,", app.query())
    }

    /** The button that had the focus goes away with its book: the next letter still reaches the field. */
    @Test
    fun typingWorksAfterTheBookWasDeletedByKeyboard() {
        app.open("uzun raflı", InputMode.Pointer)
        app.press(KeyEvent.KEYCODE_ENTER)
        repeat(5) { app.press(KeyEvent.KEYCODE_TAB) }
        assertEquals("Sil", app.focus())
        app.press(KeyEvent.KEYCODE_ENTER)
        compose.onNodeWithText("2 kopyanın hepsini sil").performClick()
        app.settle()
        assertTrue("deleted", app.store.state(Owner.ME).table!!.books.none { it.title == "Uzun Raflı Roman" })
        assertEquals("field", app.focus())
        app.press(KeyEvent.KEYCODE_X)
        assertEquals("uzun raflıx", app.query())
    }

    // ---- T-12, D-17: the actions of a result

    @Test
    fun theOpenedResultGoesOnAShelfAndStaysOpen() {
        app.open("defter 03", InputMode.Pointer)
        mouse("Defter 03")
        button("Rafa koy…").performClick()
        app.settle()
        compose.onNode(hasText("A2") and hasClickAction()).performClick()
        app.settle()
        assertEquals("A2", app.store.state(Owner.ME).table!!.books.single { it.title == "Defter 03" }.shelf)
        assertTrue("still open, with the new shelf", app.isOpen())
    }

    @Test
    fun copyTakesTheLibrarysLine() {
        app.open("ortak", InputMode.Pointer)
        mouse("Ortak Kitap")
        compose.onAllNodes(hasText("Kopyala") and hasClickAction())[1].performClick()
        assertEquals("Ortak Kitap — Deniz Yalın — Barış · Raf 1B", clipboard())
    }

    @Test
    @Config(qualifiers = "tr-w411dp-h891dp-mdpi")
    fun thePhoneHasTheSameActions() {
        app.open("defter 03", InputMode.Touch)
        app.row("Defter 03").performClick()
        app.settle()
        for (label in listOf("Düzenle", "Rafa koy…", "Taşı", "Kopyala", "Sil")) {
            button(label).assertExists()
            assertEquals(listOf(label), app.drawn(label))
        }
        button("Kopyala").performClick()
        assertEquals("Defter 03 — Deniz Yalın — Barış · Raf A4", clipboard())
        button("Rafa koy…").performClick()
        app.settle()
        assertTrue(app.says("Yeni raf"))
    }

    @Test
    fun aRightClickOpensTheActionsAsAMenu() {
        app.open("defter", InputMode.Pointer)
        app.row("Defter 04").performMouseInput { rightClick() }
        app.settle()
        assertFalse("the row itself stays closed", app.isOpen())
        for (label in listOf("Düzenle", "Sil", "Öteki listeye taşı", "Rafa koy…", "Kopyala")) button(label).assertExists()
        button("Düzenle").performClick()
        app.settle()
        assertEquals(listOf("ME Defter 04"), app.edited)
        // the menu went to the row that is highlighted now, and the cursor is where it was
        assertEquals("field", app.focus())
        app.press(KeyEvent.KEYCODE_F2)
        assertEquals("ME Defter 04", app.edited.last())
        app.press(KeyEvent.KEYCODE_0)
        assertEquals("defter0", app.query())
    }

    @Test
    fun aBookInTwoPlacesHasNoMenu() {
        app.open("ortak", InputMode.Pointer)
        app.row("Ortak Kitap").performMouseInput { rightClick() }
        app.settle()
        assertFalse(app.says("Rafa koy…") && !app.isOpen())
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

    /** The best match is the first row: it is on the screen after every change of the search. */
    @Test
    @Config(qualifiers = "tr-w411dp-h891dp-mdpi")
    fun anotherSearchShowsItsResultsFromTheTop() {
        app.open("defte", InputMode.Touch)
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(20)
        app.settle()
        app.row("Defter 01").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextInput("r")
        app.settle()
        app.row("Defter 01").assertIsDisplayed()
        // the filter too
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(20)
        app.settle()
        compose.onNode(hasText("Barış") and hasClickAction() and !hasText("Defter", substring = true)).performClick()
        app.settle()
        app.row("Defter 01").assertIsDisplayed()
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

    // ---- T-11: closed by touch

    @Test
    @Config(qualifiers = "tr-w411dp-h891dp-mdpi")
    fun aResultClosedByTouchIsNotHighlighted() {
        app.open("defter", InputMode.Touch)
        val before = highlighted("Defter 03")
        app.row("Defter 03").performClick()
        app.settle()
        assertTrue(app.isOpen())
        app.row("Defter 03").performClick()
        app.settle()
        assertFalse(app.isOpen())
        assertEquals("looks as before it was opened", before, highlighted("Defter 03"))
    }

    private fun highlighted(title: String): Boolean = app.row(title).fetchSemanticsNode().config[SemanticsProperties.Selected]

    @Test
    fun aResultClosedByMouseKeepsTheHighlight() {
        app.open("defter", InputMode.Pointer)
        mouse("Defter 03")
        mouse("Defter 03")
        assertFalse(app.isOpen())
        assertTrue(highlighted("Defter 03"))
    }

    // ---- T-10: the keyboard's action key

    /** On a tablet used by touch as well, not only on the phone. */
    @Test
    fun theKeyboardsSearchKeyKeepsTheResults() {
        app.open("defter", InputMode.Touch)
        val field = compose.onNode(hasSetTextAction())
        assertEquals(ImeAction.Search, field.fetchSemanticsNode().config[SemanticsProperties.ImeAction])
        field.performImeAction()
        app.settle()
        assertEquals("the keyboard is put away", 1, app.keyboardHides)
        assertEquals("defter", app.query())
        app.row("Defter 03").assertExists()
    }
}
