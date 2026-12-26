package com.hesaplarimdijital.kitapbulucu.ui.wishes

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hesaplarimdijital.kitapbulucu.WindowWidth
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.store.WishesBlocked
import com.hesaplarimdijital.kitapbulucu.ui.AppShell
import com.hesaplarimdijital.kitapbulucu.ui.Routes
import com.hesaplarimdijital.kitapbulucu.ui.rememberFilePicker
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppFonts
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppPalette
import desktopkit.components.ColumnWidth
import desktopkit.components.TableColumn
import desktopkit.settings.rememberDeskPreferences
import desktopkit.shell.ShellNavigator
import desktopkit.shell.WidthClass
import desktopkit.theme.DeskTheme
import desktopkit.theme.DesktopKitTheme
import desktopkit.theme.InputMode
import desktopkit.theme.ThemeMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Alınacaklar page inside the app's shell: adding, refusing a duplicate, "Aldım", deleting, the keys. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "tr-w1280dp-h800dp-mdpi")
class WishesFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private var addFocus by mutableIntStateOf(0)
    private var wishFocus by mutableIntStateOf(0)
    private lateinit var nav: NavHostController

    private fun open(store: LibraryStore, route: String = Routes.WISHES, search: String = "", phone: Boolean = false, touch: Boolean = phone) {
        val settings = WishFixtures.settings(context, "wishes-flow")
        compose.runOnUiThread { compose.activity.actionBar?.hide() }
        compose.setContent {
            DesktopKitTheme(themeMode = ThemeMode.Light, accent = AppPalette.Bordo, inputMode = if (touch) InputMode.Touch else InputMode.Pointer, fonts = AppFonts.desk, colors = { AppPalette.warm(it, AppPalette.Bordo) }) { WindowWidth {
                Box(Modifier.fillMaxSize().background(DeskTheme.colors.background)) {
                    val prefs = rememberDeskPreferences(accents = AppPalette.accents)
                    nav = rememberNavController()
                    AppShell(
                        prefs, if (phone) WidthClass.Compact else WidthClass.ExtraLarge, nav, store, settings, rememberFilePicker(store),
                        initialSearch = search, addFocus = addFocus, wishFocus = wishFocus,
                    )
                }
            } }
        }
        compose.waitForIdle()
        if (route != Routes.SEARCH) compose.runOnUiThread { ShellNavigator(nav).navigate(route) }
        compose.waitForIdle()
    }

    /** The touch mode outlives a test: left off, no field of the next tests would open with the cursor. */
    @After
    fun backToTouchMode() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    private fun store(name: String) = WishFixtures.store(context, "wishes-flow-$name")
    private fun wishes(store: LibraryStore, owner: Owner = Owner.ME) = store.state(owner).wishes!!.books.map { it.title }
    private fun library(store: LibraryStore, owner: Owner = Owner.ME) = store.state(owner).table!!.books
    private fun shown(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    /** The title field: the first text field of the open form. */
    private fun titleField(): SemanticsNodeInteraction = compose.onAllNodes(hasSetTextAction()).onFirst()
    private fun typed(node: SemanticsNodeInteraction) = node.fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
    private fun field(tag: String) = compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(tag)))

    /** A button of the page (not the menu bar's or a title of the same words). */
    private fun button(text: String) = compose.onAllNodes(hasText(text) and hasClickAction()).onFirst()
    private fun row(title: String) = compose.onAllNodes(hasText(title) and hasClickAction()).onFirst()

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    @Test
    fun aWishAddedOnTheFormIsOnTheList() {
        val store = store("add")
        open(store)
        button("Alınacak ekle").performClick()
        settle()
        titleField().performTextInput("Mor Salkım")
        field("field-author").performTextInput("Nur Akın")
        button("Kaydet").performClick()
        settle()
        assertTrue(wishes(store).toString(), "Mor Salkım" in wishes(store))
        assertEquals("the library is not touched", 2, library(store).size)
        assertTrue("the form closed and the list shows it", shown("Yağmurdan Sonra") && shown("Mor Salkım"))
        compose.runOnUiThread { store.undo() }
        assertTrue("Mor Salkım" !in wishes(store))
    }

    @Test
    fun aBookAlreadyOnTheListIsRefused() {
        val store = store("twice")
        open(store)
        button("Alınacak ekle").performClick()
        settle()
        titleField().performTextInput("zeytin defteri")
        field("field-author").performTextInput("LEYLA UMUT")
        settle()
        compose.onNodeWithText("Bu kitap Barış'ın alınacaklar listesinde zaten var.").assertExists()
        button("Kaydet").assertIsNotEnabled()
        titleField().performKeyInput { pressKey(Key.Enter) }
        settle()
        assertEquals(WishFixtures.myWishes.size, wishes(store).size)
        assertEquals("the form is still open", "zeytin defteri", typed(titleField()))
    }

    @Test
    fun theFormSaysWhoHasTheBook() {
        open(store("owned"))
        button("Alınacak ekle").performClick()
        settle()
        titleField().performTextInput("Rüzgârlı Kasaba")
        compose.waitUntil(5_000) { shown("Bu kitap MKE'nin kütüphanesinde var (Raf A1).") }
    }

    @Test
    fun boughtOpensTheFilledBookFormAndMovesTheBook() {
        val store = store("bought")
        open(store)
        openMenu("Yağmurdan Sonra")
        button("Aldım…").performClick()
        settle()
        assertEquals("Yağmurdan Sonra", typed(titleField()))
        assertEquals("Deniz Yalın", typed(field("field-author")))
        assertEquals("Can Yayınları", typed(field("field-publisher")))
        assertTrue("nothing has changed yet", "Yağmurdan Sonra" in wishes(store))
        button("Kaydet").performClick()
        settle()
        assertTrue("Yağmurdan Sonra" !in wishes(store))
        val book = library(store).single { it.title == "Yağmurdan Sonra" }
        assertEquals(listOf("Deniz Yalın", "Can Yayınları", "Ece önerdi"), listOf(book.author, book.publisher, book.note))
        assertTrue("back on the list", shown("Zeytin Defteri"))
        // one step: one undo puts both back
        compose.runOnUiThread { store.undo() }
        assertTrue("Yağmurdan Sonra" in wishes(store))
        assertTrue(library(store).none { it.title == "Yağmurdan Sonra" })
    }

    @Test
    fun cancellingBoughtChangesNothing() {
        val store = store("cancel")
        open(store)
        openMenu("Zeytin Defteri")
        button("Aldım…").performClick()
        settle()
        button("Vazgeç").performClick()
        settle()
        assertTrue("Zeytin Defteri" in wishes(store))
        assertEquals(2, library(store).size)
    }

    /** A click marks the row, the Menu key opens its menu. */
    private fun openMenu(title: String) {
        row(title).performClick()
        compose.waitForIdle()
        compose.onRoot().performKeyInput { pressKey(Key.Menu) }
        settle()
        assertTrue("the row's menu is open", shown("Aldım…"))
    }

    @Test
    fun enterAndF2EditAndDelDeletesTheRowWithTheFocus() {
        val store = store("keys")
        open(store)
        // A–Z in Turkish: Çatıdaki, Hâlâ, Ilgın, İstasyon, Yağmurdan, Zeytin
        row("Hâlâ Bekleyen Mektup").performClick()
        compose.waitForIdle()
        compose.onRoot().performKeyInput { pressKey(Key.F2) }
        settle()
        assertEquals("Hâlâ Bekleyen Mektup", typed(titleField()))
        button("Vazgeç").performClick()
        settle()

        row("Hâlâ Bekleyen Mektup").performClick()
        compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        settle()
        compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        settle()
        compose.onRoot().performKeyInput { pressKey(Key.Delete) }
        settle()
        assertEquals("the row the arrows went to, not the one clicked", WishFixtures.myWishes.map { it.title } - "İstasyon", wishes(store))

        row("Zeytin Defteri").performClick()
        compose.onRoot().performKeyInput { pressKey(Key.Enter) }
        settle()
        assertEquals("Zeytin Defteri", typed(titleField()))
    }

    /** Tab puts the kit's own focus ring on a row; Enter and Del act on that row. */
    @Test
    fun aRowReachedWithTabTakesTheKeys() {
        // a keyboard is in use: rows take the focus only then
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val store = store("tab")
        open(store)
        val ringed = compose.onAllNodes(hasClickAction() and isFocused())
        val first = "Çatıdaki Rasathane"
        repeat(40) {
            if (ringed.fetchSemanticsNodes().none { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == first } }) {
                compose.onRoot().performKeyInput { pressKey(Key.Tab) }
                compose.waitForIdle()
            }
        }
        assertTrue("Tab reached the first row", ringed.fetchSemanticsNodes().isNotEmpty())
        compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        settle()
        compose.onRoot().performKeyInput { pressKey(Key.Delete) }
        settle()
        assertEquals("the second row", WishFixtures.myWishes.map { it.title } - "Hâlâ Bekleyen Mektup", wishes(store))
    }

    @Test
    fun aTapOnATabletOpensTheWish() {
        open(store("tablet"), touch = true)
        row("Zeytin Defteri").performClick()
        settle()
        assertTrue(shown("Aldım") && shown("Kopyala"))
    }

    @Test
    fun emptyCellsSortLastBothWays() {
        fun row(position: Int, title: String) = WishRow(Owner.ME, position, Book(title), emptyList())
        val rows = listOf(row(0, "Çınar"), row(1, ""), row(2, "Dere"), row(3, "Cam"), row(4, "Iğde"), row(5, "İncir"))
        val column = TableColumn<WishRow>("Kitap Adı", ColumnWidth.Weight(1f)) { it.wish.title }
        assertEquals(listOf("Cam", "Çınar", "Dere", "Iğde", "İncir", ""), sortWishes(rows, column, ascending = true).map { it.wish.title })
        assertEquals(listOf("İncir", "Iğde", "Dere", "Çınar", "Cam", ""), sortWishes(rows, column, ascending = false).map { it.wish.title })
    }

    @Test
    fun deletingFromTheOtherPersonsListAsksFirst() {
        val store = store("other")
        open(store)
        button("MKE").performClick()
        settle()
        row("Eski Harita").performClick()
        compose.onRoot().performKeyInput { pressKey(Key.Delete) }
        settle()
        compose.onNodeWithText("“Eski Harita” alınacaklardan çıkarılsın mı?").assertExists()
        assertTrue("Eski Harita" in wishes(store, Owner.DAD))
        button("Sil").performClick()
        settle()
        assertTrue("Eski Harita" !in wishes(store, Owner.DAD))
        assertTrue("still MKE's list", shown("Mavi Defter"))
    }

    @Test
    fun ctrlNAddsAWishHereAndABookElsewhere() {
        open(store("ctrln"))
        button("MKE").performClick()
        addFocus++
        settle()
        assertTrue(shown("Yayınevi") && !shown("Raf"))
        titleField().performTextInput("Mor Salkım")
        button("Kaydet").performClick()
        settle()
        compose.onNodeWithText("MKE'nin alınacaklar listesi değişecek; o liste öteki kişinin. Kaydedilsin mi?").assertExists()
        compose.runOnUiThread { ShellNavigator(nav).navigate(Routes.LIBRARY) }
        settle()
        addFocus++
        settle()
        assertTrue("the book form has a shelf", shown("Raf"))
    }

    @Test
    fun ctrlShiftNAddsAWishFromAnyScreen() {
        val store = store("ctrlshiftn")
        open(store, Routes.LIBRARY)
        wishFocus++
        settle()
        titleField().performTextInput("Mor Salkım")
        titleField().performKeyInput { pressKey(Key.Enter) }
        settle()
        assertTrue("Mor Salkım" in wishes(store))
    }

    @Test
    fun aSearchThatFindsNothingOffersTheToBuyList() {
        val store = store("search")
        open(store, Routes.SEARCH, search = "kürk mantolu kaplan")
        compose.waitUntil(5_000) { shown("Alınacaklara ekle") }
        button("Alınacaklara ekle").performClick()
        settle()
        assertEquals("kürk mantolu kaplan", typed(titleField()))
        button("Kaydet").performClick()
        settle()
        assertTrue("kürk mantolu kaplan" in wishes(store))
    }

    @Test
    fun aListInACsvFileCannotBeChanged() {
        val store = WishFixtures.store(context, "wishes-flow-csv", myFile = "Benim.csv" to "Kitap Adı;Yazar;Raf\nMavi Defter;Nur Akın;3C\n".toByteArray())
        assertEquals(WishesBlocked.NOT_XLSX, store.state(Owner.ME).wishesBlocked)
        open(store)
        compose.onNodeWithText("Bu liste şu an değiştirilemiyor").assertExists()
        button("Alınacak ekle").assertIsNotEnabled()
        wishFocus++
        settle()
        titleField().performTextInput("Mor Salkım")
        titleField().performKeyInput { pressKey(Key.Enter) }
        settle()
        assertEquals("the form stays open", "Mor Salkım", typed(titleField()))
        button("Kaydet").assertIsNotEnabled()
    }

    /** A sheet the app cannot write back: its wishes are shown, nothing about them can be changed. */
    @Test
    fun aLockedSheetIsShownButNotChanged() {
        val store = WishFixtures.store(context, "wishes-flow-locked", myFile = "Benim.xlsx" to WishFixtures.lockedWorkbook())
        assertEquals(WishesBlocked.UNREADABLE_SHEET, store.state(Owner.ME).wishesBlocked)
        open(store)
        compose.onNodeWithText("Bu liste şu an değiştirilemiyor").assertExists()
        button("Alınacak ekle").assertIsNotEnabled()
        row("İstasyon").performClick()
        compose.onRoot().performKeyInput { pressKey(Key.Delete) }
        compose.onRoot().performKeyInput { pressKey(Key.F2) }
        settle()
        assertEquals(listOf("İstasyon"), wishes(store))
        assertTrue("no form opened", compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty())
    }

    @Test @Config(qualifiers = "tr-w411dp-h891dp-hdpi")
    fun onThePhoneATapOpensTheWishAndBoughtMovesIt() {
        val store = store("phone")
        open(store, phone = true)
        row("Zeytin Defteri").performClick()
        settle()
        button("Aldım").performClick()
        settle()
        assertEquals("Zeytin Defteri", typed(titleField()))
        button("Kaydet").performClick()
        settle()
        assertTrue("Zeytin Defteri" !in wishes(store))
        assertTrue(library(store).any { it.title == "Zeytin Defteri" })
    }
}
