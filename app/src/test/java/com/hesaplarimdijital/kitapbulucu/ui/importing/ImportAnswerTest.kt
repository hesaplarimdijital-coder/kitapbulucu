package com.hesaplarimdijital.kitapbulucu.ui.importing

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.R
import com.hesaplarimdijital.kitapbulucu.WindowWidth
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.ui.add.SuggestFixtures
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppFonts
import com.hesaplarimdijital.kitapbulucu.ui.theme.AppPalette
import com.hesaplarimdijital.kitapbulucu.xlsx.Sheet
import com.hesaplarimdijital.kitapbulucu.xlsx.Workbook
import desktopkit.theme.DesktopKitTheme
import desktopkit.theme.InputMode
import desktopkit.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** An answer to "is this the same book?" is kept even when the merge changes nothing else. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImportAnswerTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test @Config(qualifiers = "tr-w1280dp-h800dp-mdpi")
    fun anAnswerAloneCanBeApplied() {
        val store = SuggestFixtures.store(context, "import-answer")
        val before = store.state(Owner.ME).table!!.books
        // the list has "Defter 06" by the same author
        val file = PickedFile("liste.xlsx", Workbook(listOf(Sheet("Liste", listOf(listOf("Kitap Adı", "Yazar"), listOf("Deftr 06", "Ayşe İnce"))))))
        compose.setContent {
            DesktopKitTheme(themeMode = ThemeMode.Light, accent = AppPalette.Bordo, inputMode = InputMode.Pointer, fonts = AppFonts.desk, type = AppFonts.type, colors = { AppPalette.warm(it, AppPalette.Bordo) }) { WindowWidth {
                ImportScreen(store, SuggestFixtures.settings(context, "import-answer"), onClose = {}, initialFile = file, initialTarget = Owner.ME)
            } }
        }
        val apply = compose.onNodeWithText(context.getString(R.string.import_apply))
        apply.assertIsNotEnabled()
        compose.onNodeWithText(context.getString(R.string.import_same_book)).performClick()
        apply.assertIsEnabled()
        apply.performClick()
        compose.waitForIdle()
        assertEquals(listOf(true), store.mergeDecisions.values.toList())
        assertEquals(before, store.state(Owner.ME).table!!.books)
    }
}
