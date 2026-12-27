package com.hesaplarimdijital.kitapbulucu.ui.search

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.hesaplarimdijital.kitapbulucu.WindowWidth
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.FakeDocuments
import com.hesaplarimdijital.kitapbulucu.store.FileLinks
import com.hesaplarimdijital.kitapbulucu.store.LibraryCache
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.ui.BookActions
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppFonts
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppPalette
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import desktopkit.theme.DeskTheme
import desktopkit.theme.DesktopKitTheme
import desktopkit.theme.InputMode
import desktopkit.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.io.File

/**
 * The Search screen alone, on made-up lists: thirty "Defter NN" of mine, "Ortak Kitap" in both
 * libraries and a novel on a shelf with a long name. The book questions and the shelf picker work;
 * "Düzenle" only notes which book was asked for.
 */
class SearchFixture(private val compose: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>) {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    lateinit var store: LibraryStore
        private set

    /** What "Düzenle" was asked for, in order. */
    val edited = ArrayList<String>()

    /** How often the on-screen keyboard was put away. */
    var keyboardHides = 0
        private set

    private val keyboard = object : SoftwareKeyboardController {
        override fun show() = Unit
        override fun hide() {
            keyboardHides++
        }
    }

    /** False: something else covers the screen, as the edit form does; its saveable state is kept. */
    var onScreen by mutableStateOf(true)

    private val dadBooks = listOf(Book("Ortak Kitap", "Deniz Yalın", "C2"))
    private val myBooks = (1..30).map { Book("Defter %02d".format(it), "Deniz Yalın", "A" + (it % 5 + 1), year = "20" + (10 + it)) } + listOf(
        Book("Ortak Kitap", "Deniz Yalın", "1B"),
        Book("Uzun Raflı Roman", "Deniz Yalın", LONG_SHELF, copies = 2, publisher = "Kumsal"),
    )

    fun open(query: String, input: InputMode, theme: ThemeMode = ThemeMode.Light, openAt: Int = -1) {
        val documents = FakeDocuments()
        val links = FileLinks(context.getSharedPreferences("search-links", Context.MODE_PRIVATE))
        for ((owner, books) in mapOf(Owner.DAD to dadBooks, Owner.ME to myBooks)) {
            val uri = Uri.parse("content://test/${owner.name}.xlsx")
            documents.bytes[uri] = XlsxWriter.write(listOf(BookTable(books).toSheetSpec(owner.label)))
            links.set(owner, uri, "${owner.name}.xlsx")
        }
        store = LibraryStore(links, documents, LibraryCache(File(context.cacheDir, "search-library")), CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).also { it.start() }
        val actions = BookActions(store, null, context.resources) { owner, book -> edited.add(owner.name + " " + book.title) }
        compose.runOnUiThread { compose.activity.actionBar?.hide() }
        compose.setContent {
            DesktopKitTheme(themeMode = theme, accent = AppPalette.Bordo, inputMode = input, fonts = AppFonts.desk, colors = { AppPalette.warm(it, AppPalette.Bordo) }) {
                CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) { WindowWidth {
                    val holder = rememberSaveableStateHolder()
                    Box(Modifier.fillMaxSize().background(DeskTheme.colors.background)) {
                        if (onScreen) holder.SaveableStateProvider("search") { SearchScreen(store, initialQuery = query, actions = remember { actions }, openAt = openAt) }
                        else BasicText("Başka ekran")
                    }
                    actions.Dialogs()
                } }
            }
        }
        compose.waitUntil(5_000) { store.index.value != null }
        settle()
    }

    /** Past the opening of a row and the scroll that follows it. */
    fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    /** Another screen over this one, and back. */
    fun leaveAndReturn() {
        onScreen = false
        settle()
        compose.onNodeWithText("Başka ekran").assertExists()
        onScreen = true
        settle()
    }

    /** Keys as the window gets them, one after the other. */
    fun press(vararg codes: Int, meta: Int = 0) {
        for (code in codes) {
            compose.runOnUiThread {
                val at = SystemClock.uptimeMillis()
                compose.activity.dispatchKeyEvent(KeyEvent(at, at, KeyEvent.ACTION_DOWN, code, 0, meta))
                compose.activity.dispatchKeyEvent(KeyEvent(at, at, KeyEvent.ACTION_UP, code, 0, meta))
            }
            settle()
        }
    }

    fun row(title: String): SemanticsNodeInteraction = compose.onNode(hasText(title) and hasClickAction() and !hasSetTextAction())

    /** A row shows its details: their "Adet" line is there. */
    fun isOpen(): Boolean = says("Adet")

    fun says(part: String): Boolean = compose.onAllNodes(hasText(part, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    fun query(): String = compose.onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    /** The keyboard's place: "field" for the search field, else the text of what has the focus. */
    fun focus(): String? {
        val node = compose.onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull() ?: return null
        if (node.config.getOrNull(SemanticsProperties.EditableText) != null) return "field"
        return node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
    }

    /** [text] as it stands on the screen: its lines, "…" and all. */
    fun drawn(text: String): List<String> {
        val results = ArrayList<TextLayoutResult>()
        val node = compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().first()
        compose.runOnIdle { node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results) }
        val layout = results.single()
        return List(layout.lineCount) { line ->
            layout.layoutInput.text.text.substring(layout.getLineStart(line), layout.getLineEnd(line, visibleEnd = true)) + if (layout.isLineEllipsized(line)) "…" else ""
        }
    }

    companion object {
        const val LONG_SHELF = "Salon büyük dolap üst göz sol taraf"
    }
}
