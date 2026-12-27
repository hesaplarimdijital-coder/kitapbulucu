package com.hesaplarimdijital.kitapbulucu.ui

import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** The app's questions and dialogs with a keyboard: where the focus is when they open, and what Enter, Esc and a held key do. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "tr-w1280dp-h800dp-mdpi")
class DialogKeysTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val app by lazy { ShellFixture(compose) }

    @Before
    fun openWithAKeyboard() {
        app.keyboard(true)
        app.open()
    }

    @After
    fun backToTouchMode() = app.keyboard(false)

    /** To the window in front: the dialog's when one is open. */
    private fun send(action: Int, code: Int, repeat: Int = 0) {
        compose.runOnUiThread {
            val at = SystemClock.uptimeMillis()
            val event = KeyEvent(at, at, action, code, repeat)
            val dialog = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }
            if (dialog != null) dialog.window!!.decorView.dispatchKeyEvent(event) else compose.activity.dispatchKeyEvent(event)
        }
        app.settle()
    }

    @Test
    fun delAsksAndEnterConfirms() {
        app.mouse("Kalem 003")
        send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_FORWARD_DEL)
        // the key is held, then let go: the question is still open and nothing is deleted
        repeat(3) { send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_FORWARD_DEL, repeat = it + 1) }
        send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_FORWARD_DEL)
        assertTrue(app.shows("“Kalem 003” silinsin mi?"))
        assertEquals(60, app.books().size)
        app.key(Key.Escape)
        assertFalse(app.shows("“Kalem 003” silinsin mi?"))
        assertEquals(60, app.books().size)

        app.mouse("Kalem 003")
        app.key(Key.Delete)
        app.key(Key.Enter)
        assertTrue(app.books().none { it.title == "Kalem 003" })
    }

    @Test
    fun theEnterThatOpenedAQuestionDoesNotAnswerIt() {
        app.click("Kitap ekle")
        app.type("Kalem 001", 0)
        app.type("Deniz Yalın", 1)
        val copies = app.books().sumOf { it.copies }
        send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)
        assertTrue(app.shows("Bir kopya daha ekle"))
        repeat(3) { send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, repeat = it + 1) }
        send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)
        assertTrue("still asking", app.shows("Bir kopya daha ekle"))
        assertEquals(copies, app.books().sumOf { it.copies })
        // a new press answers
        send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)
        send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)
        assertEquals(copies + 1, app.books().sumOf { it.copies })
    }

    @Test
    fun aNewShelfOpensWithTheCursorInItsCode() {
        app.go(Routes.SHELVES)
        app.click("Yeni raf")
        app.field().assertIsFocused()
    }

    @Test
    fun theShelfPickerOpensWithTheCursorInItsFilter() {
        // the menu's "Rafa koy…"
        app.mouse("Kalem 003")
        app.key(Key.Menu)
        app.clickLast("Rafa koy…")
        compose.onAllNodes(hasSetTextAction()).onLast().assertIsFocused()
        app.key(Key.Enter)
        assertEquals("Enter takes the first shelf", "B1", app.books().first { it.title == "Kalem 003" }.shelf)
    }
}
