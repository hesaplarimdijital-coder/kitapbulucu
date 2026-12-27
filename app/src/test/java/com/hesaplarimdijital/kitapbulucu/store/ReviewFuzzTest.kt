package com.hesaplarimdijital.kitapbulucu.store

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.importing.MergePlan
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookList
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.model.Wishes
import com.hesaplarimdijital.kitapbulucu.xlsx.SheetSpec
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxReader
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import kotlin.random.Random

/** Random ordinary work next to random ordinary edits of the same files in Excel; written by the review of 1.5.0. */
@RunWith(AndroidJUnit4::class)
class ReviewFuzzTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val uris = mapOf(Owner.DAD to Uri.parse("content://test/Babam.xlsx"), Owner.ME to Uri.parse("content://test/Benim.xlsx"))
    private val documents = FakeDocuments()
    private var now = 1_700_000_000_000L
    private fun links() = FileLinks(ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("reviewfuzz", Context.MODE_PRIVATE))
    private fun store(name: String) =
        LibraryStore(links(), documents, LibraryCache(folder.root.resolve(name)), CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined, clock = { now += 61_000; now })

    private fun sheets(owner: Owner) = XlsxReader.read(documents.bytes.getValue(uris.getValue(owner)).inputStream()).sheets
    private fun tokens(): Set<String> = Owner.entries.flatMap { sheets(it) }.flatMap { it.rows }.flatten().flatMap { TOKEN.findAll(it).map { m -> m.value } }.toSet()

    /** Somebody works on the file in Excel. The library's cells keep their tokens; only the shape around them changes. */
    private fun excel(owner: Owner, random: Random, step: Int, extras: Boolean): String {
        val all = sheets(owner).map { it.name to it.rows.map { r -> r.toMutableList() }.toMutableList() }.toMutableList()
        val (name, rows) = all.first { !Wishes.isSheetName(it.first) && it.second.any { row -> row.firstOrNull() == "Kitap Adı" } }
        val width = rows.maxOf { it.size }
        rows.forEach { while (it.size < width) it.add("") }
        val kind = random.nextInt(if (extras) 10 else 4)
        when (kind) {
            0 -> rows.add(MutableList(width) { "" }.also { it[0] = "Excel $step"; it[8] = "T${step}x" })
            1 -> rows.add(random.nextInt(1, rows.size + 1), MutableList(width) { "" })
            2 -> if (rows.size > 2) rows[random.nextInt(1, rows.size)].let { it[3] = "${(it[3].toIntOrNull() ?: 1) + 1}" }
            3 -> if (rows.size > 2) rows[random.nextInt(1, rows.size)].let { it[2] = "E$step" }
            4 -> { val at = random.nextInt(9, width + 1); rows.forEachIndexed { i, r -> r.add(at, if (i == 0) "Sütun$step" else "") } }
            5 -> rows[random.nextInt(0, rows.size)].add("yan$step")
            6 -> if (width > 9) { val at = random.nextInt(9, width); if (rows.none { TOKEN.containsMatchIn(it[at]) }) rows.forEach { it.removeAt(at) } }
            7 -> if (width > 9 && rows.size > 1) rows[random.nextInt(1, rows.size)].let { it[random.nextInt(9, width)] = "h$step" }
            8 -> all.add(0, "Sayfa$step" to mutableListOf(mutableListOf("notlar $step")))
            9 -> all[all.indexOfFirst { it.first == name }] = "Liste$step" to rows
        }
        documents.bytes[uris.getValue(owner)] = XlsxWriter.write(all.map { SheetSpec.plain(it.first, it.second) })
        return "excel$kind"
    }

    private fun run(seed: Int, undo: Boolean): String? {
        val random = Random(seed)
        val columns = mapOf(Owner.DAD to listOf("Dil", ""), Owner.ME to listOf("Dil", "Cilt"))
        for (owner in Owner.entries) {
            val books = listOf(
                Book("Kar", "Yazar", "A1", 2, note = "T${owner}1", extra = listOf("tr", "")), Book("Kar", "Yazar", "B2", note = "T${owner}2", extra = listOf("", "x")),
                Book("Deniz", "Yazar", "", 3, note = "T${owner}3", extra = listOf("", "")), Book("Harita", "Yazar", "", note = "T${owner}4", extra = listOf("en", "y")),
            )
            val name = "Ev"
            documents.bytes[uris.getValue(owner)] = XlsxWriter.write(listOfNotNull(BookTable(books, columns.getValue(owner)).toSheetSpec(name), Wishes.toSheetSpec(BookTable(listOf(Book("Istek", note = "T${owner}5"))), Wishes.SHEET_NAME)))
            links().set(owner, uris.getValue(owner), null)
            links().setSheetName(owner, name)
        }
        val log = StringBuilder("seed $seed undo $undo")
        var store = store("s$seed$undo").also { it.start() }
        val gone = HashSet<String>() // tokens the user deleted, or that an undo may have taken back
        var counter = 0
        repeat(16) { step ->
            val owner = Owner.entries.random(random)
            val other = Owner.entries.first { it != owner }
            fun all() = Owner.entries.flatMap { (store.state(it).table?.books.orEmpty() + store.state(it).wishes?.books.orEmpty()) }.flatMap { b -> TOKEN.findAll(b.note).map { it.value } }.toSet()
            val table = store.state(owner).table!!
            val books = table.books
            val action = random.nextInt(13)
            log.append("\n$step $owner a$action")
            when (action) {
                0 -> store.submit(Change.Add(owner, Book(listOf("Kar", "Deniz", "Yeni").random(random), "Yazar", listOf("", "A1").random(random), note = "Tn${counter++}", extra = table.extraHeaders.map { "" })), "s")
                1 -> if (books.isNotEmpty()) books.random(random).let { b -> TOKEN.findAll(b.note).forEach { gone.add(it.value) }; store.submit(Change.Remove(owner, b), "s") }
                2 -> if (books.isNotEmpty()) books.random(random).let { store.submit(Change.Edit(owner, it, it.copy(shelf = "R$step", copies = random.nextInt(1, 4))), "s") }
                // a row without a title is left out: ReviewStoreTest.movingARowWithNothingButAShelfDoesNotBlockTheOtherList
                3, 4 -> books.filter { it.title.isNotEmpty() }.randomOrNull(random)?.let { b ->
                    val n = random.nextInt(1, b.copies + 1)
                    val extra = BookMove.fitExtra(b.extra, table.extraHeaders, store.state(other).table!!.extraHeaders).extra
                    store.submitAll(BookMove.changes(owner, b, other, b.copy(copies = n, shelf = "", extra = extra), b.copies - n), "s")
                }
                5 -> store.submit(Change.Add(owner, Book("Istek $step", note = "Tw${counter++}"), list = BookList.WISHES), "s")
                6 -> store.state(owner).wishes!!.books.randomOrNull(random)?.let { w -> store.submitAll(listOf(Change.Add(owner, Wishes.toLibraryBook(w, table)), Change.Remove(owner, w, list = BookList.WISHES)), "s") }
                7 -> if (undo && store.canUndo) { val had = all(); store.undo(); gone.addAll(had - all()) }
                8 -> store = store("s$seed$undo").also { it.start() }
                else -> { log.append(" " + excel(owner, random, step, extras = true)); store.refresh() }
            }
            for (o in Owner.entries) store.state(o).let { s ->
                if (s.writeFailure != null || s.failure != null || store.pendingChanges(o).isNotEmpty()) return "$log\n  STUCK $o write=${s.writeFailure} load=${s.failure} headers=${s.table?.extraHeaders} pending=${store.pendingChanges(o)}"
            }
            val missing = (Owner.entries.flatMap { o -> (1..5).map { "T$o$it" } } + (0 until counter).flatMap { listOf("Tn$it", "Tw$it") }).toSet().let { every -> every.filter { it in ever(it) } } - tokens() - gone
            if (missing.isNotEmpty()) return "$log\n  LOST $missing"
        }
        return null
    }

    private val seen = HashSet<String>()
    private fun ever(token: String): Set<String> { seen.addAll(tokens()); return if (token in seen) setOf(token) else emptySet() }

    private fun report(undo: Boolean) {
        val failures = ArrayList<String>()
        for (seed in 1..RUNS) { seen.clear(); run(seed, undo)?.let(failures::add) }
        assertTrue("${failures.size} of $RUNS\n" + failures.take(2).joinToString("\n\n"), failures.isEmpty())
    }

    @Test fun ordinaryWorkNextToExcelNeverStopsTheListNorLosesABook() = report(undo = false)
    @Test fun undoNextToExcelNeverStopsTheListNorLosesABook() = report(undo = true)

    /** Whatever is pasted into the fields, the list is written and shows what the file holds. */
    @Test
    fun anyPastedTextIsWritten() {
        val random = Random(7)
        val pieces = listOf(
            "_x000D_", "_x005F_", "_", "x000D_", "\r\n", "\r", "\n", "\t", "\u00A0", "\u2028", "\u0085", "\u200B", "\uFEFF", "\u0301", "\u0007", "\uD83D\uDCDA", "\uD83D", "\uDCDA", "\uFFFF", "\uFFFE",
            "<", ">", "&", "&amp;", "\"", "'", "]]>", "<![CDATA[", "Kitap", "Yazar", "Adet", "Evet", "İmzalı", "Not", "Raf", " ", "=1+1", "0", "1E5", "İ", "ı", "ﬁ", "ß", "\u001C", "\u3000", "; ",
        )
        fun text() = List(random.nextInt(0, 4)) { pieces.random(random) }.joinToString("")
        documents.bytes[uris.getValue(Owner.DAD)] = XlsxWriter.write(listOf(BookTable(listOf(Book("Kar", extra = listOf("a", "b"))), listOf("Dil", "")).toSheetSpec("Babam")))
        links().set(Owner.DAD, uris.getValue(Owner.DAD), null)
        val store = store("paste").also { it.start() }
        repeat(400) { i ->
            val title = text().ifEmpty { "x" }
            if (LibraryStore.tidy(Book(title)).title.isBlank()) return@repeat // the forms ask for a title
            val columns = store.state(Owner.DAD).table!!.extraHeaders.size
            val wish = random.nextInt(4) == 0
            val book = Book(title, text(), text(), random.nextInt(1, 5), random.nextBoolean(), text(), text(), text(), text(), List(columns) { text() })
            if (wish) store.submit(Change.Add(Owner.DAD, book.copy(extra = emptyList()), list = BookList.WISHES)) else store.submit(Change.Add(Owner.DAD, book))
            val state = store.state(Owner.DAD)
            assertEquals("$i ${escaped(book)}", null, state.writeFailure)
            if (i % 40 == 39) for (b in state.table!!.books.drop(3)) store.submit(Change.Remove(Owner.DAD, b))
        }
    }

    private fun escaped(book: Book) = book.toString().map { if (it.code in 32..126) it.toString() else "\\u%04x".format(it.code) }.joinToString("")

    /** Merging a file twice changes nothing the second time, and the first time no row and no copy of the list goes. */
    @Ignore("R-8")
    @Test
    fun aMergeKeepsEverythingAndIsDoneOnce() {
        val failures = ArrayList<String>()
        for (seed in 1..4000) {
            val random = Random(seed)
            fun books(n: Int) = List(n) {
                Book(listOf("Kar", "Kırmızı Kedi", "KAR", "Suç ve Ceza").random(random), listOf("Yazar", "").random(random), listOf("", "A1", "B2").random(random), random.nextInt(1, 4), random.nextInt(4) == 0, listOf("", "Can", "YKY").random(random), note = listOf("", "n1", "n2").random(random))
            }
            val list = books(random.nextInt(0, 5))
            val file = BookTable(books(random.nextInt(1, 5)))
            fun merge(current: List<Book>): Pair<List<Book>, MergePlan.Result> {
                val plan = MergePlan.plan(Owner.ME, current, file)
                val (changes, result) = MergePlan.changes(plan, MergePlan.Choices(sameBook = plan.ambiguous.associate { it.key to false }))!!
                return ChangeApplier.apply(BookTable(current), changes).table.books to result
            }
            val (after, _) = merge(list)
            fun copies(books: List<Book>) = books.groupingBy { ChangeApplier.identity(it) }.fold(0) { n, b -> n + b.copies }
            fun titles(books: List<Book>) = books.groupingBy { ChangeApplier.identity(it.copy(signed = false)) }.fold(0) { n, b -> n + b.copies }
            val had = titles(list); val has = titles(after); val wanted = titles(file.books)
            val lost = had.filter { (k, n) -> (has[k] ?: 0) < n } + wanted.filter { (k, n) -> (has[k] ?: 0) < n }
            val tooMany = has.filter { (k, n) -> n > (had[k] ?: 0) + (wanted[k] ?: 0) }
            val (again, second) = merge(after)
            val problem = when {
                lost.isNotEmpty() -> "LOST $lost"
                after.size < list.size -> "ROWS"
                tooMany.isNotEmpty() -> "MANY $tooMany"
                copies(again) != copies(after) -> "TWICE $second"
                else -> null
            }
            if (problem != null) failures.add("seed $seed $problem\n list ${list.map(::brief)}\n file ${file.books.map(::brief)}\n after ${after.map(::brief)}\n again ${again.map(::brief)}")
        }
        assertTrue("${failures.size}\n" + failures.take(3).joinToString("\n"), failures.isEmpty())
    }

    private fun brief(b: Book) = "${b.title}|${b.author}|${b.shelf}|${b.copies}|${if (b.signed) "S" else ""}|${b.publisher}|${b.note}"

    private companion object {
        const val RUNS = 50 // 2 x 1,500 passed
        val TOKEN = Regex("T(DAD|ME)\\d|T[nw]\\d+")
    }
}
