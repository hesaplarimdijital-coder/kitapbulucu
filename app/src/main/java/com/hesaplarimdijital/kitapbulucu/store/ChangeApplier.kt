package com.hesaplarimdijital.kitapbulucu.store

import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookList
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Shelves
import com.hesaplarimdijital.kitapbulucu.model.Wishes
import com.hesaplarimdijital.kitapbulucu.text.Fold
import com.hesaplarimdijital.kitapbulucu.text.TurkishText

/**
 * Applies pending changes to a table freshly read from the file (ARCHITECTURE 7). Rows have no
 * lasting identity, so a change finds its row first exactly (every field equal) and then
 * loosely (same title, author and signed mark, ignoring case, Turkish letters and spacing; of
 * several such rows the one most like it).
 *
 * - Add: folds into a loose match that can be the same copy ([canFold]): the copies are added, empty
 *   fields are filled and a note is put behind the row's own, but nothing the row holds is replaced.
 *   The same book on another shelf or in another edition is appended as a row of its own.
 *   An appended book takes the shape of this file's own columns ([fit]).
 *   A row undo puts back ([Change.Add.headings]) is always a row of its own.
 * - Edit: the exact row, else the loose one, takes only the fields the user changed; when
 *   neither is there the edited book is appended, so the user's work is not lost.
 * - Remove: the exact row, else the loose one, goes; when neither is there nothing happens
 *   and the change is reported as already gone.
 * - Copies someone else added to a loose row meanwhile are theirs: a Remove takes out only as many
 *   as the row had when it was made, and a changed count is applied as a difference.
 *
 * On the to-buy list ([BookList.WISHES]) a row is found by title and author alone, and an Add of
 * a wish that is already there changes nothing: wanting a book twice is wanting it once. A wish
 * undo puts back becomes a row of its own unless one just like it is there.
 */
object ChangeApplier {

    enum class Outcome { APPLIED, MERGED_INTO_EXISTING, EDITED_LOOSE_MATCH, ADDED_INSTEAD_OF_EDIT, ALREADY_GONE, REMOVED_SOME }

    class Note(val change: Change, val outcome: Outcome)

    class Result(val table: BookTable, val notes: List<Note>) {
        /** Notes worth telling the user: a change that did not land exactly as made. */
        val surprises: List<Note> get() = notes.filter { it.outcome != Outcome.APPLIED }
    }

    /** Applies [changes], all of them made to [list], to that list's [table]. */
    fun apply(table: BookTable, changes: List<Change>, list: BookList = BookList.LIBRARY): Result {
        val headers = ArrayList(table.extraHeaders)
        val placed = changes.map { if (it is Change.Add && it.headings != null) it.copy(book = Wishes.place(it.book, it.headings, headers)) else it }
        val rows = Rows(table.books, headers.size, list)
        val notes = changes.mapIndexed { i, change -> Note(change, rows.apply(placed[i])) }
        // a row put back may bring back a column that had left the file: every row gets a cell for it
        val books = if (headers.size > table.extraHeaders.size) rows.books.map { fit(it, headers.size) } else rows.books
        // a row left without anything (a shelf with no book, moved "unshelved") would not read back, and nothing could be written any more
        return Result(BookTable(books.filterNot { it.isBlank }, headers), notes)
    }

    /** The result of applying [changes] as the screens should show it before the file is written. */
    fun preview(table: BookTable?, changes: List<Change>, list: BookList = BookList.LIBRARY): BookTable? =
        if (table == null || changes.isEmpty()) table else apply(table, changes, list).table

    /**
     * The rows being changed, with every row's identity worked out once and counted, so that a
     * merge of thousands of new books stays linear: a book whose identity is not there yet is
     * appended without a search. Until a row is removed the rows of each identity are also kept
     * by position, so thousands of edits (a shelf renamed, titles fixed) find their rows at once;
     * after a removal shifts the positions, rows are looked for one by one again.
     */
    internal class Rows(source: List<Book>, private val extraColumns: Int? = null, private val list: BookList = BookList.LIBRARY) {
        val books = ArrayList(source)
        private val ids = source.mapTo(ArrayList(source.size)) { identity(it) }
        private val counts = HashMap<String, Int>().apply { ids.forEach { put(it, getOrDefault(it, 0) + 1) } }
        /** Ascending row positions per identity; built on the first search, dropped for good by a removal. */
        private var byId: HashMap<String, ArrayList<Int>>? = null
        private var removed = false

        private fun identity(book: Book): String = if (list == BookList.WISHES) Wishes.key(book) else ChangeApplier.identity(book)

        private fun has(id: String) = counts.getOrDefault(id, 0) > 0

