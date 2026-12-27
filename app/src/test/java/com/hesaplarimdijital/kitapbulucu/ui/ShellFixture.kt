package com.hesaplarimdijital.kitapbulucu.ui

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.app.ActivityOptionsCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import com.hesaplarimdijital.kitapbulucu.WindowWidth
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.model.Wishes
import com.hesaplarimdijital.kitapbulucu.store.AppSettings
import com.hesaplarimdijital.kitapbulucu.store.FakeDocuments
import com.hesaplarimdijital.kitapbulucu.store.FileLinks
import com.hesaplarimdijital.kitapbulucu.store.LibraryCache
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.ui.importing.PickedFile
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
import java.io.File

/** The app's shell on two made-up lists ("Defter …" is MKE's, "Kalem …" is mine) with the counters MainActivity gives it. */
@OptIn(ExperimentalTestApi::class)
class ShellFixture(private val compose: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>) {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    lateinit var store: LibraryStore
        private set
    private lateinit var nav: NavHostController
    val documents = FakeDocuments()
    val forms = FormHost()

    /** What the system's file picker answers with. */
    var picked: Uri? = null
    private val pickers = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                dispatchResult(requestCode, android.app.Activity.RESULT_OK, android.content.Intent().setData(picked))
            }
        }
    }
    var addFocus by mutableIntStateOf(0)
    var wishFocus by mutableIntStateOf(0)
    var mergeFocus by mutableIntStateOf(0)
    var undoCount by mutableIntStateOf(0)
    var shortcutsFocus by mutableIntStateOf(0)

    /** False while setup or column mapping covers the app: the shell is not composed at all then. */
    var shown by mutableStateOf(true)

    /** [onlyMine]: no file is chosen for MKE's list. */
    fun open(
        route: String = Routes.LIBRARY,
        width: WidthClass = WidthClass.ExtraLarge,
        input: InputMode = if (width == WidthClass.Compact) InputMode.Touch else InputMode.Pointer,
        form: FormRequest? = null,
        merge: PickedFile? = null,
        theme: ThemeMode = ThemeMode.Light,
        onlyMine: Boolean = false,
        me: Owner = Owner.ME,
    ) {
        val links = FileLinks(context.getSharedPreferences("shell-links", Context.MODE_PRIVATE))
        val dad = (1..60).map { Book("Defter %03d".format(it), "Yazar %03d".format((it * 37) % 100), "A" + (it % 12 + 1)) }
        val mine = (1..60).map { Book("Kalem %03d".format(it), "Deniz Yalın", "B" + (it % 5 + 1), copies = if (it == 5) 3 else 1) }
        for ((owner, books) in mapOf(Owner.DAD to dad, Owner.ME to mine)) {
            if (onlyMine && owner == Owner.DAD) continue
            val uri = Uri.parse("content://test/${owner.name}.xlsx")
            val wishes = BookTable(listOf(Book("Zeytin Defteri", "Leyla Umut")))
            documents.bytes[uri] = XlsxWriter.write(listOfNotNull(BookTable(books).toSheetSpec(owner.label), Wishes.toSheetSpec(wishes, Wishes.SHEET_NAME)))
            links.set(owner, uri, "${owner.name}.xlsx")
        }
        store = LibraryStore(links, documents, LibraryCache(File(context.cacheDir, "shell-library")), CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).also { it.start() }
        val settings = AppSettings(context.getSharedPreferences("shell-app", Context.MODE_PRIVATE)).also { it.updateMe(me) }
        compose.runOnUiThread { compose.activity.actionBar?.hide() }
        compose.setContent {
            DesktopKitTheme(themeMode = theme, accent = AppPalette.Bordo, inputMode = input, fonts = AppFonts.desk, colors = { AppPalette.warm(it, AppPalette.Bordo) }) { WindowWidth {
                Box(Modifier.fillMaxSize().background(DeskTheme.colors.background)) {
                    val prefs = rememberDeskPreferences(accents = AppPalette.accents)
                    nav = rememberNavController()
                    if (shown) CompositionLocalProvider(LocalActivityResultRegistryOwner provides pickers) {
                        AppShell(
                            prefs, width, nav, store, settings, rememberFilePicker(store),
                            onShortcut = { if (it == AppShortcuts.UNDO) undoCount++ },
                            addFocus = addFocus, wishFocus = wishFocus, mergeFocus = mergeFocus, undoCount = undoCount, shortcutsFocus = shortcutsFocus,
                            forms = forms, initialForm = form, importPreview = merge?.let { it to Owner.ME },
                        )
                    }
                }
            } }
        }
        settle()
        // the shell's graph is there now
        if (route != Routes.SEARCH) go(route)
    }

    fun go(route: String) {
        compose.runOnUiThread { ShellNavigator(nav).navigate(route) }
        settle()
    }

    fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    fun books(owner: Owner = Owner.ME): List<Book> = store.state(owner).table!!.books

    fun shows(text: String, part: Boolean = false): Boolean = compose.onAllNodes(hasText(text, substring = part)).fetchSemanticsNodes().isNotEmpty()

    /** The titles of [prefix] on screen, from the top. */
    fun rows(prefix: String): List<String> = compose.onAllNodes(hasText(prefix, substring = true) and hasClickAction()).fetchSemanticsNodes()
        .filter { it.boundsInRoot.height > 5 }.sortedBy { it.boundsInRoot.top }
        .mapNotNull { node -> node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text?.takeIf { it.startsWith(prefix) } }

    /** The first text field: a form's title, or the search. */
    fun field(): SemanticsNodeInteraction = compose.onAllNodes(hasSetTextAction()).onFirst()
    fun typed(): String = field().fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

    /** Types into the text field number [at] on the screen. */
    fun type(text: String, at: Int = 0) {
        compose.onAllNodes(hasSetTextAction())[at].performTextInput(text)
        settle()
    }

    fun click(text: String) {
        compose.onAllNodes(hasText(text) and hasClickAction()).onFirst().performClick()
        settle()
    }

    /** A mouse click, which gives a table the keys. */
    fun mouse(text: String) {
        compose.onAllNodes(hasText(text) and hasClickAction()).onFirst().performMouseInput { click() }
        settle()
    }

    /** The last one: a page's button rather than the sidebar's or the menu bar's entry of the same name. */
    fun clickLast(text: String) {
        compose.onAllNodes(hasText(text) and hasClickAction()).onLast().performClick()
        settle()
    }

    /** A key as the thing with the focus gets it, in whichever window that is. A keyboard is in use from then on: buttons can hold the focus. */
    fun key(key: Key) {
        keyboard(true)
        if (compose.onAllNodes(isFocused()).fetchSemanticsNodes().isNotEmpty()) {
            compose.onAllNodes(isFocused()).onLast().performKeyInput { pressKey(key) }
        } else {
            // something without semantics has it (FocusStop)
            compose.runOnUiThread {
                val at = SystemClock.uptimeMillis()
                compose.activity.dispatchKeyEvent(KeyEvent(at, at, KeyEvent.ACTION_DOWN, key.nativeKeyCode, 0))
                compose.activity.dispatchKeyEvent(KeyEvent(at, at, KeyEvent.ACTION_UP, key.nativeKeyCode, 0))
            }
        }
        settle()
    }

    /** The touch mode outlives a test: switch it back when one has used the keys. */
    fun keyboard(on: Boolean) = InstrumentationRegistry.getInstrumentation().setInTouchMode(!on)

    fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }
}
