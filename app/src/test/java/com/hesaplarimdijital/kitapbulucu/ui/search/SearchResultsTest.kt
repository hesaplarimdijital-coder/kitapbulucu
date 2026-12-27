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

    // ---- D-7: leaving and coming back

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