        private fun positions(): HashMap<String, ArrayList<Int>>? {
            if (removed) return null
            return byId ?: HashMap<String, ArrayList<Int>>(ids.size * 2).also { map ->
                ids.forEachIndexed { i, id -> map.getOrPut(id) { ArrayList(1) }.add(i) }
                byId = map
            }
        }

        /** The rows with this identity, in order. */
        private fun rowsOf(id: String): List<Int> {
            if (!has(id)) return emptyList()
            return positions()?.get(id) ?: ids.indices.filter { ids[it] == id }
        }

        /** The row with [book]'s identity, or -1; of several library rows the first of those most like it. */
        fun loose(book: Book): Int = mostLike(book, rowsOf(identity(book)))

        private fun mostLike(book: Book, rows: List<Int>): Int = when {
            rows.isEmpty() -> -1
            rows.size == 1 || list == BookList.WISHES -> rows[0]
            else -> rows.maxBy { likeness(books[it], book) }
        }

        /** The row an Add of [book] would go into, or -1 when it would become a row of its own. */
        fun foldTarget(book: Book): Int {
            if (list == BookList.WISHES) return loose(book)
            val shaped = shaped(book)
            return mostLike(shaped, rowsOf(identity(book)).filter { canFold(books[it], shaped) })
        }

        /** [book] as a row of this table. */
        fun shaped(book: Book): Book = if (extraColumns == null) book else fit(book, extraColumns)

        /** The first row equal to [book] in every field, or -1. */
        fun exact(book: Book): Int {
            val id = identity(book)
            if (!has(id)) return -1
            val known = positions()
            if (known != null) {
                for (i in known[id].orEmpty()) if (books[i] == book) return i
                return -1
            }
            for (i in ids.indices) if (ids[i] == id && books[i] == book) return i
            return -1
        }

        fun apply(change: Change): Outcome = when (change) {
            is Change.Add -> add(change.book, putBack = change.headings != null)
            is Change.Edit -> edit(change.before, change.after)
            is Change.Remove -> remove(change.before)
        }

        private fun append(book: Book) {
            val id = identity(book)
            books.add(shaped(book))
            ids.add(id)
            counts[id] = counts.getOrDefault(id, 0) + 1
            byId?.getOrPut(id) { ArrayList(1) }?.add(ids.size - 1)
        }

        private fun set(index: Int, book: Book) {
            val old = ids[index]
            val id = identity(book)
            books[index] = book
            if (old != id) {
                counts[old] = counts.getOrDefault(old, 1) - 1
                ids[index] = id
                counts[id] = counts.getOrDefault(id, 0) + 1
                byId?.let { map ->
                    val previous = map[old]
                    val was = previous?.binarySearch(index) ?: -1
                    if (was >= 0) previous!!.removeAt(was)
                    val list = map.getOrPut(id) { ArrayList(1) }
                    val at = list.binarySearch(index)
                    list.add(if (at < 0) -at - 1 else at, index)
                }
            }
        }

        private fun removeAt(index: Int) {
            val old = ids.removeAt(index)
            books.removeAt(index)
            removed = true
            byId = null
            counts[old] = counts.getOrDefault(old, 1) - 1
        }

        private fun add(book: Book, putBack: Boolean): Outcome {
            val index = when {
                !putBack -> foldTarget(book)
                list == BookList.WISHES -> exact(book)
                else -> -1
            }
            if (index < 0) {
                append(book)
                return Outcome.APPLIED
            }
            if (list == BookList.WISHES) return Outcome.APPLIED // already on the list, as asked
            set(index, folded(books[index], shaped(book)))
            return Outcome.MERGED_INTO_EXISTING
        }

        private fun edit(before: Book, after: Book): Outcome {
            val exact = exact(before)
            if (exact >= 0) {
                set(exact, after)
                return Outcome.APPLIED
            }
            val loose = loose(before)
            if (loose >= 0) {
                set(loose, changedFields(books[loose], before, after))
                return Outcome.EDITED_LOOSE_MATCH
            }
            append(after)
            return Outcome.ADDED_INSTEAD_OF_EDIT
        }

        private fun remove(before: Book): Outcome {
            val exact = exact(before)
            if (exact >= 0) {
                removeAt(exact)
                return Outcome.APPLIED
            }
            val loose = loose(before)
            if (loose >= 0) {
                val row = books[loose]
                if (row.copies > before.copies) {
                    set(loose, row.copy(copies = row.copies - before.copies))
                    return Outcome.REMOVED_SOME
                }
                removeAt(loose)
                return Outcome.APPLIED
            }
            return Outcome.ALREADY_GONE
        }
    }

