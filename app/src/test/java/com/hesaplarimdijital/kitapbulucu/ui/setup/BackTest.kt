package com.hesaplarimdijital.kitapbulucu.ui.setup

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.WindowWidth
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.AppSettings
import com.hesaplarimdijital.kitapbulucu.store.FakeDocuments
import com.hesaplarimdijital.kitapbulucu.store.FileLinks
import com.hesaplarimdijital.kitapbulucu.store.LibraryCache
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.ui.rememberFilePicker
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppFonts
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppPalette
import com.hesaplarimdijital.kitapbulucu.xlsx.TestWorkbooks
import desktopkit.theme.DesktopKitTheme
import desktopkit.theme.InputMode
import desktopkit.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The system's Back on the two screens drawn outside the shell: column mapping closes, and setup
 * opened again from Settings returns to the app. On first start Back is left to the system.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "tr-w411dp-h891dp-hdpi")
class BackTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** My list has no header row, so the store offers a preview to map. */
    private val store: LibraryStore by lazy {
        val documents = FakeDocuments()
        val me = Uri.parse("content://test/Benim.xlsx")
        documents.bytes[me] = TestWorkbooks.fixture("ornek-eski-bicim.xlsx")
        val links = FileLinks(context.getSharedPreferences("back-links", Context.MODE_PRIVATE))
        links.set(Owner.ME, me, "Benim.xlsx")
        val cache = LibraryCache(File(context.cacheDir, "back-library"))
        LibraryStore(links, documents, cache, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).also { it.start() }
    }

    private val prefs get() = context.getSharedPreferences("back-app", Context.MODE_PRIVATE)

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            DesktopKitTheme(themeMode = ThemeMode.Light, accent = AppPalette.Bordo, inputMode = InputMode.Touch, fonts = AppFonts.desk, colors = { AppPalette.warm(it, AppPalette.Bordo) }) {
                WindowWidth { content() }
            }
        }
        compose.waitForIdle()
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test
    fun backClosesColumnMapping() {
        var closed = 0
        show { MappingScreen(Owner.ME, store, onClose = { closed++ }) }
        back()
        assertEquals(1, closed)
        assertFalse(compose.activity.isFinishing)
    }

    @Test
    fun backAndTheCloseButtonLeaveSetupOpenedAgain() {
        // as Settings does: setup was finished once, then opened again
        val settings = AppSettings(prefs).also {
            it.updateMe(Owner.DAD)
            it.updateSetupDone(true)
            it.updateSetupDone(false)
        }
        var done = 0
        show { SetupScreen(store, settings, rememberFilePicker(store), onMap = {}, onDone = { done++ }) }
        back()
        assertEquals(1, done)
        assertFalse(compose.activity.isFinishing)
        // MKE's own list is not linked here, so "Bitir" is disabled; closing still works
        compose.onNodeWithContentDescription("Kapat").performClick()
        compose.waitForIdle()
        assertEquals(2, done)
    }

    @Test
    fun onFirstStartBackIsTheSystemsAndThereIsNoCloseButton() {
        val settings = AppSettings(prefs).also { it.updateMe(Owner.ME) }
        var done = 0
        show { SetupScreen(store, settings, rememberFilePicker(store), onMap = {}, onDone = { done++ }) }
        compose.onAllNodesWithContentDescription("Kapat").assertCountEquals(0)
        back()
        assertEquals(0, done)
        assertTrue(compose.activity.isFinishing)
    }
}
