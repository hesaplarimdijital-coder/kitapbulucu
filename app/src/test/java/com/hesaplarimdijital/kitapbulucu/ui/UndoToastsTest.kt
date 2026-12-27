package com.hesaplarimdijital.kitapbulucu.ui

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.Change
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import com.hesaplarimdijital.kitapbulucu.ui.add.AddFormState
import desktopkit.shell.WidthClass
import desktopkit.theme.InputMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The toasts and the forms: on the phone none is up while a form is open, and none is lost by that. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "tr-w411dp-h891dp-hdpi")
class UndoToastsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val app by lazy { ShellFixture(compose) }

    @After
    fun backToTouchMode() = app.keyboard(false)

    private fun has(title: String) = app.books().any { it.title == title }
    private fun pass(millis: Long) {
        compose.mainClock.advanceTimeBy(millis)
        app.settle()
    }

    private fun delete(n: Int) {
        val book = app.books().first { it.title == "Kalem %03d".format(n) }
        compose.runOnUiThread { app.store.submit(Change.Remove(Owner.ME, book), "“${book.title}” silindi") }
        app.settle()
    }

    private fun close() {
        compose.onAllNodes(hasContentDescription("Kapat")).onFirst().performClick()
        app.settle()
        assertNull(app.forms.open)
    }

    /** MKE's file gets another book from outside, and the app reads it again. */
    private fun dadsFileChanges() {
        val uri = Uri.parse("content://test/${Owner.DAD.name}.xlsx")
        val books = BookTable(app.books(Owner.DAD) + Book("Dışarıdan", "Nur Akın"))
        app.documents.bytes[uri] = XlsxWriter.write(listOf(books.toSheetSpec(Owner.DAD.label)))
        compose.runOnUiThread { app.store.refresh() }
        app.settle()
    }

    @Test
    fun aFormTakesTheToastAwayAndClosingItBringsItBack() {
        app.open(Routes.LIBRARY, WidthClass.Compact)
        delete(1)
        assertTrue(app.shows("“Kalem 001” silindi"))
        app.click("Kitap ekle")
        assertFalse(app.shows("“Kalem 001” silindi"))
        pass(30_000)
        assertNotNull("the offer is kept", app.store.lastStep.value)
        close()
        assertTrue(app.shows("“Kalem 001” silindi"))
        app.click("Geri al")
        assertTrue(has("Kalem 001"))
    }

    /** The usual way: "Kaydet" sets the step while the form is still open for a moment. */
    @Test
    fun anEditOffersUndoOnTheListForItsUsualTime() {
        app.open(Routes.LIBRARY, WidthClass.Compact)
        app.click("Kalem 002")
        app.click("Düzenle")
        app.type("x")
        app.click("Kaydet")
        assertNull(app.forms.open)
        val edited = app.books().first { it.title.startsWith("Kalem 002") }.title
        assertEquals("Kalem 002x", edited)
        assertTrue(app.shows("Geri al"))
        pass(5_000)
        assertTrue("still there after 6 s", app.shows("Geri al"))
        app.click("Geri al")
        assertTrue(has("Kalem 002"))
        assertFalse(has("Kalem 002x"))
    }

    @Test
    fun theToastOfAnEditLeavesByItself() {
        app.open(Routes.LIBRARY, WidthClass.Compact)
        app.click("Kalem 002")
        app.click("Düzenle")
        app.type("x")
        app.click("Kaydet")
        pass(10_000)
        assertFalse(app.shows("Geri al"))
        assertNull(app.store.lastStep.value)
        // over: opening and closing a form does not bring it back
        app.click("Kitap ekle")
        close()
        assertFalse(app.shows("Geri al"))
    }

    @Test
    fun afterSeveralAddsClosingTheFormOffersTheLast() {
        app.open(Routes.LIBRARY, WidthClass.Compact)
        app.click("Kitap ekle")
        for (title in listOf("Birinci Kitap", "İkinci Kitap")) {
            app.type(title)
            app.click("Kaydet")
            assertFalse(app.shows("Geri al"))
        }
        close()
        assertTrue(app.shows("“İkinci Kitap” eklendi"))
        app.click("Geri al")
        assertTrue(has("Birinci Kitap"))
        assertFalse(has("İkinci Kitap"))
    }

    @Test
    fun theUndoneNoteLeavesWhenAFormOpens() {
        app.open(Routes.LIBRARY, WidthClass.Compact)
        delete(1)
        app.click("Geri al")
        assertTrue(app.shows("Geri alındı: “Kalem 001” silindi"))
        app.click("Kitap ekle")
        assertFalse(app.shows("Geri alındı: “Kalem 001” silindi"))
    }

    @Test
    fun theListUpdatedNoteWaitsForTheForm() {
        app.open(Routes.LIBRARY, WidthClass.Compact)
        app.click("Kitap ekle")
        dadsFileChanges()
        assertFalse(app.shows("MKE'nin listesi güncellendi"))
        close()
        assertTrue(app.shows("MKE'nin listesi güncellendi"))
        pass(10_000)
        assertFalse(app.shows("MKE'nin listesi güncellendi"))
    }

    /** Both have waited: the kit shows one toast at a time, and the offer matters more than the note. */
    @Test
    fun theOfferWinsOverTheListUpdatedNote() {
        app.open(Routes.LIBRARY, WidthClass.Compact)
        app.click("Kitap ekle")
        app.type("Yeni Kitap")
        app.click("Kaydet")
        dadsFileChanges()
        close()
        assertTrue(app.shows("“Yeni Kitap” eklendi"))
        app.click("Geri al")
        assertFalse(has("Yeni Kitap"))
    }

    // ------------------------------------------------------------- tablet and DeX: the toast stays up over forms

    private fun buttons(text: String): List<Rect> = compose.onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().map { it.boundsInRoot }.filter { it.height > 0 }

    /**
     * In a small window the message of a long toast can lie on a form's buttons (a tap does nothing
     * then), but never its "Geri al": no tap meant for the form takes a change back.
     */
    private fun undoIsNeverOnAFormButton(width: WidthClass, input: InputMode) {
        app.open(Routes.LIBRARY, width, input)
        for (title in listOf("Kısa", "Çok Uzun Adlı Bir Kitabın Çok Uzun Adı ve Alt Başlığı, İkinci Cilt, Üçüncü Baskı")) {
            for (request in listOf(FormRequest.Add(), FormRequest.Edit(Owner.ME, app.books()[5]), FormRequest.Wish(Owner.ME))) {
                val route = if (request is FormRequest.Wish) Routes.WISHES else Routes.LIBRARY
                app.go(route)
                compose.runOnUiThread {
                    app.store.submit(Change.Remove(Owner.ME, app.books().first()), "“$title” silindi")
                    app.forms.open(request, route) { it.newState(Owner.ME).also { form -> (form as? AddFormState)?.showMore = true } }
                }
                app.settle()
                // the buttons as low as they get: a form longer than the window is scrolled to its end
                val save = compose.onAllNodes(hasText("Kaydet") and hasClickAction())
                runCatching { save.onLast().performScrollTo() }
                app.settle()
                val undo = buttons("Geri al").single()
                assertTrue("Kaydet is on screen", buttons("Kaydet").isNotEmpty())
                for (name in listOf("Kaydet", "Temizle", "Vazgeç")) {
                    for (button in buttons(name)) assertFalse("$request: $name $button under Geri al $undo", button.overlaps(undo))
                }
                compose.runOnUiThread { app.forms.close() }
                app.settle()
            }
        }
    }

    @Test
    @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun undoIsNeverOnAFormButton1920x1080() = undoIsNeverOnAFormButton(WidthClass.ExtraLarge, InputMode.Pointer)

    @Test
    @Config(qualifiers = "tr-w1280dp-h800dp-mdpi")
    fun undoIsNeverOnAFormButton1280x800() = undoIsNeverOnAFormButton(WidthClass.Large, InputMode.Pointer)

    @Test
    @Config(qualifiers = "tr-w1280dp-h720dp-mdpi")
    fun undoIsNeverOnAFormButton1280x720() = undoIsNeverOnAFormButton(WidthClass.Large, InputMode.Pointer)

    @Test
    @Config(qualifiers = "tr-w1000dp-h600dp-mdpi")
    fun undoIsNeverOnAFormButton1000x600() = undoIsNeverOnAFormButton(WidthClass.Expanded, InputMode.Pointer)

    @Test
    @Config(qualifiers = "tr-w900dp-h700dp-mdpi")
    fun undoIsNeverOnAFormButton900x700() = undoIsNeverOnAFormButton(WidthClass.Expanded, InputMode.Pointer)

    @Test
    @Config(qualifiers = "tr-w700dp-h600dp-mdpi")
    fun undoIsNeverOnAFormButton700x600() = undoIsNeverOnAFormButton(WidthClass.Medium, InputMode.Pointer)

    @Test
    @Config(qualifiers = "tr-w1480dp-h924dp-mdpi")
    fun undoIsNeverOnAFormButtonTablet1480x924() = undoIsNeverOnAFormButton(WidthClass.Large, InputMode.Touch)

    @Test
    @Config(qualifiers = "tr-w924dp-h1480dp-mdpi")
    fun undoIsNeverOnAFormButtonTablet924x1480() = undoIsNeverOnAFormButton(WidthClass.Expanded, InputMode.Touch)

    @Test
    @Config(qualifiers = "tr-w1280dp-h800dp-mdpi")
    fun undoIsNeverOnAFormButtonTablet1280x800() = undoIsNeverOnAFormButton(WidthClass.Large, InputMode.Touch)

    @Test
    @Config(qualifiers = "tr-w740dp-h924dp-mdpi")
    fun undoIsNeverOnAFormButtonTablet740x924() = undoIsNeverOnAFormButton(WidthClass.Medium, InputMode.Touch)
}
