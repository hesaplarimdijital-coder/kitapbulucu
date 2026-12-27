package com.hesaplarimdijital.kitapbulucu.ui.wishes

import android.content.Context
import android.net.Uri
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.model.Wishes
import com.hesaplarimdijital.kitapbulucu.store.AppSettings
import com.hesaplarimdijital.kitapbulucu.store.FakeDocuments
import com.hesaplarimdijital.kitapbulucu.store.FileLinks
import com.hesaplarimdijital.kitapbulucu.store.LibraryCache
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.xlsx.SheetSpec
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.io.File

/** Two made-up workbooks, each with a library and a to-buy list. The device is mine (Barış). */
object WishFixtures {
    private val dadBooks = listOf(
        Book("Hâlâ Bekleyen Mektup", "Şükrü Ilgaz", "C2"),
        Book("Çatıdaki Rasathane", "Ayşe İnce"),
        Book("Rüzgârlı Kasaba", "Selim Toprak", "A1", publisher = "Can Yayınları"),
    )
    private val myBooks = listOf(
        Book("Çatıdaki Rasathane", "Ayşe İnce", "1B"),
        Book("Mavi Defter", "Nur Akın", "3C", publisher = "Kuyu & Kalem"),
    )

    /** My to-buy list: one book the father has, one both have, a long title, one without an author. */
    val myWishes = listOf(
        Book("Yağmurdan Sonra", "Deniz Yalın", publisher = "Can Yayınları", note = "Ece önerdi"),
        Book("Hâlâ Bekleyen Mektup", "Şükrü Ilgaz", publisher = "İş Matbaası", note = "Kendi kopyam olsun"),
        Book("Ilgın Ağacının Altında Geçen Uzun Bir Yazın Hiç Bitmeyen Hikâyesi", "Ferit Ağaoğlu"),
        Book("Çatıdaki Rasathane", "Ayşe İnce"),
        Book("İstasyon", note = "İkinci el de olur"),
        Book("Zeytin Defteri", "Leyla Umut", publisher = "Kuyu & Kalem"),
    )
    private val dadWishes = listOf(Book("Mavi Defter", "Nur Akın"), Book("Eski Harita", "Cemal Aykut", note = "2. cilt"))

    private fun workbook(sheet: String, books: List<Book>, wishes: List<Book>?): ByteArray = XlsxWriter.write(
        listOfNotNull(BookTable(books).toSheetSpec(sheet), wishes?.let { Wishes.toSheetSpec(BookTable(it), Wishes.SHEET_NAME) }),
    )

    /** [mine] null: my file has no such sheet yet. [myFile] replaces the whole file of mine. */
    fun store(context: Context, name: String, mine: List<Book>? = myWishes, myFile: Pair<String, ByteArray>? = null): LibraryStore {
        val documents = FakeDocuments()
        val dad = Uri.parse("content://test/Babam.xlsx")
        val myName = myFile?.first ?: "Benim.xlsx"
        val me = Uri.parse("content://test/$myName")
        documents.bytes[dad] = workbook("Babam", dadBooks, dadWishes)
        documents.bytes[me] = myFile?.second ?: workbook("Benim", myBooks, mine)
        val links = FileLinks(context.getSharedPreferences("$name-links", Context.MODE_PRIVATE))
        links.set(Owner.DAD, dad, "Babam.xlsx")
        links.set(Owner.ME, me, myName)
        val cache = LibraryCache(File(context.cacheDir, "$name-library"))
        return LibraryStore(links, documents, cache, CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined).also { it.start() }
    }

    /** My workbook with something typed above the column names: the wishes can be read, but not written back. */
    fun lockedWorkbook(): ByteArray = XlsxWriter.write(
        listOf(
            BookTable(myBooks).toSheetSpec("Benim"),
            SheetSpec(Wishes.SHEET_NAME, header = listOf("Kitapçı için", ""), rows = listOf(listOf("Kitap Adı", "Yazar"), listOf("İstasyon", "Nur Akın"))),
        ),
    )

    fun settings(context: Context, name: String): AppSettings =
        AppSettings(context.getSharedPreferences("$name-app", Context.MODE_PRIVATE)).also { it.updateMe(Owner.ME) }
}
