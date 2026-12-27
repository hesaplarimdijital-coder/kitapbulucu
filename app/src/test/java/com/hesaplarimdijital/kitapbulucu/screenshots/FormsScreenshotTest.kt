package com.hesaplarimdijital.kitapbulucu.screenshots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.Change
import com.hesaplarimdijital.kitapbulucu.ui.FormRequest
import com.hesaplarimdijital.kitapbulucu.ui.Routes
import com.hesaplarimdijital.kitapbulucu.ui.ShellFixture
import com.hesaplarimdijital.kitapbulucu.ui.importing.PickedFile
import com.hesaplarimdijital.kitapbulucu.xlsx.Sheet
import com.hesaplarimdijital.kitapbulucu.xlsx.Workbook
import desktopkit.shell.WidthClass
import desktopkit.theme.ThemeMode
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PHONE = "tr-w411dp-h891dp-hdpi"
private const val DEX = "tr-w1920dp-h1080dp-mdpi"
private const val RAIL = "tr-w900dp-h700dp-mdpi"

/** The forms' ways out, the questions they ask and what they say, and Settings' list of keys. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FormsScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val app by lazy { ShellFixture(compose) }

    @After
    fun backToTouchMode() = app.keyboard(false)

    /** The window, with the dialogs (windows of their own) drawn over it as the system does. */
    private fun shot(name: String) {
        app.settle()
        val window = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(window.width, window.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle {
            val canvas = Canvas(bitmap)
            window.draw(canvas)
            val global = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)!!
            @Suppress("UNCHECKED_CAST")
            val roots = global.javaClass.getDeclaredField("mViews").apply { isAccessible = true }.get(global) as List<View>
            for (root in roots.toList()) {
                if (root === window || root.width <= 0 || root.height <= 0 || !root.isAttachedToWindow) continue
                canvas.drawColor(0x8C000000.toInt())
                canvas.save()
                canvas.translate((bitmap.width - root.width) / 2f, (bitmap.height - root.height) / 2f)
                root.draw(canvas)
                canvas.restore()
            }
        }
        ShellScreenshotTest.save(name, bitmap)
    }

    private val listed = Book("Kalem 001", "Deniz Yalın", "B2")

    /** The add form with something typed, and the question its closing asks. */
    private fun discard(name: String, width: WidthClass, theme: ThemeMode) {
        app.keyboard(width != WidthClass.Compact)
        app.open(Routes.SEARCH, width, form = FormRequest.Add("Mor Salkım"), theme = theme)
        app.type("Nur Akın", 1)
        app.back()
        shot(name)
    }

    @Test @Config(qualifiers = DEX) fun discardDexLight() = discard("dex-light-form-discard", WidthClass.ExtraLarge, ThemeMode.Light)
    @Test @Config(qualifiers = DEX) fun discardDexDark() = discard("dex-dark-form-discard", WidthClass.ExtraLarge, ThemeMode.Dark)
    @Test @Config(qualifiers = PHONE) fun discardPhoneLight() = discard("phone-light-form-discard", WidthClass.Compact, ThemeMode.Light)
    @Test @Config(qualifiers = PHONE) fun discardPhoneDark() = discard("phone-dark-form-discard", WidthClass.Compact, ThemeMode.Dark)

    /** Its own title and × in the top bar of a narrower tablet window. */
    @Test @Config(qualifiers = RAIL)
    fun railLight() {
        app.open(Routes.SEARCH, WidthClass.Medium, form = FormRequest.Edit(Owner.ME, listed))
        shot("tablet-light-form-edit")
    }

    @Test @Config(qualifiers = RAIL)
    fun railDark() {
        app.open(Routes.SEARCH, WidthClass.Medium, form = FormRequest.Add(), theme = ThemeMode.Dark)
        shot("tablet-dark-form-add")
    }

    /** Kaydet with a wrong count, far from its field: the field opens, takes the cursor and says why. */
    @Test @Config(qualifiers = PHONE)
    fun badCountPhone() {
        app.open(Routes.SEARCH, WidthClass.Compact, form = FormRequest.Edit(Owner.ME, listed.copy(copies = 0)))
        app.click("Kaydet")
        shot("phone-light-form-bad-count")
    }

    @Test @Config(qualifiers = PHONE)
    fun existsPhone() {
        app.open(Routes.SEARCH, WidthClass.Compact, form = FormRequest.Add("Kalem 001"), theme = ThemeMode.Dark)
        app.type("Deniz Yalın", 1)
        app.click("Kaydet")
        shot("phone-dark-form-exists")
    }

    /** A half-filled form that came back. */
    @Test @Config(qualifiers = DEX)
    fun resumedDex() {
        app.open(Routes.LIBRARY)
        app.click("Kitap ekle")
        app.type("Mor Salkım")
        app.click("Raflar")
        app.addFocus++
        shot("dex-light-form-resumed")
    }

    @Test @Config(qualifiers = PHONE)
    fun notLinkedPhone() {
        app.open(Routes.SEARCH, WidthClass.Compact, form = FormRequest.Add("Mor Salkım", Owner.DAD), onlyMine = true)
        app.click("Kaydet")
        shot("phone-light-form-not-linked")
    }

    /** Another shelf: the book gets a row of its own, and the question says so. */
    @Test @Config(qualifiers = DEX)
    fun otherShelfDex() {
        app.keyboard(true)
        app.open(Routes.SEARCH, form = FormRequest.Add("Kalem 001"))
        app.type("Deniz Yalın", 1)
        app.type("C9", 2)
        app.click("Kaydet")
        shot("dex-light-form-other-shelf")
    }

    @Test @Config(qualifiers = PHONE)
    fun sameFilePhone() {
        app.open(Routes.SETTINGS, WidthClass.Compact, theme = ThemeMode.Dark)
        app.picked = android.net.Uri.parse("content://test/ME.xlsx")
        app.click("Başka dosya seç")
        shot("phone-dark-same-file")
    }

    @Test @Config(qualifiers = PHONE)
    fun undoLinePhone() {
        app.open(Routes.SETTINGS, WidthClass.Compact)
        compose.runOnUiThread { app.store.submit(Change.Remove(Owner.ME, listed), "“Kalem 001” silindi") }
        app.settle()
        compose.mainClock.advanceTimeBy(20_000)
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Son işlemi geri al"))
        shot("phone-light-settings-undo")
    }

    private fun answersOnly(name: String, width: WidthClass, theme: ThemeMode) {
        val file = PickedFile("liste.xlsx", Workbook(listOf(Sheet("Liste", listOf(listOf("Kitap Adı", "Yazar"), listOf("Kalm 001", "Deniz Yalın"))))))
        app.open(Routes.SEARCH, width, form = FormRequest.Import, merge = file, theme = theme)
        app.click("Farklı kitap")
        app.click("Aynı kitap")
        app.click("Uygula")
        shot(name)
    }

    @Test @Config(qualifiers = DEX) fun answersOnlyDex() = answersOnly("dex-light-merge-answers", WidthClass.ExtraLarge, ThemeMode.Light)
    @Test @Config(qualifiers = PHONE) fun answersOnlyPhone() = answersOnly("phone-dark-merge-answers", WidthClass.Compact, ThemeMode.Dark)

    private fun shortcuts(name: String, theme: ThemeMode) {
        app.open(Routes.SETTINGS, theme = theme)
        app.shortcutsFocus++
        shot(name)
    }

    @Test @Config(qualifiers = DEX) fun shortcutsLight() = shortcuts("dex-light-settings-shortcuts", ThemeMode.Light)
    @Test @Config(qualifiers = DEX) fun shortcutsDark() = shortcuts("dex-dark-settings-shortcuts", ThemeMode.Dark)
}
