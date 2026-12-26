package com.hesaplarimdijital.kitapbulucu.ui

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import desktopkit.theme.DesktopKitTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Deleting several books at once: one question that names them, one step to undo. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "tr-w1280dp-h800dp-mdpi")
class BookActionsDeleteManyTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private val books = listOf(
        Book("Sefil Fenerciler", "Halit Oruç", "A1", 3),
        Book("Çatıdaki Rasathane", "Ayşe İnce", "C2"),
        Book("Mavi Defter", "Nur Akın", "D4"),
        Book("Sessiz Harita", "Leyla Umut", "1"),
        Book("Kar Tanesi", "Orhan Pamir", "B2"),
    )

    private lateinit var store: LibraryStore
    private lateinit var actions: BookActions

    private fun open() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val documents = FakeDocuments()
        val links = FileLinks(context.getSharedPreferences("many-links", Context.MODE_PRIVATE))
        for (owner in Owner.entries) {
            val uri = Uri.parse("content://test/${owner.name}.xlsx")
            documents.bytes[uri] = XlsxWriter.write(listOf(BookTable(books).toSheetSpec(owner.label)))
            links.set(owner, uri, "${owner.name}.xlsx")
        }
        store = LibraryStore(links, documents, LibraryCache(folder.root), CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).also { it.start() }
        val settings = AppSettings(context.getSharedPreferences("many-app", Context.MODE_PRIVATE)).also { it.updateMe(Owner.ME) }
        actions = BookActions(store, settings, context.resources) { _, _ -> }
        compose.setContent { DesktopKitTheme { WindowWidth { actions.Dialogs() } } }
    }

    private fun titles(owner: Owner) = store.state(owner).table!!.books.map { it.title }
    private fun delete(owner: Owner, chosen: List<Book>) = compose.runOnUiThread { actions.deleteMany(owner, chosen) }
    private fun says(part: String) = compose.onNodeWithText(part, substring = true).assertIsDisplayed()
    private fun silentAbout(part: String) = assertTrue(compose.onAllNodesWithText(part, substring = true).fetchSemanticsNodes().isEmpty())
    private fun click(label: String) {
        compose.onNodeWithText(label).performClick()
        compose.waitForIdle()
    }

    @Test
    fun oneQuestionOneStep() {
        open()
        delete(Owner.ME, books.take(4))
        says("4 kitap silinsin mi?")
        says("“Sefil Fenerciler”, “Çatıdaki Rasathane”, “Mavi Defter” ve 1 kitap daha Barış'ın listesinden silinir.")
        says("Birden çok kopyası olan kitapların bütün kopyaları silinir.")
        silentAbout("yine de değiştirilsin mi")
        click("Sil")
        assertEquals(listOf("Kar Tanesi"), titles(Owner.ME))
        assertEquals("4 kitap silindi", store.lastStep.value!!.label)
        assertEquals(0, store.pendingChanges(Owner.ME).size) // the file was written
        compose.runOnUiThread { store.undo() }
        assertEquals(books.toSet(), store.state(Owner.ME).table!!.books.toSet())
        assertEquals(false, store.canUndo)
    }

    @Test
    fun theOtherPersonsListWarns() {
        open()
        delete(Owner.DAD, books.subList(1, 3))
        says("“Çatıdaki Rasathane” ve “Mavi Defter” MKE'nin listesinden silinir.")
        says("Bu MKE'nin listesi, yine de değiştirilsin mi?")
        silentAbout("kopya")
        click("Vazgeç")
        assertEquals(books.size, titles(Owner.DAD).size)
        assertEquals(null, store.lastStep.value)
    }

    @Test
    fun theWholeListCanGoAndComeBack() {
        open()
        delete(Owner.ME, books)
        click("Sil")
        assertEquals(emptyList<String>(), titles(Owner.ME))
        assertEquals(0, store.pendingChanges(Owner.ME).size)
        compose.runOnUiThread { store.undo() }
        assertEquals(books, store.state(Owner.ME).table!!.books)
    }

    @Test
    fun oneBookIsAskedAsUsual() {
        open()
        delete(Owner.ME, books.take(1))
        says("“Sefil Fenerciler” silinsin mi?")
        says("Bir kopyayı sil (2 kalır)")
    }
}
