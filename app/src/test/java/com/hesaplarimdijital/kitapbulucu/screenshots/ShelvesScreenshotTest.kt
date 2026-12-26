package com.hesaplarimdijital.kitapbulucu.screenshots

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performMouseInput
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
import com.hesaplarimdijital.kitapbulucu.ui.shelves.ShelfTarget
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Shelves screen: an open shelf, a shelf row's menu, and many results in a short tablet window. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShelvesScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private fun shell(theme: ThemeMode, input: InputMode, width: WidthClass, shelf: ShelfTarget? = null, query: String? = null) {
        val context: Context = ApplicationProvider.getApplicationContext()
        val documents = FakeDocuments()
        val dad = Uri.parse("content://test/Babam.xlsx")
        val me = Uri.parse("content://test/Benim.xlsx")
        val notebooks = (1..24).map { Book("Gezi Defteri %02d".format(it), "Nur Akın", "D1") }
        val books = listOf(Book("Çatıdaki Rasathane", "Ayşe İnce", "3C"), Book("Rüzgârlı Kasaba", "Selim Toprak", "3C"), Book("Mavi Liman", "Ece Er", "A2"))
        documents.bytes[dad] = XlsxWriter.write(listOf(BookTable(emptyList()).toSheetSpec("Babam")))
        documents.bytes[me] = XlsxWriter.write(listOf(BookTable(books + notebooks).toSheetSpec("Benim")))
        val links = FileLinks(context.getSharedPreferences("shelves-shots-links", Context.MODE_PRIVATE))
        links.set(Owner.DAD, dad, "Babam.xlsx")
        links.set(Owner.ME, me, "Benim.xlsx")
        val store = LibraryStore(links, documents, LibraryCache(folder.root), CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).also { it.start() }
        store.shelfCatalog.add(Owner.ME, "3C", "Yatak odası")
        store.shelfCatalog.add(Owner.ME, "B4", "Salon, sağ dolap")
        val settings = AppSettings(context.getSharedPreferences("shelves-shots-app", Context.MODE_PRIVATE)).also { it.updateMe(Owner.ME) }
        compose.runOnUiThread { compose.activity.actionBar?.hide() }
        compose.setContent {
            DesktopKitTheme(themeMode = theme, accent = AppPalette.Bordo, inputMode = input, fonts = AppFonts.desk, colors = { AppPalette.warm(it, AppPalette.Bordo) }) {
                WindowWidth {
                    Box(Modifier.fillMaxSize().background(DeskTheme.colors.background)) {
                        val prefs = rememberDeskPreferences(accents = AppPalette.accents)
                        val navController = rememberNavController()
                        LaunchedEffect(Unit) { ShellNavigator(navController).navigate(Routes.SHELVES) }
                        AppShell(prefs, width, navController, store, settings, rememberFilePicker(store), initialShelf = shelf, initialShelfQuery = query)
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** The activity and any pop-up window over it, each where it is on the screen. */
    private fun save(name: String) {
        compose.waitForIdle()
        val activity = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(activity.width, activity.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        compose.runOnIdle {
            activity.draw(canvas)
            val global = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)
            val field = global.javaClass.getDeclaredField("mViews").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            for (root in (field.get(global) as List<View>)) {
                if (root === activity || root.width <= 0 || !root.isAttachedToWindow) continue
                val at = IntArray(2)
                root.getLocationOnScreen(at)
                canvas.save()
                canvas.translate(at[0].toFloat(), at[1].toFloat())
                root.draw(canvas)
                canvas.restore()
            }
        }
        ShellScreenshotTest.save(name, bitmap)
    }

    private fun openShelf(name: String, theme: ThemeMode) {
        shell(theme, InputMode.Pointer, WidthClass.ExtraLarge, shelf = ShelfTarget(Owner.ME, "3C"))
        save(name)
    }

    @Test @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun openShelfDexLight() = openShelf("dex-light-shelf-open", ThemeMode.Light)

    @Test @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun openShelfDexDark() = openShelf("dex-dark-shelf-open", ThemeMode.Dark)

    private fun menu(name: String, theme: ThemeMode) {
        shell(theme, InputMode.Pointer, WidthClass.ExtraLarge)
        compose.onNode(hasText("3C") and hasClickAction()).performMouseInput { rightClick() }
        compose.waitForIdle()
        save(name)
    }

    @Test @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun menuDexLight() = menu("dex-light-shelf-menu", ThemeMode.Light)

    @Test @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun menuDexDark() = menu("dex-dark-shelf-menu", ThemeMode.Dark)

    private fun manyResults(name: String, theme: ThemeMode) {
        shell(theme, InputMode.Touch, WidthClass.Expanded, shelf = ShelfTarget(Owner.ME, "3C"), query = "gezi")
        save(name)
    }

    @Test @Config(qualifiers = "tr-w1280dp-h720dp-mdpi")
    fun manyResultsTabletLight() = manyResults("tablet-light-shelf-add", ThemeMode.Light)

    @Test @Config(qualifiers = "tr-w1280dp-h720dp-mdpi")
    fun manyResultsTabletDark() = manyResults("tablet-dark-shelf-add", ThemeMode.Dark)
}
