package com.hesaplarimdijital.kitapbulucu.store

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookList
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.model.Wishes
import com.hesaplarimdijital.kitapbulucu.xlsx.SpreadsheetException
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxReader
import com.hesaplarimdijital.kitapbulucu.xlsx.XlsxWriter
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import kotlin.random.Random

/**
 * Random work on both files while everything that can go wrong around a write does: the document is
 * left empty or cut short, the write arrives but nobody hears of it, the app is killed at any
 * step, another person saves a book of their own in between. Once the trouble is over each file must
 * hold what the user did exactly once, next to what the others saved.
 */
@RunWith(AndroidJUnit4::class)
class StoreCrashTest {

    @get:Rule
    val folder = TemporaryFolder()

    /** The process dies here: nothing after this point runs. */
    private class Killed : Error()

    private class Docs(private val inner: FakeDocuments, private val random: Random) : Documents by inner {
        /** How often, in a hundred, a call goes wrong; 0 when the trouble is over. */
        var trouble = 0
        private var failNextRead = false
        private fun wrong() = random.nextInt(100) < trouble

        override fun readBytes(uri: Uri, maxBytes: Int): ByteArray {
            if (failNextRead) {
                failNextRead = false
                throw DocumentException(DocumentFailure.IO, "read back failed")
            }
            if (wrong()) when (random.nextInt(3)) {
                0 -> throw Killed()
                1 -> throw DocumentException(DocumentFailure.IO, "offline")
                else -> throw IllegalStateException("provider")
            }
            return inner.readBytes(uri, maxBytes)
        }

        override fun writeBytes(uri: Uri, bytes: ByteArray) {
            if (!wrong()) return inner.writeBytes(uri, bytes)
            when (random.nextInt(7)) {
                0 -> throw DocumentException(DocumentFailure.NO_PERMISSION, "view only")
                1 -> { inner.bytes[uri] = ByteArray(0); throw DocumentException(DocumentFailure.IO, "no space left") }
                2 -> { inner.bytes[uri] = bytes.copyOf(random.nextInt(bytes.size - 22)); throw DocumentException(DocumentFailure.IO, "lost the connection") }
                3 -> { inner.bytes[uri] = bytes.copyOf(random.nextInt(bytes.size - 22)); throw Killed() }
                4 -> { inner.bytes[uri] = bytes; throw Killed() }
                5 -> { inner.bytes[uri] = bytes; throw DocumentException(DocumentFailure.IO, "close failed") }
                else -> { inner.bytes[uri] = bytes; failNextRead = true }
            }
        }
    }

    private class Lists(val library: List<Book>, val wishes: List<Book>)

    private val uris = mapOf(Owner.DAD to Uri.parse("content://test/Babam.xlsx"), Owner.ME to Uri.parse("content://test/Benim.xlsx"))
    private val documents = FakeDocuments()

    private fun links() = FileLinks(ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("crash", Context.MODE_PRIVATE))

    private fun write(owner: Owner, lists: Lists) {
        val sheets = listOfNotNull(BookTable(lists.library).toSheetSpec(owner.label), Wishes.toSheetSpec(BookTable(lists.wishes), Wishes.SHEET_NAME))
        documents.bytes[uris.getValue(owner)] = XlsxWriter.write(sheets)
    }

    private fun read(owner: Owner): Lists? = try {
        val sheets = XlsxReader.read(documents.bytes.getValue(uris.getValue(owner)).inputStream()).sheets
        Lists(
            BookTable.parse(sheets.first { !Wishes.isSheetName(it.name) })!!.table.books,
            sheets.firstOrNull { Wishes.isSheetName(it.name) }?.let { Wishes.parse(it).table.books }.orEmpty(),
        )
    } catch (e: SpreadsheetException) {
        null
    }

    private fun counted(books: List<Book>) = books.groupingBy { it }.eachCount()

