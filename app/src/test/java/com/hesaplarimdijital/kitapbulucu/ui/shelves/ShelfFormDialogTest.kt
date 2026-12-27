package com.hesaplarimdijital.kitapbulucu.ui.shelves

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.WindowWidth
import desktopkit.theme.DesktopKitTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The shelf form keeps a code longer than the typing limit: the Excel file and the add form allow any length. */
@RunWith(AndroidJUnit4::class)
class ShelfFormDialogTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val long = "Çalışma odası sağ üst göz"
    private var saved: Pair<String, String>? = null

    private fun open(code: String) {
        compose.setContent {
            DesktopKitTheme {
                WindowWidth {
                    ShelfFormDialog(
                        title = "Raf",
                        existing = listOf(code),
                        onSave = { c, n -> saved = c to n },
                        onDismiss = {},
                        initialCode = code,
                        renaming = code,
                        focusOnOpen = false,
                    )
                }
            }
        }
    }

    private fun codeField() = compose.onAllNodes(hasSetTextAction()).onFirst()
    private fun noteField() = compose.onAllNodes(hasSetTextAction())[1]

    private fun save() {
        compose.onNodeWithText("Kaydet").performClick()
        compose.waitForIdle()
    }

    private fun describingKeepsTheCode() {
        open(long)
        noteField().performTextInput("Romanlar")
        save()
        assertEquals(long to "Romanlar", saved)
    }

    @Test @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun wideKeepsALongCode() = describingKeepsTheCode()

    @Test @Config(qualifiers = "tr-w411dp-h891dp-hdpi")
    fun phoneKeepsALongCode() = describingKeepsTheCode()

    @Test @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun typingDoesNotGrowALongCodeNorCutIt() {
        open(long)
        codeField().performTextInput("X")
        save()
        assertEquals(long, saved?.first)
    }

    @Test @Config(qualifiers = "tr-w1920dp-h1080dp-mdpi")
    fun aShortCodeStillStopsAtSixteen() {
        open("B1")
        codeField().performTextReplacement("A".repeat(20))
        save()
        assertEquals("A".repeat(16), saved?.first)
    }
}
