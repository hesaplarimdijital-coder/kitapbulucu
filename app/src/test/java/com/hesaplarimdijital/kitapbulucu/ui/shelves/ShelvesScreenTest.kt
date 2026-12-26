package com.hesaplarimdijital.kitapbulucu.ui.shelves

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.WindowWidth
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.AppSettings
import com.hesaplarimdijital.kitapbulucu.store.FakeDocuments
import com.hesaplarimdijital.kitapbulucu.store.FileLinks
import com.hesaplarimdijital.kitapbulucu.store.LibraryCache
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.ui.AppShell
import com.hesaplarimdijital.kitapbulucu.ui.Routes
import com.hesaplarimdijital.kitapbulucu.ui.rememberFilePicker
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppFonts
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppPalette
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import desktopkit.settings.rememberDeskPreferences
import desktopkit.shell.ShellNavigator
import desktopkit.shell.WidthClass
import desktopkit.theme.DeskTheme
import desktopkit.theme.DesktopKitTheme
import desktopkit.theme.InputMode
import desktopkit.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

private const val PHONE = "tr-w411dp-h891dp-hdpi"
private const val DEX = "tr-w1920dp-h1080dp-mdpi"
private const val TABLET = "tr-w1280dp-h720dp-mdpi"

/** The Shelves screen in the app's shell: opening a shelf from the library, Back, adding books, the row menu. */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShelvesScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var store: LibraryStore
    private lateinit var navigator: ShellNavigator

    /** My list: two books on R5, one on R6, forty one-book shelves, seventy "Kalem" books on DEPO; all shelved. */
    private val mine: List<Book> =
        listOf(Book("Aa Beşinci", "Ece Er", "R5"), Book("Ab Altıncı", "Ece Er", "R6"), Book("Ac Komşu", "Ece Er", "R5")) +
            (1..40).map { Book("Sıra %02d".format(it), "Ece Er", "S%02d".format(it)) } +
            (1..70).map { Book("Kalem %03d".format(it), "Deniz Yalın", "DEPO") } +
            Book("Vitrindeki Kitap", "Ece Er", "VITRIN")

    private fun shell(
        route: String,
        width: WidthClass,
        input: InputMode = if (width == WidthClass.Compact) InputMode.Touch else InputMode.Pointer,
        shelf: ShelfTarget? = null,
        query: String? = null,
    ) {
        val documents = FakeDocuments()
        val dad = Uri.parse("content://test/Babam.xlsx")
        val me = Uri.parse("content://test/Benim.xlsx")
        documents.bytes[dad] = XlsxWriter.write(listOf(BookTable(listOf(Book("Defter", "Nur Akın", "A1"))).toSheetSpec("Babam")))
        documents.bytes[me] = XlsxWriter.write(listOf(BookTable(mine).toSheetSpec("Benim")))
        val links = FileLinks(context.getSharedPreferences("shelves-links", Context.MODE_PRIVATE))
        links.set(Owner.DAD, dad, "Babam.xlsx")
        links.set(Owner.ME, me, "Benim.xlsx")
        store = LibraryStore(links, documents, LibraryCache(folder.root), CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).also { it.start() }
        store.shelfCatalog.add(Owner.ME, "BOŞ", "Boş raf")
        val settings = AppSettings(context.getSharedPreferences("shelves-app", Context.MODE_PRIVATE)).also { it.updateMe(Owner.ME) }
        compose.runOnUiThread { compose.activity.actionBar?.hide() }
        compose.setContent {
            DesktopKitTheme(themeMode = ThemeMode.Light, accent = AppPalette.Bordo, inputMode = input, fonts = AppFonts.desk, colors = { AppPalette.warm(it, AppPalette.Bordo) }) {
                WindowWidth {
                    Box(Modifier.fillMaxSize().background(DeskTheme.colors.background)) {
                        val prefs = rememberDeskPreferences(accents = AppPalette.accents)
                        val controller = rememberNavController()
                        navigator = remember { ShellNavigator(controller) }
                        LaunchedEffect(Unit) { if (route != Routes.SEARCH) navigator.navigate(route) }
                        AppShell(prefs, width, controller, store, settings, rememberFilePicker(store), initialShelf = shelf, initialShelfQuery = query)
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun go(route: String) {
        compose.runOnUiThread { navigator.navigate(route) }
        compose.waitForIdle()
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun click(label: String) {
        compose.onNode(hasText(label) and hasClickAction()).performClick()
        compose.waitForIdle()
    }

    private fun rightClick(label: String) {
        compose.onNode(hasText(label) and hasClickAction()).performMouseInput { rightClick() }
        compose.waitForIdle()
    }

    private fun count(part: String) = compose.onAllNodesWithText(part, substring = true).fetchSemanticsNodes().size
    private fun shown(text: String) = compose.onNodeWithText(text).assertIsDisplayed()
    private fun absent(text: String) = assertEquals("“$text” should not be on screen", 0, count(text))

    /** Scrolls the list that holds it until [text] is composed; lists that are not lazy lists show it already. */
    private fun scrollTo(text: String) {
        val lists = compose.onAllNodes(hasScrollToNodeAction())
        for (i in 0 until lists.fetchSemanticsNodes().size) {
            if (runCatching { lists[i].performScrollToNode(hasText(text)) }.isSuccess) break
        }
        compose.waitForIdle()
    }

    private fun openViaLibrary(title: String, phone: Boolean) {
        go(Routes.LIBRARY)
        if (phone) click(title) else rightClick(title)
        click("Raftaki diğer kitaplar")
    }

    private fun onShelfR5() {
        shown("Aa Beşinci")
        shown("Ac Komşu")
        absent("Ab Altıncı")
    }

    private fun onShelfR6() {
        shown("Ab Altıncı")
        absent("Aa Beşinci")
    }

    // ---------------------------------------------------------------- "Raftaki diğer kitaplar"

    private fun jumpAfterShelvesVisited(width: WidthClass) {
        shell(Routes.SHELVES, width)
        openViaLibrary("Aa Beşinci", width == WidthClass.Compact)
        onShelfR5()
    }

    private fun jumpTwice(width: WidthClass) {
        val phone = width == WidthClass.Compact
        shell(Routes.LIBRARY, width)
        openViaLibrary("Aa Beşinci", phone)
        onShelfR5()
        openViaLibrary("Ab Altıncı", phone)
        onShelfR6()
    }

    @Test @Config(qualifiers = PHONE)
    fun phoneOpensTheShelfAfterTheShelvesTabWasVisited() = jumpAfterShelvesVisited(WidthClass.Compact)

    @Test @Config(qualifiers = DEX)
    fun wideOpensTheShelfAfterTheShelvesTabWasVisited() = jumpAfterShelvesVisited(WidthClass.ExtraLarge)

    @Test @Config(qualifiers = PHONE)
    fun phoneOpensTheShelfOfTheSecondBook() = jumpTwice(WidthClass.Compact)

    @Test @Config(qualifiers = DEX)
    fun wideOpensTheShelfOfTheSecondBook() = jumpTwice(WidthClass.ExtraLarge)

    @Test @Config(qualifiers = DEX)
    fun aFollowedRequestIsNotFollowedAgain() {
        shell(Routes.LIBRARY, WidthClass.ExtraLarge)
        openViaLibrary("Aa Beşinci", phone = false)
        click("Bütün raflar")
        go(Routes.LIBRARY)
        go(Routes.SHELVES)
        absent("Bütün raflar")
        absent("Aa Beşinci")
    }

    // ---------------------------------------------------------------- Back and the list's place

    @Test @Config(qualifiers = DEX)
    fun wideBackEndsAddingThenClosesTheShelf() {
        shell(Routes.SHELVES, WidthClass.ExtraLarge)
        click("R5")
        click("Kitap ekle")
        shown("Bu rafa konacak kitabı arayın")
        back()
        absent("Bu rafa konacak kitabı arayın")
        shown("Aa Beşinci")
        back()
        // the shelf list, not the search screen
        shown("Yeni raf")
        absent("Bütün raflar")
    }

    @Test @Config(qualifiers = DEX)
    fun wideShelfListKeepsItsPlace() {
        shell(Routes.SHELVES, WidthClass.ExtraLarge)
        scrollTo("S38")
        click("S38")
        click("Bütün raflar")
        shown("S38")
        click("S38")
        back()
        shown("S38")
    }

    // ---------------------------------------------------------------- adding books

    private val vitrin get() = ShelfTarget(Owner.ME, "VITRIN")

    private fun onVitrin() = store.state(Owner.ME).table!!.books.count { it.shelf == "VITRIN" }

    private fun everyResultIsReachableAndPutAllTakesAll(width: WidthClass) {
        shell(Routes.SHELVES, width, shelf = vitrin, query = "kalem")
        val all = "70 sonucun hepsini VITRIN rafına koy"
        shown(all)
        scrollTo("Kalem 070")
        shown("Kalem 070")
        click(all)
        shown("70 kitap VITRIN rafına konsun mu?")
        click("Rafa koy")
        assertEquals(71, onVitrin())
    }

    @Test @Config(qualifiers = DEX)
    fun widePutAllTakesEveryResult() = everyResultIsReachableAndPutAllTakesAll(WidthClass.ExtraLarge)

    @Test @Config(qualifiers = PHONE)
    fun phonePutAllTakesEveryResult() = everyResultIsReachableAndPutAllTakesAll(WidthClass.Compact)

    private fun shelfTableStaysInView(input: InputMode) {
        shell(Routes.SHELVES, WidthClass.Expanded, input, shelf = vitrin, query = "kalem")
        shown("Vitrindeki Kitap")
        shown("70 sonucun hepsini VITRIN rafına koy")
        shown("Kalem 001")
        shown("Kalem 002")
    }

    @Test @Config(qualifiers = TABLET)
    fun tabletShelfTableStaysInViewByTouch() = shelfTableStaysInView(InputMode.Touch)

    @Test @Config(qualifiers = TABLET)
    fun tabletShelfTableStaysInViewWithAMouse() = shelfTableStaysInView(InputMode.Pointer)

    @Test @Config(qualifiers = DEX)
    fun arrowKeysReachResultsBeyondTheFirstScreen() {
        shell(Routes.SHELVES, WidthClass.ExtraLarge, shelf = vitrin, query = "kalem")
        val field = compose.onNode(hasSetTextAction())
        repeat(29) { field.performKeyInput { pressKey(Key.DirectionDown) } }
        compose.waitForIdle()
        shown("Kalem 030")
        repeat(29) { field.performKeyInput { pressKey(Key.DirectionUp) } }
        compose.waitForIdle()
        shown("Kalem 001")
        repeat(14) { field.performKeyInput { pressKey(Key.DirectionDown) } }
        field.performKeyInput { pressKey(Key.Enter) }
        compose.waitForIdle()
        // it stands on DEPO, so the move is asked first
        shown("DEPO rafından VITRIN rafına taşınsın mı?")
        click("Taşı")
        assertEquals("VITRIN", store.state(Owner.ME).table!!.books.first { it.title == "Kalem 015" }.shelf)
    }

    // ---------------------------------------------------------------- subtitle

    @Test @Config(qualifiers = DEX)
    fun wideSaysNothingWhenEveryBookHasAShelf() {
        shell(Routes.SHELVES, WidthClass.ExtraLarge)
        absent("rafı yazılmamış")
    }

    @Test @Config(qualifiers = PHONE)
    fun phoneSaysNothingWhenEveryBookHasAShelf() {
        shell(Routes.SHELVES, WidthClass.Compact)
        absent("rafı yazılmamış")
    }

    // ---------------------------------------------------------------- the row menu and deleting

    @Test @Config(qualifiers = DEX)
    fun rightClickOnAShelfOpensItsMenu() {
        shell(Routes.SHELVES, WidthClass.ExtraLarge)
        rightClick("R5")
        shown("Aç")
        shown("Adını değiştir")
        compose.onNodeWithText("Rafı sil (raf boş değil)").assertIsDisplayed().assertIsNotEnabled()
        click("Aç")
        onShelfR5()
    }

    @Test @Config(qualifiers = DEX)
    fun rowMenuRenamesAndDeletes() {
        shell(Routes.SHELVES, WidthClass.ExtraLarge)
        rightClick("R6")
        click("Adını değiştir")
        shown("R6 rafının adını değiştir")
        click("Vazgeç")
        scrollTo("BOŞ")
        rightClick("BOŞ")
        compose.onNodeWithText("Rafı sil").assertIsEnabled().performClick()
        compose.waitForIdle()
        shown("BOŞ rafı silinsin mi?")
        click("Sil")
        assertTrue(store.shelfCatalog.entries.value[Owner.ME].orEmpty().none { it.code == "BOŞ" })
    }

    /** No sentence on the shelf's page: "Rafı sil" says why when it is asked for, and nothing is deleted. */
    private fun assertExplains(tapDelete: () -> Unit, close: () -> Unit) {
        absent("Yalnızca boş raf silinir")
        tapDelete()
        compose.waitForIdle()
        shown("Bu raf boş değil")
        shown("Yalnızca boş raf silinir. Önce kitaplarını başka bir rafa koyun.")
        absent("silinsin mi?")
        close()
        compose.waitForIdle()
        absent("Bu raf boş değil")
        onShelfR5()
    }

    /** The system Back as the open dialog's window gets it. */
    private fun backInDialog() {
        compose.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
    }

    /** Esc as a keyboard sends it to the dialog's window. */
    private fun escapeInDialog() {
        compose.runOnUiThread {
            val dialog = ShadowDialog.getLatestDialog()
            dialog.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_ESCAPE))
            dialog.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_ESCAPE))
        }
    }

    private val r5 get() = ShelfTarget(Owner.ME, "R5")

    @Test @Config(qualifiers = DEX)
    fun openShelfWithBooksSaysWhyItCannotBeDeleted() {
        shell(Routes.SHELVES, WidthClass.ExtraLarge, shelf = r5)
        val delete = compose.onNodeWithText("Rafı sil").assertIsDisplayed().assertIsEnabled()
        assertExplains({ delete.performClick() }) { click("Tamam") }
        assertExplains({ delete.performClick() }) { backInDialog() }
        assertExplains({ delete.performClick() }) { escapeInDialog() }
    }

    @Test @Config(qualifiers = PHONE)
    fun phoneOpenShelfWithBooksSaysWhyItCannotBeDeleted() {
        shell(Routes.SHELVES, WidthClass.Compact, shelf = r5)
        val delete = compose.onNodeWithContentDescription("Rafı sil").assertIsDisplayed().assertIsEnabled()
        assertExplains({ delete.performClick() }) { click("Tamam") }
        assertExplains({ delete.performClick() }) { backInDialog() }
    }
}
