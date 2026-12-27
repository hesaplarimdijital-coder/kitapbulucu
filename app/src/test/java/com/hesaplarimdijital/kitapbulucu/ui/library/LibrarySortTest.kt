package com.hesaplarimdijital.kitapbulucu.ui.library

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.ui.Routes
import desktopkit.shell.WidthClass
import desktopkit.theme.InputMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the list shows after a sort order is chosen, by table header on DeX and by the sheet on the phone. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
class LibrarySortTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app by lazy { LibraryListFixture(compose) }

    private fun openMke() {
        app.open(WidthClass.ExtraLarge, InputMode.Pointer)
        app.mouse("MKE")
    }

    @Test
    fun aSortedTableIsShownFromItsStart() {
        openMke()
        app.mouse("Yazar")
        assertEquals("Defter 100", app.rows("Defter").first()) // Yazar 000
        app.mouse("Yazar")
        assertEquals("Defter 027", app.rows("Defter").first()) // Yazar 099
    }

    @Test
    fun shelvesInNaturalOrder() {
        openMke()
        app.mouse("Raf")
        // A1: 12, 24, 36, 48, 60 … (120 has no shelf), then A2
        assertEquals(listOf("Defter 012", "Defter 024", "Defter 036"), app.rows("Defter").take(3))
        assertEquals("Defter 001", app.rows("Defter")[9])
    }

    @Test
    fun theOrderIsKeptWhenAnotherScreenWasOpened() {
        openMke()
        app.mouse("Yazar")
        app.mouse("Yazar")
        app.go(Routes.SEARCH)
        app.go(Routes.LIBRARY)
        assertEquals("Defter 027", app.rows("Defter").first())
    }

    @Test
    fun theOtherListStartsFromItsTop() {
        app.open(WidthClass.ExtraLarge, InputMode.Pointer)
        app.mouse("Raf")
        app.mouse("Kalem 007")
        app.mouse("MKE")
        assertEquals("Defter 012", app.rows("Defter").first())
    }

    @Test
    @Config(qualifiers = "tr-w411dp-h891dp-xhdpi")
    fun aSortedPhoneListIsShownFromItsStart() {
        app.open(WidthClass.Compact, InputMode.Touch)
        app.tap("MKE")
        compose.onNodeWithContentDescription("Sırala").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Yazara göre").performClick()
        compose.waitForIdle()
        assertTrue(app.rows("Defter").toString(), app.rows("Defter").first() == "Defter 100")
    }
}
