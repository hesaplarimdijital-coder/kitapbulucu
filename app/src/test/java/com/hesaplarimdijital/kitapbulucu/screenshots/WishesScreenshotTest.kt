package com.hesaplarimdijital.kitapbulucu.screenshots

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.WindowWidth
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.ui.AppShell
import com.hesaplarimdijital.kitapbulucu.ui.FormRequest
import com.hesaplarimdijital.kitapbulucu.ui.Routes
import com.hesaplarimdijital.kitapbulucu.ui.rememberFilePicker
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppFonts
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppPalette
import com.hesaplarimdijital.kitapbulucu.ui.wishes.WishFixtures
import desktopkit.settings.rememberDeskPreferences
import desktopkit.shell.ShellNavigator
import desktopkit.shell.WidthClass
import desktopkit.theme.DeskTheme
import desktopkit.theme.DesktopKitTheme
import desktopkit.theme.InputMode
import desktopkit.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Alınacaklar page over made-up lists: the list with owned books marked, a wish's sheet, the
 * form with its two kinds of notes, "Aldım", the empty and the blocked list, and the search that
 * found nothing with its new button.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WishesScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** [waitFor] is a text that comes from the background (who already has a book), so the picture is always the same. */
    private fun shell(
        name: String, theme: ThemeMode, phone: Boolean, route: String = Routes.WISHES, store: LibraryStore = WishFixtures.store(context, "wishes-shots"),
        query: String = "", form: FormRequest? = null, sheet: Int? = null, waitFor: String? = null, tap: String? = null,
    ) {
        val settings = WishFixtures.settings(context, "wishes-shots")
        lateinit var nav: NavHostController
        compose.runOnUiThread { compose.activity.actionBar?.hide() }
        compose.setContent {
            DesktopKitTheme(themeMode = theme, accent = AppPalette.Bordo, inputMode = if (phone) InputMode.Touch else InputMode.Pointer, fonts = AppFonts.desk, colors = { AppPalette.warm(it, AppPalette.Bordo) }) { WindowWidth {
                Box(Modifier.fillMaxSize().background(DeskTheme.colors.background)) {
                    val prefs = rememberDeskPreferences(accents = AppPalette.accents)
                    nav = rememberNavController()
                    AppShell(
                        prefs, if (phone) WidthClass.Compact else WidthClass.ExtraLarge, nav, store, settings, rememberFilePicker(store),
                        initialSearch = query, initialForm = form, initialWishSheet = sheet,
                    )
                }
            } }
        }
        compose.waitForIdle()
        // a form lies over the first screen; navigating would close it
        if (route != Routes.SEARCH && form == null) compose.runOnUiThread { ShellNavigator(nav).navigate(route) }
        compose.waitForIdle()
        if (waitFor != null) compose.waitUntil(5_000) { compose.onAllNodes(hasText(waitFor, substring = true)).fetchSemanticsNodes().isNotEmpty() }
        if (tap != null) {
            compose.onNodeWithText(tap).performClick()
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(1_000)
        }
        compose.waitForIdle()
        val window = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(window.width, window.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { window.draw(Canvas(bitmap)) }
        ShellScreenshotTest.save(name, bitmap)
    }

    private val owned = "MKE'de var"
    private val ownedForm get() = FormRequest.EditWish(Owner.ME, WishFixtures.myWishes[1])
    private val ownedNote = "MKE'nin kütüphanesinde"

    // ------------------------------------------------------------------ phone

    @Test @Config(qualifiers = "tr-w411dp-h891dp-hdpi")
    fun listPhoneLight() = shell("phone-light-wishes", ThemeMode.Light, phone = true, waitFor = owned)

    @Test @Config(qualifiers = "tr-w411dp-h891dp-hdpi")
    fun listPhoneDark() = shell("phone-dark-wishes", ThemeMode.Dark, phone = true, waitFor = owned)

    /** A narrow phone: the five labels of the bottom bar. */
    @Test @Config(qualifiers = "tr-w360dp-h780dp-hdpi")
    fun listNarrowPhoneLight() = shell("phone-light-wishes-narrow", ThemeMode.Light, phone = true, waitFor = owned)

    /** Settings behind the bottom bar's last tab. */
    @Test @Config(qualifiers = "tr-w360dp-h780dp-hdpi")
    fun moreNarrowPhoneLight() = shell("phone-light-more", ThemeMode.Light, phone = true, waitFor = owned, tap = "Daha fazla")

    @Test @Config(qualifiers = "tr-w411dp-h891dp-hdpi")
    fun sheetPhoneLight() = shell("phone-light-wishes-sheet", ThemeMode.Light, phone = true, sheet = 1, waitFor = ownedNote)

    @Test @Config(qualifiers = "tr-w411dp-h891dp-hdpi")
    fun sheetPhoneDark() = shell("phone-dark-wishes-sheet", ThemeMode.Dark, phone = true, sheet = 1, waitFor = ownedNote)

    @Test @Config(qualifiers = "tr-w411dp-h891dp-hdpi")
    fun formPhoneLight() = shell("phone-light-wishes-form", ThemeMode.Light, phone = true, form = ownedForm, waitFor = ownedNote)

    /** A wish that is on the list already: the danger line, and saving is off. */
    @Test @Config(qualifiers = "tr-w411dp-h891dp-hdpi")
    fun formTwicePhoneDark() = shell("phone-dark-wishes-form", ThemeMode.Dark, phone = true, form = FormRequest.Wish(Owner.ME, "istasyon"), waitFor = "zaten var")

    @Test @Config(qualifiers = "tr-w411dp-h891dp-hdpi")
    fun boughtPhoneDark() = shell("phone-dark-wishes-bought", ThemeMode.Dark, phone = true, form = FormRequest.Bought(Owner.ME, WishFixtures.myWishes[0]))

    @Test @Config(qualifiers = "tr-w411dp-h891dp-hdpi")
    fun emptyPhoneLight() = shell("phone-light-wishes-empty", ThemeMode.Light, phone = true, store = WishFixtures.store(context, "wishes-shots-empty", mine = null))

    @Test @Config(qualifiers = "tr-w411dp-h891dp-hdpi")
    fun blockedPhoneDark() = shell("phone-dark-wishes-blocked", ThemeMode.Dark, phone = true, store = csvStore())

    @Test @Config(qualifiers = "tr-w411dp-h891dp-hdpi")
    fun searchNothingPhoneDark() = shell("phone-dark-wishes-search", ThemeMode.Dark, phone = true, route = Routes.SEARCH, query = "kürk mantolu kaplan", waitFor = "Alınacaklara ekle")

    // ------------------------------------------------------------------ DeX

    @Test @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun tableDexLight() = shell("dex-light-wishes", ThemeMode.Light, phone = false, waitFor = owned)

    @Test @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun tableDexDark() = shell("dex-dark-wishes", ThemeMode.Dark, phone = false, waitFor = owned)

    @Test @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun formDexLight() = shell("dex-light-wishes-form", ThemeMode.Light, phone = false, form = FormRequest.Wish(Owner.ME, "istasyon"), waitFor = "zaten var")

    @Test @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun formDexDark() = shell("dex-dark-wishes-form", ThemeMode.Dark, phone = false, form = ownedForm, waitFor = ownedNote)

    @Test @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun boughtDexLight() = shell("dex-light-wishes-bought", ThemeMode.Light, phone = false, form = FormRequest.Bought(Owner.ME, WishFixtures.myWishes[0]))

    @Test @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun emptyDexDark() = shell("dex-dark-wishes-empty", ThemeMode.Dark, phone = false, store = WishFixtures.store(context, "wishes-shots-empty", mine = null))

    @Test @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun blockedDexLight() = shell("dex-light-wishes-blocked", ThemeMode.Light, phone = false, waitFor = "İstasyon", store = WishFixtures.store(context, "wishes-shots-locked", myFile = "Benim.xlsx" to WishFixtures.lockedWorkbook()))

    @Test @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun searchNothingDexLight() = shell("dex-light-wishes-search", ThemeMode.Light, phone = false, route = Routes.SEARCH, query = "kürk mantolu kaplan", waitFor = "Alınacaklara ekle")

    private fun csvStore() = WishFixtures.store(context, "wishes-shots-csv", myFile = "Benim.csv" to "Kitap Adı;Yazar;Raf\nMavi Defter;Nur Akın;3C\n".toByteArray())
}
