package com.hesaplarimdijital.kitapbulucu.ui.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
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
import com.hesaplarimdijital.kitapbulucu.ui.shelves.ShelfTarget
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppFonts
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppPalette
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import desktopkit.DesktopKitRoot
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

/** The app's shell on two made-up lists ("Defter …" on MKE's, "Kalem …" on mine), driven by mouse, finger and keys. */
class LibraryListFixture(private val compose: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>) {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    lateinit var store: LibraryStore
        private set
    private lateinit var navigator: ShellNavigator

    private val dadBooks = (1..120).map {
        Book("Defter %03d".format(it), if (it == 50) "" else "Yazar %03d".format((it * 37) % 100), if (it % 40 == 0) "" else "A" + (it % 12 + 1), publisher = "Kumsal", year = "1998")
    }
    private val myBooks = (1..120).map {
        Book("Kalem %03d".format(it), "Deniz Yalın", if (it % 9 == 0) "" else "SALON-VITRIN-%02d".format(it % 7), copies = if (it == 5) 3 else 1, signed = it % 3 == 0, note = "Not")
    }

    /** [root]: inside the kit's own root, as in MainActivity (it follows the Tab key and the last input). */
    fun open(widthClass: WidthClass, input: InputMode, theme: ThemeMode = ThemeMode.Light, route: String = Routes.LIBRARY, shelf: ShelfTarget? = null, root: Boolean = false) {
        val documents = FakeDocuments()
        val links = FileLinks(context.getSharedPreferences("table-links", Context.MODE_PRIVATE))
        for ((owner, books) in mapOf(Owner.DAD to dadBooks, Owner.ME to myBooks)) {
            val uri = Uri.parse("content://test/${owner.name}.xlsx")
            documents.bytes[uri] = XlsxWriter.write(listOf(BookTable(books).toSheetSpec(owner.label)))
            links.set(owner, uri, "${owner.name}.xlsx")
        }
        store = LibraryStore(links, documents, LibraryCache(File(context.cacheDir, "table-library")), CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).also { it.start() }
        val settings = AppSettings(context.getSharedPreferences("table-app", Context.MODE_PRIVATE)).also { it.updateMe(Owner.ME) }
        compose.runOnUiThread { compose.activity.actionBar?.hide() }
        compose.setContent {
            val prefs = rememberDeskPreferences(accents = AppPalette.accents)
            val controller = rememberNavController()
            navigator = ShellNavigator(controller)
            if (root) {
                DesktopKitRoot(prefs, fonts = AppFonts.desk, colors = { AppPalette.warm(it, prefs.accent) }) { width ->
                    AppShell(prefs, width, controller, store, settings, initialShelf = shelf)
                }
            } else {
                DesktopKitTheme(themeMode = theme, accent = AppPalette.Bordo, inputMode = input, fonts = AppFonts.desk, colors = { AppPalette.warm(it, AppPalette.Bordo) }) {
                    WindowWidth {
                        Box(Modifier.fillMaxSize().background(DeskTheme.colors.background)) {
                            AppShell(prefs, widthClass, controller, store, settings, initialShelf = shelf)
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        // the shell's graph is there now
        if (route != Routes.SEARCH) go(route)
    }

    fun go(route: String) {
        compose.runOnUiThread { navigator.navigate(route) }
        compose.waitForIdle()
    }

    fun row(text: String): SemanticsNodeInteraction = compose.onNode(hasText(text) and hasClickAction())

    fun mouse(text: String) {
        row(text).performMouseInput { click() }
        compose.waitForIdle()
        // the next click is not the second half of a double-click
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    fun tap(text: String) {
        row(text).performTouchInput { click() }
        compose.waitForIdle()
    }

    /** Keys as the window gets them, one after the other. */
    fun press(vararg codes: Int, meta: Int = 0) {
        for (code in codes) {
            compose.runOnUiThread {
                val at = SystemClock.uptimeMillis()
                compose.activity.dispatchKeyEvent(KeyEvent(at, at, KeyEvent.ACTION_DOWN, code, 0, meta))
                compose.activity.dispatchKeyEvent(KeyEvent(at, at, KeyEvent.ACTION_UP, code, 0, meta))
            }
            compose.waitForIdle()
        }
    }

    /** The first text of every row in view whose title starts with [prefix], from the top. */
    fun rows(prefix: String): List<String> = shown(prefix).map { it.first }

    /** The rows in view drawn as selected. */
    fun marked(prefix: String): List<String> = shown(prefix).filter { it.second }.map { it.first }

    private fun shown(prefix: String): List<Pair<String, Boolean>> = compose.onAllNodes(hasText(prefix, substring = true) and hasClickAction()).fetchSemanticsNodes()
        .filter { it.boundsInRoot.height > 5 }
        .sortedBy { it.boundsInRoot.top }
        .mapNotNull { node ->
            val title = node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text?.takeIf { it.startsWith(prefix) } ?: return@mapNotNull null
            title to (node.config.getOrNull(SemanticsProperties.Selected) == true)
        }

    fun says(part: String): Boolean = compose.onAllNodes(hasText(part, substring = true)).fetchSemanticsNodes().isNotEmpty()

    fun capture(): Bitmap {
        compose.waitForIdle()
        val decor = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { decor.draw(Canvas(bitmap)) }
        return bitmap
    }
}