    /**
     * [book] with one cell per unknown column of the file it goes into; a row of another shape would not
     * read back as written, and the file could not be written at all. Too few cells are filled up with blanks. With
     * too many nobody knows which heading each belonged to, so none is put under a wrong one.
     */
    private fun fit(book: Book, columns: Int): Book = when {
        book.extra.size == columns -> book
        book.extra.size < columns -> book.copy(extra = book.extra + List(columns - book.extra.size) { "" })
        else -> book.copy(extra = List(columns) { "" })
    }

    /**
     * [current] with only the fields that differ between [before] and [after] replaced. The count goes up or
     * down by the difference (never below 1), so a copy added by someone else meanwhile stays counted.
     */
    fun changedFields(current: Book, before: Book, after: Book): Book = current.copy(
        title = if (after.title != before.title) after.title else current.title,
        author = if (after.author != before.author) after.author else current.author,
        shelf = if (after.shelf != before.shelf) after.shelf else current.shelf,
        copies = (current.copies.toLong() + after.copies - before.copies).coerceIn(1, Int.MAX_VALUE.toLong()).toInt(),
        signed = if (after.signed != before.signed) after.signed else current.signed,
        publisher = if (after.publisher != before.publisher) after.publisher else current.publisher,
        year = if (after.year != before.year) after.year else current.year,
        isbn = if (after.isbn != before.isbn) after.isbn else current.isbn,
        note = if (after.note != before.note) after.note else current.note,
        // cell by cell; when a column came or went meanwhile nobody knows which cell is meant, and the row keeps its own
        extra = if (after.extra.size != before.extra.size || current.extra.size != before.extra.size) current.extra
        else current.extra.mapIndexed { i, cell -> if (after.extra[i] != before.extra[i]) after.extra[i] else cell },
    )

    /** The row of [books] that adding [book] would raise the count of, or null when it would become a row of its own. */
    fun foldsInto(books: List<Book>, book: Book): Book? = Rows(books).run { foldTarget(book).takeIf { it >= 0 }?.let { this.books[it] } }

    /**
     * True when [incoming], a book with [row]'s identity, can be another copy of what [row] describes:
     * shelf, publisher, year, ISBN and the file's own columns say the same or one of the two says nothing.
     * Otherwise one row could not hold what both say.
     */
    private fun canFold(row: Book, incoming: Book): Boolean =
        agree(Shelves.key(row.shelf), Shelves.key(incoming.shelf)) && agree(flat(row.publisher), flat(incoming.publisher)) &&
            agree(flat(row.year), flat(incoming.year)) && agree(isbn(row.isbn), isbn(incoming.isbn)) &&
            row.extra.zip(incoming.extra).all { (a, b) -> agree(flat(a), flat(b)) }

    private fun agree(a: String, b: String) = a.isEmpty() || b.isEmpty() || a == b

    private fun flat(text: String) = Fold.ascii(TurkishText.squeeze(text))

    private fun isbn(text: String) = flat(text).filter { it.isLetterOrDigit() }

    /** [row] with [incoming]'s copies counted, its empty fields filled and a note of its own put behind the row's. */
    fun folded(row: Book, incoming: Book): Book = row.copy(
        copies = (row.copies.toLong() + incoming.copies).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), // a count below 1 would not read back
        shelf = row.shelf.ifBlank { incoming.shelf },
        publisher = row.publisher.ifBlank { incoming.publisher },
        year = row.year.ifBlank { incoming.year },
        isbn = row.isbn.ifBlank { incoming.isbn },
        note = when {
            row.note.isBlank() -> incoming.note
            incoming.note.isBlank() || incoming.note == row.note || incoming.note in row.note.split("; ") -> row.note
            else -> row.note + "; " + incoming.note
        },
        extra = row.extra.mapIndexed { i, cell -> cell.ifBlank { incoming.extra.getOrNull(i).orEmpty() } },
    )

    /** How many of the fields that tell two rows of one book apart are the same. */
    private fun likeness(a: Book, b: Book): Int = listOf(
        Shelves.key(a.shelf) == Shelves.key(b.shelf), a.publisher == b.publisher, a.year == b.year, a.isbn == b.isbn,
        a.note == b.note, a.copies == b.copies, a.extra == b.extra,
    ).count { it }

    /** Title, author and signed mark, flattened: what makes two rows "the same book". */
    fun identity(book: Book): String =
        Fold.ascii(TurkishText.squeeze(book.title)) + "\u0000" + Fold.ascii(TurkishText.squeeze(book.author)) + "\u0000" + (if (book.signed) "1" else "0")
}