    private fun run(seed: Int, othersSave: Boolean) {
        val random = Random(seed)
        val docs = Docs(documents, random)
        val library = folder.root.resolve("library-$seed-$othersSave")
        val titles = listOf("Kar", "Deniz", "Harita", "Fener")
        // every row of a title stands on a shelf of its own, so that it never depends on the order of the rows which one an Add joins
        fun book(step: Int, there: List<Book>): Book {
            val twin = there.filter { it.shelf.isNotEmpty() }.randomOrNull(random).takeIf { random.nextBoolean() }
            return if (twin != null) Book(twin.title, twin.author, twin.shelf, random.nextInt(1, 4), note = listOf("", "not").random(random))
            else Book(titles.random(random), "Yazar", "S$step", random.nextInt(1, 4), note = listOf("", "not").random(random))
        }
        val log = StringBuilder("seed $seed")

        // what each file should hold, worked out without any trouble
        val model = HashMap<Pair<Owner, BookList>, List<Book>>()
        for (owner in Owner.entries) {
            model[owner to BookList.LIBRARY] = listOf(Book("Kar", "Yazar", "A1", 2), Book("Kar", "Yazar", "B2"), Book("Sabit", owner.name))
            model[owner to BookList.WISHES] = listOf(Book("Istek", owner.name))
            write(owner, Lists(model.getValue(owner to BookList.LIBRARY), model.getValue(owner to BookList.WISHES)))
            links().set(owner, uris.getValue(owner), null)
        }
        val others = Owner.entries.associateWith { ArrayList<Book>() }
        val steps = ArrayList<Map<Pair<Owner, BookList>, List<Book>>>() // the model before each step that can be undone

        var alive = false
        fun start() = LibraryStore(
            links(), docs, LibraryCache(library), CoroutineScope(Dispatchers.Unconfined + CoroutineExceptionHandler { _, e -> if (e is Killed) alive = false else throw e }),
            io = Dispatchers.Unconfined, clock = { 1_700_000_000_000L },
        ).also { alive = true; steps.clear(); it.start() }

        fun apply(changes: List<Change>) {
            for (change in changes) {
                val key = change.owner to change.list
                model[key] = ChangeApplier.apply(BookTable(model.getValue(key)), listOf(change), change.list).table.books
            }
        }

        var store = start()
        repeat(14) { step ->
            docs.trouble = 25
            while (!alive) { log.append(" restart"); store = start() }
            val owner = Owner.entries.random(random)
            val other = Owner.entries.first { it != owner }
            val books = store.state(owner).table?.books.orEmpty().filter { it !in others.getValue(owner) }
            val wishes = store.state(owner).wishes?.books.orEmpty()
            val action = random.nextInt(9)
            val changes: List<Change> = when {
                action == 0 -> listOf(Change.Add(owner, book(step, books)))
                action == 1 && books.isNotEmpty() -> listOf(Change.Remove(owner, books.random(random)))
                action == 2 && books.isNotEmpty() -> books.random(random).let { listOf(Change.Edit(owner, it, it.copy(title = "Yeni $step"))) }
                action == 3 && books.isNotEmpty() -> books.random(random).let { listOf(Change.Edit(owner, it, it.copy(copies = random.nextInt(1, 5), note = "n$step"))) }
                action == 4 && books.isNotEmpty() -> books.random(random).let { BookMove.changes(owner, it, other, it.copy(copies = 1, shelf = "T$step"), it.copies - 1) }
                action == 5 -> listOf(Change.Add(owner, Book("Istek $step", "Yazar"), list = BookList.WISHES))
                action == 6 && wishes.isNotEmpty() -> wishes.random(random).let { listOf(Change.Add(owner, Wishes.toLibraryBook(it, null)), Change.Remove(owner, it, list = BookList.WISHES)) }
                else -> emptyList()
            }
            fun brief(b: Book) = "${b.title}/${b.shelf}/${b.copies}/${b.note}"
            fun brief(l: Lists?) = l?.let { it.library.map(::brief).toString() + it.wishes.map { w -> w.title } }
            log.append("\n$step $owner $action " + changes.map { c -> when (c) { is Change.Add -> "${c.owner}+${c.list}${brief(c.book)}"; is Change.Remove -> "${c.owner}-${c.list}${brief(c.before)}"; is Change.Edit -> "${c.owner}~${brief(c.before)}>${brief(c.after)}" } })
            if (changes.isNotEmpty()) {
                val before = HashMap(model)
                if (store.submitAll(changes, "$step")) {
                    apply(changes)
                    steps.add(before)
                }
            } else if (action >= 7 && store.canUndo && steps.isNotEmpty()) {
                log.append(" undo")
                model.putAll(steps.removeAt(steps.size - 1))
                store.undo()
            } else {
                store.refresh()
            }
            log.append("\n     DAD=${brief(read(Owner.DAD))} ME=${brief(read(Owner.ME))} pend=${store.pendingChanges(Owner.DAD).size},${store.pendingChanges(Owner.ME).size} alive=$alive")
            if (othersSave && random.nextInt(3) == 0) read(owner)?.let { lists ->
                val theirs = Book("Baskasinin $step", owner.name)
                others.getValue(owner).add(theirs)
                write(owner, Lists(lists.library + theirs, lists.wishes))
                log.append(" saved by others")
            }
        }
        docs.trouble = 0
        if (!alive) store = start()
        store.refresh()
        store.refresh()
        for (owner in Owner.entries) {
            val file = read(owner)!!
            val message = "$log\n$owner write=${store.state(owner).writeFailure}"
            assertEquals(message, 0, store.pendingChanges(owner).size)
            assertEquals(message, counted(model.getValue(owner to BookList.LIBRARY) + others.getValue(owner)), counted(file.library))
            assertEquals(message, counted(model.getValue(owner to BookList.WISHES)), counted(file.wishes))
            assertEquals(message, file.library, store.state(owner).table!!.books)
        }
    }

    @Test
    fun everyChangeLandsExactlyOnce() {
        for (seed in 1..RUNS) run(seed, othersSave = false)
    }

    @Test
    fun whatOthersSaveInBetweenStays() {
        for (seed in 1..RUNS) run(seed, othersSave = true)
    }

    private companion object {
        /** Enough to find the usual mistakes in a few seconds; 5,000 of each passed when the journal was written. */
        const val RUNS = 150
    }
}
