package com.hesaplarimdijital.kitapbulucu.screenshots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hesaplarimdijital.kitapbulucu.ui.search.SearchFixture
import desktopkit.theme.InputMode
import desktopkit.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Search screen alone: a shelf with a long name closed and opened, and the keyboard on an opened result's button. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchResultScreenshotTest {

    @get:Rule(order = 0)
    val noTouchMode = object : ExternalResource() {
        override fun before() = InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        override fun after() = InstrumentationRegistry.getInstrumentation().resetInTouchMode()
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String, input: InputMode, theme: ThemeMode, query: String = "raflı", openAt: Int = -1, vararg keys: Int) {
        val app = SearchFixture(compose)
        app.open(query, input, theme, openAt)
        app.press(*keys)
        val window = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(window.width, window.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { window.draw(Canvas(bitmap)) }
        ShellScreenshotTest.save(name, bitmap)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun longShelfPhoneLight() = shot("phone-light-search-long-shelf", InputMode.Touch, ThemeMode.Light)

    @Test
    @Config(qualifiers = PHONE)
    fun longShelfPhoneDark() = shot("phone-dark-search-long-shelf", InputMode.Touch, ThemeMode.Dark, openAt = 0)

    @Test
    @Config(qualifiers = WINDOW)
    fun longShelfDexLight() = shot("dex-light-search-long-shelf", InputMode.Pointer, ThemeMode.Light)

    /** Opened, with the keyboard on "Rafa koy…". */
    @Test
    @Config(qualifiers = WINDOW)
    fun buttonFocusDexDark() = shot("dex-dark-search-buttons", InputMode.Pointer, ThemeMode.Dark, keys = intArrayOf(KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_TAB))

    @Test
    @Config(qualifiers = WINDOW)
    fun buttonFocusDexLight() = shot("dex-light-search-buttons", InputMode.Pointer, ThemeMode.Light, "ortak", keys = intArrayOf(KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_TAB))

    private companion object {
        const val PHONE = "tr-w411dp-h891dp-xhdpi"
        const val WINDOW = "tr-w1280dp-h800dp-mdpi"
    }
}
