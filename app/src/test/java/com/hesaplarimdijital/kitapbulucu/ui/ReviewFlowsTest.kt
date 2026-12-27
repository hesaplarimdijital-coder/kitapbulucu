package com.hesaplarimdijital.kitapbulucu.ui

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.Change
import desktopkit.shell.WidthClass
import desktopkit.theme.InputMode
import org.junit.After
import org.junit.Ignore
import org.junit.Assert.assertEquals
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

/**
 * Independent review of 1.5.0: the reported P1 and main-flow P2 problems, and some flows a careful
 * user would try, through the real shell with a real store on fake files.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "tr-w1280dp-h800dp-mdpi")
class ReviewFlowsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val app by lazy { ShellFixture(compose) }

    @After
    fun backToTouchMode() = app.keyboard(false)

    // ------------------------------------------------------------- helpers

    private fun count(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().size
    private fun title(n: Int) = "Kalem %03d".format(n)
    private fun mine(t: String) = app.books(Owner.ME).filter { it.title == t }
    private fun dads(t: String) = app.books(Owner.DAD).filter { it.title == t }
    private fun wishes(owner: Owner) = app.store.state(owner).wishes!!.books.map { it.title }
    private fun reread() {
        compose.runOnUiThread { app.store.refresh() }
        app.settle()
    }

    private fun rightClickRow(t: String) {
        compose.onAllNodes(hasText(t) and hasClickAction()).onFirst().performMouseInput { rightClick() }
        app.settle()
    }

    private fun tap(t: String) {
        compose.onAllNodes(hasText(t) and hasClickAction()).onFirst().performTouchInput { click() }
        app.settle()
    }

    private fun description(d: String) {
        compose.onAllNodes(hasContentDescription(d)).onFirst().performClick()
        app.settle()
    }

    // ------------------------------------------------------------- T-1 / D-5

    private fun onShelf(expected: String, other: String) {
        assertTrue("shelf with $expected, got ${app.rows("Kalem").take(6)}", app.shows(expected))
        assertTrue("not the list of shelves / other shelf: ${app.rows("Kalem").take(6)}", !app.shows(other))
    }

    @Test
    @Config(qualifiers = PHONE)
    fun t1_otherBooksOnTheShelfPhone() {
        app.open(Routes.SHELVES, WidthClass.Compact)
        app.go(Routes.LIBRARY)
        app.click("Kalem 001") // shelf B2
        app.click("Raftaki diğer kitaplar")
        onShelf("Kalem 001", "Kalem 002")
        app.go(Routes.LIBRARY)
        app.click("Kalem 002") // shelf B3
        app.click("Raftaki diğer kitaplar")
        onShelf("Kalem 002", "Kalem 001")
        // close it, then the first one again
        description("Geri")
        app.go(Routes.LIBRARY)
        app.click("Kalem 001")
        app.click("Raftaki diğer kitaplar")
        onShelf("Kalem 001", "Kalem 002")
    }

    @Test
    fun d5_otherBooksOnTheShelfDex() {
        app.open(Routes.LIBRARY)
        rightClickRow("Kalem 001")
        app.click("Raftaki diğer kitaplar")
        onShelf("Kalem 001", "Kalem 002")
        app.go(Routes.LIBRARY)
        rightClickRow("Kalem 002")
        app.click("Raftaki diğer kitaplar")
        onShelf("Kalem 002", "Kalem 001")
        app.click("Bütün raflar")
        app.go(Routes.LIBRARY)
        rightClickRow("Kalem 001")
        app.click("Raftaki diğer kitaplar")
        onShelf("Kalem 001", "Kalem 002")
    }

    // ------------------------------------------------------------- T-2

    @Test
    @Config(qualifiers = PHONE)
    fun t2_typedEditSurvivesDarkModePhone() {
        app.open(Routes.LIBRARY, WidthClass.Compact)
        app.click("Kalem 001")
        app.click("Düzenle")
        app.field().performTextClearance()
        app.field().performTextInput("Yeni Ad")
        compose.runOnUiThread {
            val config = Configuration(compose.activity.resources.configuration)
            config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
            config.fontScale = 1.3f
            compose.activity.window.decorView.dispatchConfigurationChanged(config)
        }
        app.settle()
        assertEquals("Yeni Ad", app.typed())
        app.click("Kaydet")
        assertEquals(1, mine("Yeni Ad").size)
        assertEquals(0, mine("Kalem 001").size)
    }

    // ------------------------------------------------------------- D-6, D-19

    @Test
    fun d6_waysOutOfTheAddForm() {
        app.open(Routes.LIBRARY)
        app.click("Kitap ekle")
        assertNotNull(app.forms.open)
        app.click("Kapat")
        assertNull("Kapat", app.forms.open)
        app.click("Kitap ekle")
        app.click("Kütüphane")
        assertNull("sidebar click on the same screen", app.forms.open)
        app.click("Kitap ekle")
        app.click("Raflar")
        assertNull("sidebar click on another screen", app.forms.open)
        app.go(Routes.LIBRARY)
        app.click("Kitap ekle")
        app.key(Key.Escape)
        assertNull("Esc", app.forms.open)
    }

    @Test
    @Config(qualifiers = RAIL)
    fun d19_railFormHasItsOwnTitle() {
        app.open(Routes.LIBRARY, WidthClass.Medium)
        app.click("Kitap ekle")
        assertTrue(app.shows("Kitap ekle"))
        description("Kapat")
        assertNull(app.forms.open)
    }

    // ------------------------------------------------------------- D-7 / T-3

    private fun editKeepsSearch(width: WidthClass) {
        app.open(Routes.SEARCH, width)
        app.field().performTextInput("kalem 01")
        app.settle()
        app.click("Kalem 012")
        app.click("Düzenle")
        app.click("Vazgeç")
        assertEquals("kalem 01", app.typed())
        assertTrue("opened result still open", app.shows("Düzenle"))
        app.click("Düzenle")
        app.type("!")
        app.click("Kaydet")
        assertEquals("search text after saving", "kalem 01", app.typed())
    }

    @Test fun d7_editKeepsTheSearchDex() = editKeepsSearch(WidthClass.ExtraLarge)

    @Test
    @Config(qualifiers = PHONE)
    fun d7_editKeepsTheSearchPhone() = editKeepsSearch(WidthClass.Compact)

    @Test
    fun d7_editKeepsTheListTabAndSortDex() {
        app.open(Routes.LIBRARY)
        app.click("MKE")
        app.click("Yazar")
        val before = app.rows("Defter")
        rightClickRow(before[3])
        app.click("Düzenle")
        app.click("Vazgeç")
        assertEquals(before, app.rows("Defter"))
    }

    // ------------------------------------------------------------- D-4, F2 / Del

    @Test
    fun d4_clickThenF2AndDel() {
        app.open(Routes.LIBRARY)
        app.mouse("Kalem 003")
        app.key(Key.F2)
        assertEquals("Kalem 003", app.typed())
        app.key(Key.Escape)
        app.mouse("Kalem 004")
        app.key(Key.DirectionDown)
        app.key(Key.DirectionDown)
        app.key(Key.Delete)
        assertTrue(app.shows("“Kalem 006” silinsin mi?"))
        app.click("Vazgeç")
        app.mouse("Kalem 008")
        app.key(Key.Delete)
        assertTrue(app.shows("“Kalem 008” silinsin mi?"))
        app.click("Sil")
        assertEquals(0, mine("Kalem 008").size)
    }

    // ------------------------------------------------------------- D-8

    @Test
    fun d8_delWithThreeRowsSelected() {
        app.open(Routes.LIBRARY)
        app.mouse("Kalem 002")
        app.key(Key.DirectionDown)
        app.key(Key.DirectionUp)
        compose.runOnUiThread {
            val at = android.os.SystemClock.uptimeMillis()
            for (i in 1..2) {
                compose.activity.dispatchKeyEvent(android.view.KeyEvent(at, at, android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_DOWN, 0, android.view.KeyEvent.META_SHIFT_ON or android.view.KeyEvent.META_SHIFT_LEFT_ON))
                compose.activity.dispatchKeyEvent(android.view.KeyEvent(at, at, android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_DPAD_DOWN, 0, android.view.KeyEvent.META_SHIFT_ON or android.view.KeyEvent.META_SHIFT_LEFT_ON))
            }
        }
        app.settle()
        app.key(Key.Delete)
        assertTrue(app.shows("3 kitap silinsin mi?"))
        app.click("Sil")
        assertEquals(57, app.books().size)
        compose.runOnUiThread { app.store.undo() }
        app.settle()
        reread()
        assertEquals((1..60).map(::title), app.books().map { it.title }.sorted())
        assertEquals(3, mine("Kalem 005").single().copies)
    }

    // ------------------------------------------------------------- D-10, D-22

    @Test
    fun d10_tapOnTheTabletOpensTheSheet() {
        app.open(Routes.LIBRARY, WidthClass.Expanded, InputMode.Touch)
        tap("Kalem 001")
        assertTrue(app.shows("Raftaki diğer kitaplar"))
        app.click("Düzenle")
        assertEquals("Kalem 001", app.typed())
    }

    // ------------------------------------------------------------- D-11 / T-5, D-12

    @Test
    @Config(qualifiers = PHONE)
    fun t5_aSortStartsAtTheTopPhone() {
        app.open(Routes.LIBRARY, WidthClass.Compact)
        description("Sırala")
        app.click("Rafa göre")
        val rows = app.rows("Kalem")
        assertEquals("Kalem 005", rows.first())
    }

    @Test
    fun d11_aSortStartsAtTheTopDex() {
        app.open(Routes.LIBRARY)
        app.click("Raf")
        assertEquals("Kalem 005", app.rows("Kalem").first())
        app.click("Raf")
        assertEquals("B5 first when reversed", 4, app.rows("Kalem").first().takeLast(3).toInt() % 5)
    }

    // ------------------------------------------------------------- D-13

    @Test
    fun d13_backFromAnOpenShelf() {
        app.open(Routes.SHELVES)
        app.click("B2")
        app.back()
        assertTrue("shelf list", app.shows("Yeni raf") && app.shows("B3"))
        app.click("B2")
        app.click("Kitap ekle")
        app.back()
        assertTrue("still in the shelf", app.shows("Bütün raflar"))
        app.back()
        assertTrue(!app.shows("Bütün raflar"))
    }

    // ------------------------------------------------------------- D-14, D-15

    @Test
    fun d14_fillingAShelfShowsAllHits() {
        app.open(Routes.SHELVES, WidthClass.Expanded, InputMode.Touch)
        app.click("B2")
        app.click("Kitap ekle")
        app.type("kalem")
        // 12 of the 60 stand on B2 already
        assertTrue("put-all counts every other hit", app.shows("sonucun hepsini B2 rafına koy", part = true))
        app.click("48 sonucun hepsini B2 rafına koy")
        app.click("Vazgeç")
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Kalem 060"))
        app.settle()
        assertTrue(app.shows("Kalem 060"))
    }

    // ------------------------------------------------------------- D-16, D-17, T-12

    private fun shelveFromSearch(width: WidthClass) {
        app.open(Routes.SEARCH, width)
        app.field().performTextInput("kalem 007")
        app.settle()
        app.click("Kalem 007")
        app.click("Rafa koy…")
        app.click("B5")
        app.settle()
        assertEquals("B5", mine("Kalem 007").single().shelf)
        assertEquals("kalem 007", app.typed())
    }

    @Test fun d17_shelveFromSearchDex() = shelveFromSearch(WidthClass.ExtraLarge)

    @Test
    @Config(qualifiers = PHONE)
    fun t12_shelveFromSearchPhone() = shelveFromSearch(WidthClass.Compact)

    // ------------------------------------------------------------- T-4, D-18

    @Test
    @Config(qualifiers = PHONE)
    fun t4_duplicateQuestionIsSeenOnThePhone() {
        app.open(Routes.LIBRARY, WidthClass.Compact)
        app.click("Kitap ekle")
        app.type("Kalem 001")
        app.type("Deniz Yalın", at = 1)
        app.click("Diğer bilgiler")
        app.click("Kaydet")
        compose.onAllNodes(hasText("Bir tane daha ekle") and hasClickAction()).onFirst().assertIsDisplayed()
    }

    @Test
    fun d18_theQuestionsAnswerToKeysAndGoStale() {
        app.open(Routes.LIBRARY)
        app.click("Kitap ekle")
        app.type("Kalem 001")
        app.type("Deniz Yalın", at = 1)
        app.key(Key.Enter)
        assertTrue(app.shows("Bir tane daha ekle"))
        app.key(Key.Escape)
        assertTrue(!app.shows("Bir tane daha ekle"))
        app.field().performTextClearance()
        app.type("Bambaşka")
        app.click("Kaydet")
        assertEquals(1, mine("Bambaşka").size)
        assertEquals(1, mine("Kalem 001").single().copies)
        app.type("Kalem 001")
        app.type("Deniz Yalın", at = 1)
        app.key(Key.Enter)
        app.key(Key.Enter)
        assertEquals(2, mine("Kalem 001").sumOf { it.copies })
    }

    // ------------------------------------------------------------- flows: the to-buy list

    private fun passToast() {
        compose.mainClock.advanceTimeBy(20_000)
        app.settle()
    }

    private fun addWish(t: String, author: String) {
        app.go(Routes.WISHES)
        app.clickLast("Alınacak ekle")
        app.type(t)
        app.type(author, at = 1)
        app.click("Kaydet")
    }

    private fun toBuyRoundTrip(width: WidthClass) {
        app.open(Routes.SEARCH, width)
        addWish("Mor Salkım", "Halide Edip")
        assertTrue("wish on my list", "Mor Salkım" in wishes(Owner.ME))
        assertNull(app.forms.open)
        if (width == WidthClass.Compact) {
            passToast()
            app.click("Mor Salkım")
            app.click("Aldım")
        } else {
            rightClickRow("Mor Salkım")
            app.click("Aldım…")
        }
        assertEquals("Mor Salkım", app.typed())
        app.click("Kaydet")
        reread()
        assertEquals("book in my library", 1, mine("Mor Salkım").size)
        assertTrue("wish gone", "Mor Salkım" !in wishes(Owner.ME))
        assertTrue("toast", app.shows("“Mor Salkım” alındı"))
        app.click("Geri al")
        reread()
        assertEquals("book gone again", 0, mine("Mor Salkım").size)
        assertTrue("wish back", "Mor Salkım" in wishes(Owner.ME))
        assertEquals(60, app.books().size)
        assertTrue(app.shows("Mor Salkım"))
    }

    @Test fun f_toBuyRoundTripDex() = toBuyRoundTrip(WidthClass.ExtraLarge)

    @Test
    @Config(qualifiers = PHONE)
    fun f_toBuyRoundTripPhone() = toBuyRoundTrip(WidthClass.Compact)

    @Test
    @Config(qualifiers = PHONE)
    fun f_boughtACopyIAlreadyHaveThenUndoFromSettings() {
        app.open(Routes.SEARCH, WidthClass.Compact)
        addWish("Kalem 001", "Deniz Yalın")
        passToast()
        app.click("Kalem 001")
        app.click("Aldım")
        app.click("Kaydet")
        app.click("Bir tane daha ekle")
        reread()
        assertEquals(2, mine("Kalem 001").sumOf { it.copies })
        assertTrue("Kalem 001" !in wishes(Owner.ME))
        compose.mainClock.advanceTimeBy(20_000)
        app.settle()
        app.go(Routes.SETTINGS)
        compose.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText("Son işlemi geri al"))
        app.settle()
        app.click("Geri al")
        reread()
        assertEquals(1, mine("Kalem 001").sumOf { it.copies })
        assertTrue("Kalem 001" in wishes(Owner.ME))
    }

    @Test
    @Config(qualifiers = PHONE)
    fun f_halfAWishSurvivesAnotherScreen() {
        app.open(Routes.SEARCH, WidthClass.Compact)
        app.go(Routes.WISHES)
        app.clickLast("Alınacak ekle")
        app.type("Yarım Dilek")
        // the form hides the bottom bar; the search key of a keyboard or a second Back leaves it
        app.back()
        assertTrue("asks before dropping", app.shows("Yazdıklarınız silinsin mi?"))
        app.click("Yazmaya devam et")
        assertEquals("Yarım Dilek", app.typed())
        app.go(Routes.LIBRARY)
        assertNull(app.forms.open)
        app.go(Routes.WISHES)
        app.clickLast("Alınacak ekle")
        assertEquals("Yarım Dilek", app.typed())
    }

    @Test
    fun f_halfAWishThenAnotherTitleFromSearch() {
        app.open(Routes.SEARCH)
        app.go(Routes.WISHES)
        app.clickLast("Alınacak ekle")
        app.type("Yarım Dilek")
        app.go(Routes.SEARCH)
        app.type("Bulunmayan Roman")
        app.click("Alınacaklara ekle")
        assertTrue(app.shows("Yazdıklarınız silinsin mi?"))
        app.click("Sil")
        assertEquals("Bulunmayan Roman", app.typed())
    }

    // ------------------------------------------------------------- flows: move one copy

    private fun moveOneFromSearch(width: WidthClass) {
        app.open(Routes.SEARCH, width)
        app.field().performTextInput("kalem 005")
        app.settle()
        app.click("Kalem 005")
        app.click(if (width == WidthClass.Compact) "Taşı" else "Öteki listeye taşı")
        app.click("Birini taşı (2 kalır)")
        reread()
        assertEquals(2, mine("Kalem 005").sumOf { it.copies })
        assertEquals(1, dads("Kalem 005").sumOf { it.copies })
        assertEquals("", dads("Kalem 005").single().shelf)
        assertTrue(app.shows("“Kalem 005” kitabından 1 adet taşındı"))
        app.click("Geri al")
        reread()
        assertEquals(3, mine("Kalem 005").sumOf { it.copies })
        assertEquals(0, dads("Kalem 005").size)
    }

    @Test fun f_moveOneAndUndoDex() = moveOneFromSearch(WidthClass.ExtraLarge)

    @Test
    @Config(qualifiers = PHONE)
    fun f_moveOneAndUndoPhone() = moveOneFromSearch(WidthClass.Compact)

    @Test
    fun f_editThreeCopiesAndChangeWhose() {
        app.open(Routes.LIBRARY)
        rightClickRow("Kalem 005")
        app.click("Düzenle")
        compose.onAllNodes(hasText("MKE") and hasClickAction()).onLast().performClick()
        app.settle()
        app.click("Kaydet")
        assertTrue(app.shows("Birini taşı (2 kalır)"))
        app.click("Birini taşı (2 kalır)")
        assertEquals(2, mine("Kalem 005").sumOf { it.copies })
        assertEquals(1, dads("Kalem 005").sumOf { it.copies })
        assertNull(app.forms.open)
    }

    // ------------------------------------------------------------- flows: a window that changes size

    @Test
    @Config(qualifiers = PHONE)
    fun f_formStaysWhenTheBottomSearchButtonIsNotThere() {
        app.open(Routes.LIBRARY, WidthClass.Compact)
        app.click("Kitap ekle")
        app.type("Yarım")
        description("Kapat")
        assertTrue(app.shows("Yazdıklarınız silinsin mi?"))
    }

    @Test
    fun f_addFromEmptySearchThenBack() {
        app.open(Routes.SEARCH)
        app.field().performTextInput("yok böyle kitap")
        app.settle()
        app.click("Kitap ekle")
        app.back()
        assertEquals("yok böyle kitap", app.typed())
    }

    // ------------------------------------------------------------- more

    @Test
    fun d12_shelvesSortNaturally() {
        app.open(Routes.LIBRARY)
        app.click("MKE")
        app.click("Raf")
        // five books on A1, then A2 (not A10)
        assertEquals("Defter 001", app.rows("Defter")[5])
    }

    @Test
    fun d9_typedEditAsksOnEveryCloseAndKeepsOnScreenChange() {
        app.open(Routes.LIBRARY)
        rightClickRow("Kalem 001")
        app.click("Düzenle")
        app.type("x")
        app.back()
        assertTrue(app.shows("Yazdıklarınız silinsin mi?"))
        app.click("Yazmaya devam et")
        app.click("Vazgeç")
        assertTrue(app.shows("Yazdıklarınız silinsin mi?"))
        app.click("Yazmaya devam et")
        app.click("Ayarlar")
        assertNull(app.forms.open)
        app.go(Routes.LIBRARY)
        rightClickRow("Kalem 001")
        app.click("Düzenle")
        assertTrue("the draft came back", app.shows("Yarım bıraktığınız form geri geldi; henüz kaydedilmedi."))
    }

    @Test
    @Config(qualifiers = PHONE)
    fun f_deleteOneOfThreeFromSearchAndUndo() {
        app.open(Routes.SEARCH, WidthClass.Compact)
        app.field().performTextInput("kalem 005")
        app.settle()
        app.click("Kalem 005")
        app.click("Sil")
        compose.onAllNodes(hasText("Birini sil (2 kalır)") and hasClickAction()).onFirst().performClick()
        app.settle()
        assertEquals(2, mine("Kalem 005").single().copies)
        app.click("Geri al")
        assertEquals(3, mine("Kalem 005").single().copies)
    }

    /**
     * Phone: a whole shelf is typed one book after the other. The "eklendi · Geri al" toast lies
     * over "Kaydet": the tap meant for the second book undoes the first and saves nothing.
     */
    @Ignore("R-U1: the toast covers Kaydet on the phone's forms")
    @Test
    @Config(qualifiers = PHONE)
    fun toastMustNotCoverKaydet() {
        app.open(Routes.LIBRARY, WidthClass.Compact)
        app.click("Kitap ekle")
        app.type("Birinci Kitap")
        app.click("Kaydet")
        app.type("İkinci Kitap")
        app.click("Kaydet")
        assertEquals("the first book stays", 1, mine("Birinci Kitap").size)
        assertEquals("the second is saved", 1, mine("İkinci Kitap").size)
    }

    /** The same on the edit form: the tap on "Kaydet" takes back an earlier delete instead of saving. */
    @Ignore("R-U1: the toast covers Kaydet on the phone's forms")
    @Test
    @Config(qualifiers = PHONE)
    fun toastMustNotCoverKaydetOfAnEdit() {
        app.open(Routes.LIBRARY, WidthClass.Compact)
        compose.runOnUiThread { app.store.submit(Change.Remove(Owner.ME, app.books()[0]), "“Kalem 001” silindi") }
        app.settle()
        app.click("Kalem 002")
        app.click("Düzenle")
        app.type("x")
        app.click("Kaydet")
        assertEquals("the deleted book stays deleted", 0, mine("Kalem 001").size)
        assertEquals("the edit is saved", 1, mine("Kalem 002x").size)
    }
}
