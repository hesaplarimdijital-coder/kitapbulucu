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
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import com.hesaplarimdijital.kitapbulucu.ui.rememberFilePicker
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppFonts
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppPalette
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import desktopkit.settings.rememberDeskPreferences
import desktopkit.shell.WidthClass
import desktopkit.theme.DeskTheme
import desktopkit.theme.DesktopKitTheme
import desktopkit.theme.InputMode
import desktopkit.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The question after "Taşı" on a book of my father's with three copies: opened from the search result, as the user does. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MoveScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun sampleStore(): LibraryStore {
        val documents = FakeDocuments()
        val dad = Uri.parse("content://test/Babam.xlsx")
        val me = Uri.parse("content://test/Benim.xlsx")
        documents.bytes[dad] = XlsxWriter.write(listOf(BookTable(listOf(Book("Sefil Fenerciler", "Halit Oruç", "A1", 3), Book("Mavi Defter", "Nur Akın", "D4"))).toSheetSpec("Babam")))
        documents.bytes[me] = XlsxWriter.write(listOf(BookTable(listOf(Book("Çatıdakiler", "Leyla Umut", "1B"))).toSheetSpec("Benim")))
        val links = FileLinks(context.getSharedPreferences("move-screenshot-links", Context.MODE_PRIVATE))
        links.set(Owner.DAD, dad, "Babam.xlsx")
        links.set(Owner.ME, me, "Benim.xlsx")
        val cache = LibraryCache(File(context.cacheDir, "move-screenshot-library"))
        return LibraryStore(links, documents, cache, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).also { it.start() }
    }

    private fun capture(name: String, widthClass: WidthClass, theme: ThemeMode, input: InputMode, button: String) {
        val store = sampleStore()
        val settings = AppSettings(context.getSharedPreferences("move-screenshot-app", Context.MODE_PRIVATE)).also { it.updateMe(Owner.ME) }
        compose.runOnUiThread { compose.activity.actionBar?.hide() }
        compose.setContent {
            DesktopKitTheme(themeMode = theme, accent = AppPalette.Bordo, inputMode = input, fonts = AppFonts.desk, colors = { AppPalette.warm(it, AppPalette.Bordo) }) { WindowWidth {
                Box(Modifier.fillMaxSize().background(DeskTheme.colors.background)) {
                    val prefs = rememberDeskPreferences(accents = AppPalette.accents)
                    AppShell(prefs, widthClass, rememberNavController(), store, settings, rememberFilePicker(store), initialSearch = "sefil", initialSearchOpen = true)
                }
            } }
        }
        compose.waitForIdle()
        compose.onNodeWithText(button).performClick()
        compose.waitForIdle()
        val window = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(window.width, window.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle {
            val canvas = Canvas(bitmap)
            window.draw(canvas)
            drawDialogs(canvas, window, bitmap.width, bitmap.height)
        }
        ShellScreenshotTest.save(name, bitmap)
    }

    /** A dialog is a window of its own: the other root views are drawn on top, centred, over a dimmed screen. */
    private fun drawDialogs(canvas: Canvas, activityRoot: View, width: Int, height: Int) {
        val roots: List<View> = try {
            val global = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)
            val field = global.javaClass.getDeclaredField("mViews").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            (field.get(global) as List<View>).toList()
        } catch (e: Exception) {
            emptyList()
        }
        for (root in roots) {
            if (root === activityRoot || root.width <= 0 || root.height <= 0 || !root.isAttachedToWindow) continue
            canvas.drawColor(0x8C000000.toInt())
            canvas.save()
            canvas.translate((width - root.width) / 2f, (height - root.height) / 2f)
            root.draw(canvas)
            canvas.restore()
        }
    }

    @Test @Config(qualifiers = "tr-w411dp-h891dp-hdpi")
    fun phoneLight() = capture("phone-light-move-copies", WidthClass.Compact, ThemeMode.Light, InputMode.Touch, "Taşı")

    @Test @Config(qualifiers = "tr-w411dp-h891dp-hdpi")
    fun phoneDark() = capture("phone-dark-move-copies", WidthClass.Compact, ThemeMode.Dark, InputMode.Touch, "Taşı")

    @Test @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun dexLight() = capture("dex-light-move-copies", WidthClass.ExtraLarge, ThemeMode.Light, InputMode.Pointer, "Öteki listeye taşı")

    @Test @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun dexDark() = capture("dex-dark-move-copies", WidthClass.ExtraLarge, ThemeMode.Dark, InputMode.Pointer, "Öteki listeye taşı")
}
