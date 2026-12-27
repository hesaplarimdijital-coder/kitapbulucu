package com.hesaplarimdijital.kitapbulucu.ui

import android.content.res.Configuration
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.Change
import com.hesaplarimdijital.kitapbulucu.ui.importing.PickedFile
import com.hesaplarimdijital.kitapbulucu.xlsx.Sheet
import com.hesaplarimdijital.kitapbulucu.xlsx.Workbook
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import desktopkit.shell.WidthClass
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

private const val PHONE = "tr-w411dp-h891dp-hdpi"
private const val RAIL = "tr-w900dp-h700dp-mdpi"
private const val DISCARD = "Yazdıklarınız silinsin mi?"
private const val KEEP = "Yazmaya devam et"

/** The add, edit, wish and merge forms over the app's screens: what they keep, how they close, what they ask. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "tr-w1280dp-h800dp-mdpi")
class FormsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val app by lazy { ShellFixture(compose) }

    @After
    fun backToTouchMode() = app.keyboard(false)

    private val kalem1 = Book("Kalem 001", "Deniz Yalın", "B2")
    private fun edit() = FormRequest.Edit(Owner.ME, kalem1)
    private fun open(route: String = Routes.LIBRARY, width: WidthClass = WidthClass.ExtraLarge) = app.open(route, width)

    private fun openForm(request: FormRequest) {
        compose.runOnUiThread { app.forms.open(request, route()) { it.newState(Owner.ME) } }
        app.settle()
    }

    private var at = Routes.LIBRARY
    private fun route() = at

    // --------------------------------------------------------------- what was typed stays

    @Test
    fun typedChangesSurviveDarkModeAndFontSize() {
        app.open(Routes.SEARCH, form = edit())
        app.field().performTextClearance()
        app.field().performTextInput("Kalemlik")
        compose.runOnUiThread {
            val config = Configuration(compose.activity.resources.configuration)
            config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
            config.fontScale = 1.15f
            compose.activity.window.decorView.dispatchConfigurationChanged(config)
        }
        app.settle()
        assertEquals("Kalemlik", app.typed())
        app.click("Kaydet")
        assertTrue(app.books().any { it.title == "Kalemlik" })
    }

    // --------------------------------------------------------------- the screen under a form

    private fun searchStays(width: WidthClass) {
        open(Routes.SEARCH, width)
        app.field().performTextInput("kalem 01")
        app.settle()
        at = Routes.SEARCH
        openForm(edit())
        assertEquals("Kalem 001", app.typed())
        app.back()
        assertEquals("kalem 01", app.typed())
        assertTrue(app.rows("Kalem").isNotEmpty())
    }

    private fun libraryStays(width: WidthClass) {
        open(width = width)
        app.click("MKE")
        if (width == WidthClass.Compact) {
            compose.onNode(hasContentDescription("Sırala")).performClick()
            app.settle()
            app.click("Yazara göre")
        } else {
            app.click("Yazar")
        }
        compose.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText("Defter 040"))
        app.settle()
        val before = app.rows("Defter")
        openForm(FormRequest.Edit(Owner.DAD, Book("Defter 040", "Yazar 080", "A5")))
        app.back()
        assertEquals(before, app.rows("Defter"))
    }

    private fun shelfStays(width: WidthClass) {
        open(Routes.SHELVES, width)
        app.click("MKE")
        app.click("A3")
        val before = app.rows("Defter")
        assertTrue(before.isNotEmpty())
        at = Routes.SHELVES
        openForm(FormRequest.Edit(Owner.DAD, Book("Defter 002", "Yazar 074", "A3")))
        app.back()
        assertEquals("the shelf is still open", before, app.rows("Defter"))
    }

    @Test fun theSearchIsThereAfterAForm() = searchStays(WidthClass.ExtraLarge)
    @Test @Config(qualifiers = PHONE) fun theSearchIsThereAfterAFormOnThePhone() = searchStays(WidthClass.Compact)
    @Test fun theLibraryIsAsItWasAfterAForm() = libraryStays(WidthClass.ExtraLarge)
    @Test @Config(qualifiers = PHONE) fun theLibraryIsAsItWasAfterAFormOnThePhone() = libraryStays(WidthClass.Compact)
    @Test fun theOpenShelfIsThereAfterAForm() = shelfStays(WidthClass.ExtraLarge)
    @Test @Config(qualifiers = PHONE) fun theOpenShelfIsThereAfterAFormOnThePhone() = shelfStays(WidthClass.Compact)

    // --------------------------------------------------------------- shortcuts act once

    @Test
    fun aShortcutUsedBeforeSetupDoesNotOpenTheFormAgain() {
        open()
        app.addFocus++
        app.mergeFocus++
        app.settle()
        assertNotNull(app.forms.open)
        compose.runOnUiThread { app.forms.close() }
        app.settle()
        // "Sütunları seç" covers the app and closes again
        app.shown = false
        app.settle()
        app.shown = true
        app.settle()
        assertNull(app.forms.open)
        app.addFocus++
        app.settle()
        assertTrue(app.forms.open?.request is FormRequest.Add)
    }

    @Test
    fun aHalfFilledFormOutlivesColumnMapping() {
        open()
        app.addFocus++
        app.settle()
        app.field().performTextInput("Yarım")
        app.shown = false
        app.settle()
        app.shown = true
        app.settle()
        assertNull(app.forms.open)
        app.addFocus++
        app.settle()
        assertEquals("Yarım", app.typed())
    }

    // --------------------------------------------------------------- ways out

    @Test
    fun theAddFormClosesWithItsButtonAndWithEsc() {
        open()
        app.click("Kitap ekle")
        assertNotNull(app.forms.open)
        app.click("Kapat")
        assertNull(app.forms.open)
        assertTrue(app.rows("Kalem").isNotEmpty())
        app.click("Kitap ekle")
        app.key(Key.Escape)
        assertNull(app.forms.open)
    }

    @Test
    fun escClosesTheSuggestionsFirst() {
        app.open(form = FormRequest.Add(), route = Routes.SEARCH)
        val author = compose.onAllNodes(hasSetTextAction())[1]
        author.performClick()
        author.performTextInput("Deniz")
        compose.waitUntil(5_000) { app.shows("Deniz Yalın") }
        app.key(Key.Escape)
        assertFalse(app.shows("Deniz Yalın"))
        assertNotNull("the form is still there", app.forms.open)
        assertFalse(app.shows(DISCARD))
        app.key(Key.Escape)
        assertTrue(app.shows(DISCARD))
    }

    @Test
    fun theSidebarEntryOfTheScreenClosesTheForm() {
        open()
        app.click("Kitap ekle")
        app.click("Kütüphane")
        assertNull(app.forms.open)
        // half-filled: kept, and there when the form is opened again
        app.click("Kitap ekle")
        app.field().performTextInput("Yarım")
        app.click("Kütüphane")
        assertNull(app.forms.open)
        app.click("Kitap ekle")
        assertEquals("Yarım", app.typed())
        assertTrue(app.shows("Yarım bıraktığınız form geri geldi; henüz kaydedilmedi."))
    }

    @Test
    @Config(qualifiers = RAIL)
    fun onTheRailTheFormHasItsTitleAndACross() {
        open(width = WidthClass.Medium)
        app.click("Kitap ekle")
        app.field().assertIsDisplayed()
        assertTrue(app.shows("Kitap ekle"))
        assertFalse("the screen's own title is not above the form", compose.onAllNodes(hasText("Kütüphane") and !hasClickAction()).fetchSemanticsNodes().any { it.boundsInRoot.left > 100 })
        compose.onNode(hasContentDescription("Kapat") and hasClickAction()).performClick()
        app.settle()
        assertNull(app.forms.open)
        openForm(FormRequest.Import)
        assertTrue(app.shows("Excel birleştir"))
    }

    @Test
    fun systemBackClosesTheFormNotTheScreen() {
        open()
        app.click("Kitap ekle")
        app.back()
        assertNull(app.forms.open)
        assertTrue("still in Kütüphane", app.rows("Kalem").isNotEmpty())
    }

    // --------------------------------------------------------------- nothing typed is lost silently

    /** Every way that closes [request]'s form or puts another in its place asks once something was typed. */
    private fun asksBeforeClosing(request: FormRequest, vararg closers: Pair<String, () -> Unit>) {
        for ((name, close) in closers) {
            openForm(request)
            close()
            assertFalse("$name: nothing typed, nothing asked", app.shows(DISCARD))
            compose.runOnUiThread { app.forms.close() }
            app.settle()
            openForm(request)
            app.field().performTextInput("x")
            val typed = app.typed()
            close()
            assertTrue("$name asks", app.shows(DISCARD))
            app.click(KEEP)
            assertEquals("$name: the text is still there", typed, app.typed())
            close()
            app.click("Sil")
            assertFalse(app.shows(DISCARD))
            assertTrue("$name: given up", app.forms.open?.state?.changed != true)
            compose.runOnUiThread { app.forms.close() }
            app.settle()
        }
        assertEquals("nothing was saved", 60, app.books().size)
    }

    private val back = "Back" to { app.back() }
    private val esc = "Esc" to { app.key(Key.Escape) }
    private val ctrlShiftO = "Ctrl+Shift+O" to { app.mergeFocus++; app.settle() }
    private val ctrlN = "Ctrl+N" to { app.addFocus++; app.settle() }
    private val cancel = "Vazgeç" to { app.click("Vazgeç") }

    @Test fun theAddFormAsks() { open(); asksBeforeClosing(FormRequest.Add(), back, esc, ctrlN, ctrlShiftO, "Kapat" to { app.click("Kapat") }) }
    @Test fun theEditFormAsks() { open(); asksBeforeClosing(edit(), back, esc, ctrlN, ctrlShiftO, cancel) }
    @Test fun theWishFormAsks() { open(); asksBeforeClosing(FormRequest.Wish(Owner.ME), back, esc, ctrlN, cancel) }
    @Test fun theWishEditFormAsks() { open(); asksBeforeClosing(FormRequest.EditWish(Owner.ME, Book("Zeytin Defteri", "Leyla Umut")), back, esc, cancel) }
    @Test fun theBoughtFormAsks() { open(); asksBeforeClosing(FormRequest.Bought(Owner.ME, Book("Zeytin Defteri", "Leyla Umut")), back, esc, cancel) }

    @Test
    @Config(qualifiers = PHONE)
    fun theCrossOnThePhoneAsks() {
        open(width = WidthClass.Compact)
        asksBeforeClosing(FormRequest.Add(), back, "×" to { compose.onNode(hasContentDescription("Kapat") and hasClickAction()).performClick(); app.settle() })
    }

    @Test
    fun enterOnTheQuestionKeepsTheText() {
        app.keyboard(true)
        open()
        app.click("Kitap ekle")
        app.field().performTextInput("Yarım")
        app.back()
        app.key(Key.Enter)
        assertEquals("Yarım", app.typed())
    }

    @Test
    fun aSavedFormIsNotAskedAbout() {
        open()
        app.click("Kitap ekle")
        app.field().performTextInput("Mor Salkım")
        app.key(Key.Enter)
        assertTrue(app.books().any { it.title == "Mor Salkım" })
        assertFalse(app.shows(DISCARD))
        app.key(Key.Escape)
        assertNull(app.forms.open)
    }

    @Test
    fun anotherScreenKeepsWhatWasTyped() {
        open()
        openForm(edit())
        app.field().performTextInput("x")
        val typed = app.typed()
        app.click("Raflar")
        assertNull(app.forms.open)
        assertFalse(app.shows(DISCARD))
        // another book's form is its own; the first one waits
        at = Routes.SHELVES
        openForm(FormRequest.Edit(Owner.ME, Book("Kalem 002", "Deniz Yalın", "B3")))
        assertEquals("Kalem 002", app.typed())
        app.back()
        openForm(edit())
        assertEquals(typed, app.typed())
    }

    @Test
    fun aTitleFromTheSearchDoesNotReplaceAHalfFilledForm() {
        open()
        app.click("Kitap ekle")
        app.field().performTextInput("Yarım")
        app.click("Ara")
        at = Routes.SEARCH
        openForm(FormRequest.Add("Mor Salkım"))
        assertTrue(app.shows(DISCARD))
        app.click(KEEP)
        assertEquals("Yarım", app.typed())
        app.click("Ara")
        openForm(FormRequest.Add("Mor Salkım"))
        app.click("Sil")
        assertEquals("Mor Salkım", app.typed())
    }

    // --------------------------------------------------------------- merge

    private val file = PickedFile(
        "liste.xlsx",
        Workbook(
            listOf(
                Sheet("Liste", listOf(listOf("Kitap Adı", "Yazar"), listOf("Kalem 001", "Deniz Yalın"), listOf("Mor Salkım", "Nur Akın"), listOf("Mavi Tren", "Nur Akın"))),
                Sheet("Alınacaklar", listOf(listOf("Kitap Adı", "Yazar"), listOf("Alınacak Kitap", "Nur Akın"))),
            ),
        ),
    )

    @Test
    fun aMergeWithTicksAsksAndIsKept() {
        app.open(Routes.SEARCH, form = FormRequest.Import, merge = file)
        assertTrue(app.shows("Mor Salkım"))
        app.back()
        assertNull("nothing ticked, nothing asked", app.forms.open)

        val state = com.hesaplarimdijital.kitapbulucu.ui.importing.ImportFormState(Owner.ME, file)
        at = Routes.SEARCH
        compose.runOnUiThread { app.forms.open(FormRequest.Import, route()) { state } }
        app.settle()
        app.click("Mor Salkım")
        assertEquals(1, state.addedOff.size)
        app.key(Key.Escape)
        assertTrue(app.shows("Seçimleriniz silinsin mi?"))
        app.click("Birleştirmeye dön")
        // another screen: the ticks are kept, and stay on their book when the list changes meanwhile
        app.click("Kütüphane")
        compose.runOnUiThread { app.store.submit(Change.Add(Owner.ME, Book("Mavi Tren", "Nur Akın")), "x") }
        app.mergeFocus++
        app.settle()
        val plan = state.plan!!
        assertEquals(listOf("Mor Salkım"), state.addedOff.map { plan.added[it].title })
        assertEquals(listOf("Mor Salkım"), plan.added.map { it.title })
    }

    @Test
    fun backOnTheColumnStepReturnsToTheReview() {
        app.open(Routes.SEARCH, form = FormRequest.Import, merge = file)
        app.click("Sütunları seç")
        assertTrue(app.shows("Başlık satırı"))
        app.back()
        assertFalse(app.shows("Başlık satırı"))
        assertTrue(app.shows("Uygula"))
        app.click("Sütunları seç")
        app.key(Key.Escape)
        assertTrue("Esc does the same", app.shows("Uygula"))
    }

    @Test
    fun aToBuySheetIsNotOfferedForMerging() {
        assertEquals(listOf("Liste"), file.sheets.map { it.name })
        app.open(Routes.SEARCH, form = FormRequest.Import, merge = file)
        assertFalse("one sheet: nothing to choose", app.shows("Sayfa"))
    }

    // --------------------------------------------------------------- the add form's questions

    @Test
    fun enterAnswersAndAChangedFieldDropsTheQuestion() {
        app.keyboard(true)
        open()
        app.click("Kitap ekle")
        app.field().performTextInput("Kalem 001")
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("Deniz Yalın")
        app.key(Key.Enter)
        assertTrue(app.shows("Bir kopya daha ekle"))
        // Esc goes back to the form, and another title is checked on its own
        app.key(Key.Escape)
        assertFalse(app.shows("Bir kopya daha ekle"))
        assertNotNull(app.forms.open)
        app.field().performTextClearance()
        app.field().performTextInput("Kalem 002")
        app.key(Key.Enter)
        assertTrue("the new title is asked about", app.shows("Kalem 002") && app.shows("Bir kopya daha ekle"))
        val before = app.books().sumOf { it.copies }
        app.key(Key.Enter)
        assertEquals(before + 1, app.books().sumOf { it.copies })
    }

    @Test
    fun theOtherPersonsListIsAskedAboutOnce() {
        open()
        app.click("Kitap ekle")
        app.clickLast("MKE")
        app.field().performTextInput("Bir")
        app.key(Key.Enter)
        assertTrue(app.shows("o liste öteki kişinin", part = true))
        app.key(Key.Enter)
        assertTrue(app.books(Owner.DAD).any { it.title == "Bir" })
        app.field().performTextInput("İki")
        app.key(Key.Enter)
        assertTrue("no second question", app.books(Owner.DAD).any { it.title == "İki" })
        app.key(Key.Escape)
        // a new form asks again
        app.click("Kitap ekle")
        app.clickLast("MKE")
        app.field().performTextInput("Üç")
        app.key(Key.Enter)
        assertTrue(app.shows("o liste öteki kişinin", part = true))
    }

    @Test
    fun aBookForAListWithoutAFileIsRefused() {
        app.open(onlyMine = true)
        app.click("Kitap ekle")
        app.clickLast("MKE")
        app.field().performTextInput("Bir")
        app.key(Key.Enter)
        assertTrue(app.shows("MKE'nin listesi için dosya seçilmemiş"))
        app.click("Tamam")
        assertEquals("Bir", app.typed())
        assertFalse(app.store.canUndo)
        assertEquals(0, app.store.state(Owner.DAD).pendingChanges)
    }

    @Test
    fun addingFromTheOtherListIsForThatList() {
        open()
        app.click("MKE")
        app.click("Kitap ekle")
        assertEquals(Owner.DAD, (app.forms.open!!.state as com.hesaplarimdijital.kitapbulucu.ui.add.AddFormState).fields.owner)
        app.back()
        app.addFocus++
        app.settle()
        assertEquals("Ctrl+N does the same", Owner.DAD, (app.forms.open!!.state as com.hesaplarimdijital.kitapbulucu.ui.add.AddFormState).fields.owner)
    }

    // --------------------------------------------------------------- phone

    @Test
    @Config(qualifiers = PHONE)
    fun kaydetIsAnsweredWhereItIsSeen() {
        open(width = WidthClass.Compact)
        openForm(FormRequest.Add())
        app.click("Diğer bilgiler")
        val note = compose.onAllNodes(hasSetTextAction()).onLast()
        note.performTextInput("Not")
        app.settle()
        app.click("Kaydet")
        compose.onNodeWithText("Kitap adını yazın.").assertIsDisplayed()
        app.field().assertIsFocused()

        app.field().performTextInput("Mor Salkım")
        val copies = compose.onAllNodes(hasSetTextAction())[3]
        copies.performTextClearance()
        copies.performTextInput("0")
        app.click("Diğer bilgiler")
        app.click("Kaydet")
        compose.onNodeWithText("Adet 1 ya da daha büyük bir sayı olmalı.").assertIsDisplayed()
        assertEquals(60, app.books().size)
    }

    private fun imeActions() = compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.ImeAction) }

    @Test
    @Config(qualifiers = PHONE)
    fun theKeyboardEndsTheFormOnItsLastField() {
        open(width = WidthClass.Compact)
        openForm(FormRequest.Add())
        assertEquals(listOf(ImeAction.Next, ImeAction.Next, ImeAction.Done), imeActions())
        app.click("Diğer bilgiler")
        assertEquals(List(7) { ImeAction.Next } + ImeAction.Done, imeActions())
        // Done does not save
        compose.onAllNodes(hasSetTextAction()).onLast().performSemanticsAction(SemanticsActions.OnImeAction)
        assertNotNull(app.forms.open)
        app.back()
        openForm(FormRequest.Wish(Owner.ME))
        assertEquals(List(3) { ImeAction.Next } + ImeAction.Done, imeActions())
    }

    @Test
    fun anIsbnMayHaveLetters() {
        open()
        openForm(edit())
        val isbn = compose.onAllNodes(hasSetTextAction())[6]
        isbn.performTextInput("975-08-0304-X")
        app.click("Kaydet")
        assertEquals("975-08-0304-X", app.books().first { it.title == "Kalem 001" }.isbn)
    }

    // --------------------------------------------------------------- undo and Settings

    @Test
    fun undoSaysWhatItTookBack() {
        open()
        app.undoCount++
        app.settle()
        assertTrue(app.shows("Geri alınacak bir işlem yok"))
        compose.runOnUiThread { app.store.submit(Change.Remove(Owner.ME, kalem1), "“Kalem 001” silindi") }
        app.settle()
        assertEquals(59, app.books().size)
        app.undoCount++
        app.settle()
        assertEquals(60, app.books().size)
        assertTrue(app.shows("Geri alındı: “Kalem 001” silindi"))
    }

    @Test
    fun theShortcutListIsScrolledTo() {
        open(Routes.SETTINGS)
        assertFalse(app.shows("Tabloda"))
        app.shortcutsFocus++
        app.settle()
        compose.onNodeWithText("Tabloda").assertIsDisplayed()
        // coming back later starts where any other visit does
        app.go(Routes.LIBRARY)
        app.shown = false
        app.settle()
        app.shown = true
        app.settle()
        app.go(Routes.SETTINGS)
        assertFalse(app.shows("Tabloda"))
    }

    @Test
    @Config(qualifiers = PHONE)
    fun thePhoneHasNoShortcutList() {
        open(Routes.SETTINGS, WidthClass.Compact)
        repeat(12) {
            compose.onAllNodes(hasScrollToNodeAction()).onFirst().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 2_000f) }
            app.settle()
        }
        assertFalse(app.shows("Tabloda"))
        assertFalse(app.shows("Ctrl+N"))
    }

    /** The toast has gone and the phone has no Ctrl+Z: Settings names the step and takes it back. */
    @Test
    @Config(qualifiers = PHONE)
    fun settingsTakesBackTheLastChange() {
        open(Routes.SETTINGS, WidthClass.Compact)
        val list = compose.onAllNodes(hasScrollToNodeAction()).onFirst()
        list.performScrollToNode(hasText("Son işlemi geri al"))
        compose.onNodeWithText("Geri alınacak bir işlem yok.").assertExists()
        compose.onNodeWithText("Geri al").assertIsNotEnabled()
        compose.runOnUiThread { app.store.submit(Change.Remove(Owner.ME, kalem1), "“Kalem 001” silindi") }
        app.settle()
        compose.mainClock.advanceTimeBy(20_000)
        app.settle()
        // the note about the first write has come above the list
        list.performScrollToNode(hasText("“Kalem 001” silindi"))
        assertTrue("on the line, no longer as a toast", compose.onAllNodes(hasText("“Kalem 001” silindi")).fetchSemanticsNodes().size == 1)
        app.click("Geri al")
        assertEquals(60, app.books().size)
        assertTrue(app.shows("Geri alındı: “Kalem 001” silindi"))
        compose.onNodeWithText("Geri alınacak bir işlem yok.").assertExists()
    }

    @Test
    fun theQuestionSaysWhatAddingWillDo() {
        open()
        fun ask(title: String, author: String, shelf: String) {
            compose.runOnUiThread { app.forms.close() }
            app.settle()
            openForm(FormRequest.Add(title))
            app.type(author, 1)
            app.type(shelf, 2)
            app.click("Kaydet")
        }
        ask("Kalem 005", "Deniz Yalın", "")
        assertTrue(app.shows("Bu kitap zaten Barış'ın listesinde: Raf B1. Eklerseniz adedi 4 olur."))
        app.click("Vazgeç")
        ask("Kalem 005", "Deniz Yalın", "C9")
        assertTrue(app.shows("Bu kitap Barış'ın listesinde, B1 rafında da var; ayrı satır olarak eklenir."))
        app.click("Bir kopya daha ekle")
        assertEquals(listOf("B1" to 3, "C9" to 1), app.books().filter { it.title == "Kalem 005" }.map { it.shelf to it.copies })
    }

    // --------------------------------------------------------------- files

    @Test
    fun theOtherListsFileIsRefusedWithAReason() {
        open(Routes.SETTINGS)
        app.picked = Uri.parse("content://test/DAD.xlsx")
        compose.onAllNodes(hasText("Başka dosya seç") and hasClickAction())[1].performClick()
        app.settle()
        assertTrue(app.shows("Bu dosya zaten MKE'nin listesi"))
        assertTrue(app.shows("İki liste aynı dosyada olamaz. Başka bir dosya seçin."))
        app.click("Tamam")
        assertEquals("nothing changed", 60, app.books().size)
    }

    @Test
    fun aSheetThatIsGoneCanBeChosenAgainInSettings() {
        val uri = Uri.parse("content://test/ME.xlsx")
        fun file(vararg sheets: String) = XlsxWriter.write(sheets.map { BookTable(listOf(Book("$it kitabı"))).toSheetSpec(it) })
        open()
        app.documents.bytes[uri] = file("Eski", "Kitaplar")
        compose.runOnUiThread { app.store.refresh(); app.store.chooseSheet(Owner.ME, "Kitaplar") }
        app.settle()
        assertEquals(listOf("Kitaplar kitabı"), app.books().map { it.title })
        app.documents.bytes[uri] = file("Eski", "Yeni", "Daha yeni")
        compose.runOnUiThread { app.store.refresh() }
        app.settle()
        assertTrue(app.shows("Listenin hangi sayfada olduğunu yeniden seçin.", part = true))
        // the notice leads to Settings, where the sheets are
        app.click("Sayfayı seç")
        app.clickLast("Sayfayı seç")
        app.click("Yeni")
        assertEquals(listOf("Yeni kitabı"), app.books().map { it.title })
        assertFalse(app.shows("Sayfayı seç"))
    }
}
