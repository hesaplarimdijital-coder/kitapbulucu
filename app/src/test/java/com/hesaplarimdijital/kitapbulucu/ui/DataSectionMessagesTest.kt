package com.hesaplarimdijital.kitapbulucu.ui

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.WindowWidth
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.Change
import com.hesaplarimdijital.kitapbulucu.store.FakeDocuments
import com.hesaplarimdijital.kitapbulucu.store.FileLinks
import com.hesaplarimdijital.kitapbulucu.store.LibraryCache
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppFonts
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppPalette
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import desktopkit.theme.DesktopKitTheme
import desktopkit.theme.InputMode
import desktopkit.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** In "Yedek ve aktarma" each result sentence stands under the line of the action that produced it. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "tr-w411dp-h891dp-hdpi")
class DataSectionMessagesTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** A minute per call, so the two backups of the restore test have different names and a fixed order. */
    private var time = 1_790_000_000_000L

    private val store: LibraryStore by lazy {
        val documents = FakeDocuments()
        val links = FileLinks(context.getSharedPreferences("data-links", Context.MODE_PRIVATE))
        for (owner in Owner.entries) {
            val uri = Uri.parse("content://test/${owner.fileName}")
            documents.bytes[uri] = XlsxWriter.write(listOf(BookTable(listOf(Book("Kar Tanesi", "Orhan Pamir"))).toSheetSpec("Kitaplar")))
            links.set(owner, uri, owner.fileName)
        }
        val cache = LibraryCache(File(context.cacheDir, "data-library"))
        LibraryStore(links, documents, cache, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined, clock = { time += 60_000; time })
            .also { it.start() }
    }

    /** Answers "create document" at once, as if a place had been picked. */
    private val picker = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                dispatchResult(requestCode, android.app.Activity.RESULT_OK, android.content.Intent().setData(Uri.parse("content://test/Kitaplar.xlsx")))
            }
        }
    }

    private fun show() {
        compose.setContent {
            DesktopKitTheme(themeMode = ThemeMode.Light, accent = AppPalette.Bordo, inputMode = InputMode.Touch, fonts = AppFonts.desk, colors = { AppPalette.warm(it, AppPalette.Bordo) }) {
                WindowWidth {
                    CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                        Column(Modifier.verticalScroll(rememberScrollState())) { DataSection(store, onMerge = {}) }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun SemanticsNodeInteraction.top() = fetchSemanticsNode().positionInRoot.y

    private fun text(text: String) = compose.onNodeWithText(text)

    private fun assertBetween(message: String, above: SemanticsNodeInteraction, below: SemanticsNodeInteraction) {
        text(message).assertIsDisplayed()
        val at = text(message).top()
        assertTrue("\"$message\" at $at should stand between ${above.top()} and ${below.top()}", at > above.top() && at < below.top())
    }

    @Test
    fun theExportAnswerStandsUnderTheExportLine() {
        show()
        text("Dışa aktar…").performScrollTo().performClick()
        compose.waitForIdle()
        assertBetween("Dışa aktarıldı.", text("Dışa aktar…"), text("Ad ve yazarları düzelt"))
    }

    @Test
    fun nothingToFixIsSaidUnderTheFixLine() {
        show()
        text("Düzelt…").performScrollTo().performClick()
        compose.waitForIdle()
        assertBetween(
            "Düzeltilecek kitap yok: tamamı büyük harfle yazılmış ad ya da yazar kalmamış.",
            text("Düzelt…"), text("Bekleyen değişiklikler"),
        )
    }

    @Test
    fun aRestoreIsSaidUnderTheRestoredRow() {
        store.submit(Change.Add(Owner.DAD, Book("Mavi Defter", "Nur Akın")), "eklendi") // the write leaves a backup
        show()
        text("Yedekleri göster (1)").performScrollTo().performClick()
        compose.waitForIdle()
        text("Geri yükle").performScrollTo().performClick()
        compose.waitForIdle()
        // the dialog's button is the last one with these words
        compose.onAllNodesWithText("Geri yükle").onLast().performClick()
        compose.waitForIdle()
        // the restore saved the file as it was too, so there are two rows now; the restored one is the older, lower one
        val restoredRow = compose.onAllNodesWithText("Geri yükle").onLast()
        assertBetween("Yedek geri yüklendi.", restoredRow, text("Barış'ın listesi"))
    }
}
