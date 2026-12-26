package com.hesaplarimdijital.kitapbulucu.ui.library

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.rightClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.ui.Routes
import com.hesaplarimdijital.kitapbulucu.ui.shelves.ShelfTarget
import desktopkit.shell.WidthClass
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

/** The library table by mouse and keyboard: what is marked on screen is what the keys and the menu act on. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
class LibraryTableKeysTest {

    /** A window used with a mouse and a keyboard is not in touch mode; the kit's rows and headings take the focus only then. */
    @get:Rule(order = 0)
    val noTouchMode = object : ExternalResource() {
        override fun before() = InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        override fun after() = InstrumentationRegistry.getInstrumentation().resetInTouchMode()
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app by lazy { LibraryListFixture(compose) }

    private fun open() = app.open(WidthClass.ExtraLarge, InputMode.Pointer)
    private fun openInRoot() = app.open(WidthClass.ExtraLarge, InputMode.Pointer, root = true)
    private fun marked() = app.marked("Kalem")
    private fun kalem(vararg numbers: Int) = numbers.map { "Kalem %03d".format(it) }
    private fun shift(vararg codes: Int) = app.press(*codes, meta = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON)
    private fun ctrl(code: Int) = app.press(code, meta = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON)
    private fun editing() = app.says("Kitabı düzenle") || compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size > 2
    private fun field(index: Int) = compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes()[index].config.getOrNull(SemanticsProperties.EditableText)?.text
    private fun click(label: String) {
        compose.onNodeWithText(label).performClick()
        compose.waitForIdle()
    }

    private fun asks(title: String) = assertTrue("asks: $title", app.says("$title silinsin mi?"))

    // ---- D-4, the four cases reported

    @Test
    fun f2EditsTheClickedRow() {
        open()
        app.mouse("Kalem 003")
        app.press(KeyEvent.KEYCODE_F2)
        assertTrue(editing())
        assertEquals("Kalem 003", field(0))
    }

    @Test
    fun delAfterTheArrowsActsOnTheMarkedRow() {
        open()
        app.mouse("Kalem 003")
        app.press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(kalem(5), marked())
        app.press(KeyEvent.KEYCODE_DPAD_UP)
        assertEquals(kalem(4), marked())
        app.press(KeyEvent.KEYCODE_FORWARD_DEL)
        asks("“Kalem 004”")
        // the keys work on after the question was closed
        click("Vazgeç")
        app.press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_F2)
        assertEquals("Kalem 005", field(0))
    }

    @Test
    fun aRowReachedByKeyboardIsMarkedAndTakesTheKeys() {
        open()
        app.row("Kalem 003").requestFocus()
        compose.waitForIdle()
        assertEquals(kalem(3), marked())
        app.press(KeyEvent.KEYCODE_F2)
        assertEquals("Kalem 003", field(0))
    }

    @Test
    fun shiftAndArrowsMarkAsManyRowsAsWerePassed() {
        open()
        app.mouse("Kalem 008")
        shift(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(kalem(8, 9, 10), marked())
        assertTrue(app.says("3 kitap seçili"))
        shift(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_UP)
        assertEquals(kalem(7, 8), marked())
    }

    @Test
    fun escLeavesNothingThatDelCouldHit() {
        open()
        app.mouse("Kalem 006")
        app.press(KeyEvent.KEYCODE_ESCAPE)
        assertEquals(emptyList<String>(), marked())
        app.press(KeyEvent.KEYCODE_FORWARD_DEL, KeyEvent.KEYCODE_F2)
        assertFalse(app.says("silinsin mi"))
        assertFalse(editing())
    }

    /** Two keys before the next frame: Del must not see the row that was marked before the arrow. */
    @Test
    fun quickKeysActOnTheRowMarkedLast() {
        open()
        app.mouse("Kalem 003")
        compose.runOnUiThread {
            for (code in listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_FORWARD_DEL)) {
                compose.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
                compose.activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
            }
        }
        compose.waitForIdle()
        asks("“Kalem 004”")
    }

    // ---- the other keys

    @Test
    fun homeEndAndPagesScrollTheMarkedRowIntoView() {
        open()
        app.mouse("Kalem 003")
        app.press(KeyEvent.KEYCODE_MOVE_END)
        assertEquals(kalem(120), marked())
        app.press(KeyEvent.KEYCODE_PAGE_UP)
        val up = marked().single()
        assertTrue(up, up > "Kalem 080" && up < "Kalem 110")
        app.press(KeyEvent.KEYCODE_MOVE_HOME)
        assertEquals(kalem(1), marked())
        assertEquals("Kalem 001", app.rows("Kalem").first())
        repeat(40) { app.press(KeyEvent.KEYCODE_DPAD_DOWN) }
        assertEquals(kalem(41), marked())
        shift(KeyEvent.KEYCODE_MOVE_HOME)
        assertTrue(app.says("41 kitap seçili"))
    }

    /** The bar with "N kitap seçili" comes in above the rows and pushes them down. */
    @Test
    fun theRowMarkedByAKeyStaysInViewWhenTheSelectionBarComes() {
        open()
        val last = app.rows("Kalem").last { app.row(it).fetchSemanticsNode().boundsInRoot.height >= 30 }
        app.mouse(last)
        shift(KeyEvent.KEYCODE_DPAD_DOWN)
        val next = "Kalem %03d".format(last.takeLast(3).toInt() + 1)
        val full = app.row("Kalem %03d".format(last.takeLast(3).toInt() - 5)).fetchSemanticsNode().boundsInRoot.height
        assertTrue(app.says("2 kitap seçili"))
        assertEquals(full, app.row(next).fetchSemanticsNode().boundsInRoot.height, 0.5f)
    }

    @Test
    fun aFrameDrawnWithTheMouseIsWhatTheKeysActOn() {
        open()
        val to = app.row("Kalem 006").fetchSemanticsNode().boundsInRoot.center - app.row("Kalem 003").fetchSemanticsNode().boundsInRoot.center
        app.row("Kalem 003").performMouseInput {
            moveTo(center)
            press()
            repeat(6) { moveBy(to / 6f) }
            release()
        }
        compose.waitForIdle()
        assertEquals(kalem(3, 4, 5, 6), marked())
        app.press(KeyEvent.KEYCODE_FORWARD_DEL)
        asks("4 kitap")
        click("Vazgeç")
        app.press(KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(kalem(7), marked())
    }

    @Test
    fun ctrlAAsksOnceForEveryBook() {
        open()
        app.mouse("Kalem 003")
        ctrl(KeyEvent.KEYCODE_A)
        assertTrue(app.says("120 kitap seçili"))
        app.press(KeyEvent.KEYCODE_FORWARD_DEL)
        asks("120 kitap")
    }

    @Test
    fun aShiftClickGoesOnFromTheArrows() {
        open()
        app.mouse("Kalem 003")
        app.press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)
        shiftClick("Kalem 007")
        assertEquals(kalem(5, 6, 7), marked())
    }

    private fun shiftClick(text: String) {
        val at = app.row(text).fetchSemanticsNode().boundsInWindow.center
        compose.runOnUiThread {
            val now = android.os.SystemClock.uptimeMillis()
            for (action in listOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP)) {
                val properties = arrayOf(android.view.MotionEvent.PointerProperties().apply { id = 0; toolType = android.view.MotionEvent.TOOL_TYPE_MOUSE })
                val coordinates = arrayOf(android.view.MotionEvent.PointerCoords().apply { x = at.x; y = at.y; pressure = 1f })
                val buttons = if (action == android.view.MotionEvent.ACTION_DOWN) android.view.MotionEvent.BUTTON_PRIMARY else 0
                compose.activity.dispatchTouchEvent(
                    android.view.MotionEvent.obtain(now, now + 10, action, 1, properties, coordinates, KeyEvent.META_SHIFT_ON, buttons, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_MOUSE, 0),
                )
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun theMarkStaysWhereADeletedBookWas() {
        open()
        app.mouse("Kalem 004")
        app.press(KeyEvent.KEYCODE_FORWARD_DEL)
        click("Sil")
        assertEquals(emptyList<String>(), marked())
        app.press(KeyEvent.KEYCODE_DPAD_DOWN)
        // Kalem 005 has moved up into its place
        assertEquals(kalem(5), marked())
    }

    @Test
    fun theMenuKeyOpensTheMarkedRowsMenu() {
        open()
        app.mouse("Kalem 004")
        app.press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_MENU)
        click("Düzenle")
        assertEquals("Kalem 005", field(0))
    }

    private fun focused() = compose.onAllNodes(isFocused()).fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.Text)?.joinToString { text -> text.text } }

    /** The rows are one stop, as in the kit: the headings before them, the rest of the window after them. */
    @Test
    fun tabGoesFromTheHeadingsToTheMarkedRowAndOut() {
        openInRoot()
        app.mouse("Kalem 004")
        app.press(KeyEvent.KEYCODE_DPAD_DOWN)
        shift(KeyEvent.KEYCODE_TAB)
        assertEquals(listOf<String?>("Kitap Adı"), focused())
        // Del there does nothing to the marked book, and Enter sorts
        app.press(KeyEvent.KEYCODE_FORWARD_DEL)
        assertFalse(app.says("silinsin mi"))
        app.press(KeyEvent.KEYCODE_ENTER)
        assertFalse(editing())
        // forwards: the other headings, then the rows; the marked one stays marked
        val seen = List(7) { app.press(KeyEvent.KEYCODE_TAB); focused().singleOrNull() }
        assertEquals(listOf("Yazar", "Raf", "Adet", "İmzalı", "Yayınevi", "Yıl", null), seen)
        assertEquals(kalem(5), marked())
        app.press(KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(kalem(6), marked())
        app.press(KeyEvent.KEYCODE_TAB)
        assertFalse(focused().any { it == "Yıl" || it.orEmpty().startsWith("Kalem") })
        app.press(KeyEvent.KEYCODE_FORWARD_DEL)
        assertFalse(app.says("silinsin mi"))
    }

    @Test
    fun tabMarksTheFirstRowWhenNothingIsMarked() {
        openInRoot()
        app.row("Yıl").requestFocus()
        app.press(KeyEvent.KEYCODE_TAB)
        assertEquals(kalem(1), marked())
        app.press(KeyEvent.KEYCODE_ENTER)
        assertEquals("Kalem 001", field(0))
    }

    // ---- D-22

    @Test
    fun enterOpensTheForm() {
        open()
        app.mouse("Kalem 003")
        app.press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_ENTER)
        assertEquals("Kalem 004", field(0))
    }

    @Test
    fun aDoubleClickOpensTheForm() {
        open()
        app.row("Kalem 003").performMouseInput { doubleClick() }
        compose.waitForIdle()
        assertEquals("Kalem 003", field(0))
    }

    @Test
    fun clicksOnTwoRowsAreNoDoubleClick() {
        open()
        app.row("Kalem 003").performMouseInput { click() }
        app.row("Kalem 004").performMouseInput { click() }
        compose.waitForIdle()
        assertEquals(kalem(4), marked())
        assertFalse(editing())
    }

    // ---- D-8

    @Test
    fun delDeletesAllMarkedRowsAsOneStep() {
        open()
        app.mouse("Kalem 003")
        shift(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)
        // one form cannot edit three books
        app.press(KeyEvent.KEYCODE_F2, KeyEvent.KEYCODE_ENTER)
        assertFalse(editing())
        app.press(KeyEvent.KEYCODE_FORWARD_DEL)
        asks("3 kitap")
        click("Sil")
        assertEquals(kalem(1, 2, 6), app.rows("Kalem").take(3))
        assertEquals("3 kitap silindi", app.store.lastStep.value!!.label)
        compose.runOnUiThread { app.store.undo() }
        compose.waitForIdle()
        assertEquals(120, app.store.state(Owner.ME).table!!.books.size)
    }

    @Test
    fun theMenuOfSeveralRowsOffersOnlyWhatWorksOnAll() {
        open()
        app.mouse("Kalem 003")
        shift(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)
        app.row("Kalem 004").performMouseInput { rightClick() }
        compose.waitForIdle()
        assertTrue(app.says("3 kitabı rafa koy…"))
        assertFalse(app.says("Düzenle"))
        assertFalse(app.says("Öteki listeye taşı"))
        click("3 kitabı sil…")
        asks("3 kitap")
    }

    @Test
    fun copyTakesEveryMarkedRow() {
        open()
        app.mouse("Kalem 003")
        shift(KeyEvent.KEYCODE_DPAD_DOWN)
        app.press(KeyEvent.KEYCODE_MENU)
        click("Kopyala")
        val clipboard = compose.activity.getSystemService(android.content.ClipboardManager::class.java)
        val lines = clipboard.primaryClip!!.getItemAt(0).text.toString().lines()
        assertEquals(kalem(3, 4), lines.map { it.substringBefore(" — ") })
    }

    // ---- D-10

    @Test
    @Config(qualifiers = "tr-w1280dp-h800dp-mdpi")
    fun aTapOnATabletOpensTheBooksSheet() {
        app.open(WidthClass.Expanded, InputMode.Touch)
        app.tap("Kalem 003")
        assertTrue(app.says("Öteki listeye taşı"))
        assertTrue(app.says("İmzalı"))
        click("Düzenle")
        assertEquals("Kalem 003", field(0))
    }

    @Test
    @Config(qualifiers = "tr-w1280dp-h800dp-mdpi")
    fun pickingRowsByTouchIsAsBefore() {
        app.open(WidthClass.Expanded, InputMode.Touch)
        click("Seç")
        app.tap("Kalem 003")
        app.tap("Kalem 005")
        assertTrue(app.says("2 kitap seçili"))
        assertFalse(app.says("Öteki listeye taşı"))
        app.row("Kalem 005").performTouchInput { longClick() }
        compose.waitForIdle()
        assertTrue(app.says("2 kitabı sil…"))
    }

    // ---- an open shelf has the same table

    @Test
    fun theKeysWorkOnAnOpenShelf() {
        app.open(WidthClass.ExtraLarge, InputMode.Pointer, route = Routes.SHELVES, shelf = ShelfTarget(Owner.ME, "SALON-VITRIN-01"))
        app.mouse("Kalem 008")
        app.press(KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(kalem(15), marked())
        app.press(KeyEvent.KEYCODE_FORWARD_DEL)
        asks("“Kalem 015”")
    }
}
