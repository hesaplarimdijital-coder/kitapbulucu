package com.hesaplarimdijital.kitapbulucu.screenshots

import android.graphics.Canvas
import android.view.KeyEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.ui.library.LibraryListFixture
import desktopkit.shell.WidthClass
import desktopkit.theme.InputMode
import desktopkit.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The library table with rows marked by mouse and keyboard, and a tapped row's sheet on a tablet. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "tr-w1440dp-h810dp-mdpi")
class LibraryTableScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app by lazy { LibraryListFixture(compose) }

    private fun save(name: String) {
        // menus, sheets and the selection bar have come in, the rows' colours have settled
        compose.mainClock.advanceTimeBy(1_500)
        ShellScreenshotTest.save(name, app.capture())
    }

    /** Sorted by shelf, three rows marked with Shift and the arrows. */
    private fun threeMarked(theme: ThemeMode) {
        app.open(WidthClass.ExtraLarge, InputMode.Pointer, theme)
        app.mouse("Raf")
        app.mouse(app.rows("Kalem")[2])
        app.press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, meta = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON)
    }

    @Test
    fun severalMarkedLight() {
        threeMarked(ThemeMode.Light)
        save("dex-light-library-marked")
    }

    @Test
    fun severalMarkedDark() {
        threeMarked(ThemeMode.Dark)
        save("dex-dark-library-marked")
    }

    private fun deleteQuestion(theme: ThemeMode, name: String) {
        threeMarked(theme)
        app.press(KeyEvent.KEYCODE_DPAD_DOWN, meta = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON)
        app.press(KeyEvent.KEYCODE_FORWARD_DEL)
        compose.mainClock.advanceTimeBy(1_500)
        val screen = app.capture()
        compose.runOnIdle { drawDialogs(Canvas(screen), compose.activity.window.decorView, screen.width, screen.height) }
        ShellScreenshotTest.save(name, screen)
    }

    @Test
    fun deleteSeveralLight() = deleteQuestion(ThemeMode.Light, "dex-light-delete-many")

    @Test
    fun deleteSeveralDark() = deleteQuestion(ThemeMode.Dark, "dex-dark-delete-many")

    /** A dialog is a window of its own: the other root views are drawn on top, centred, over a dimmed screen. */
    private fun drawDialogs(canvas: Canvas, activityRoot: View, width: Int, height: Int) {
        val global = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)
        @Suppress("UNCHECKED_CAST")
        val roots = global.javaClass.getDeclaredField("mViews").apply { isAccessible = true }.get(global) as List<View>
        for (root in roots.toList()) {
            if (root === activityRoot || root.width <= 0 || root.height <= 0 || !root.isAttachedToWindow) continue
            canvas.drawColor(0x8C000000.toInt())
            canvas.save()
            canvas.translate((width - root.width) / 2f, (height - root.height) / 2f)
            root.draw(canvas)
            canvas.restore()
        }
    }

    private fun sheet(theme: ThemeMode) {
        app.open(WidthClass.Expanded, InputMode.Touch, theme)
        app.tap("Kalem 003")
    }

    @Test
    @Config(qualifiers = "tr-w1280dp-h800dp-mdpi")
    fun tabletSheetLight() {
        sheet(ThemeMode.Light)
        save("tablet-light-library-sheet")
    }

    @Test
    @Config(qualifiers = "tr-w1280dp-h800dp-mdpi")
    fun tabletSheetDark() {
        sheet(ThemeMode.Dark)
        save("tablet-dark-library-sheet")
    }
}
