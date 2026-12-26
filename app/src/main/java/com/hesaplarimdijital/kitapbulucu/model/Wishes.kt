package com.hesaplarimdijital.kitapbulucu.model

import com.hesaplarimdijital.kitapbulucu.text.Fold
import com.hesaplarimdijital.kitapbulucu.text.TurkishText
import com.hesaplarimdijital.kitapbulucu.xlsx.Sheet
import com.hesaplarimdijital.kitapbulucu.xlsx.SheetSpec

/** The two lists each person's workbook can hold: the books they own and the books they want to buy. */
enum class BookList { LIBRARY, WISHES }

/**
 * The "Alınacaklar" (to-buy) list: a second sheet in each person's own workbook (ARCHITECTURE 4).
 * A wish is a [Book] of which only title, author, publisher and note are used; shelf, copies,
 * signed mark, year and ISBN stay at their defaults. Every other column a person typed into the
 * sheet in Excel, "Raf" and "Adet" included, is carried word for word in [Book.extra], so that a
 * cell the app would read differently ("2 tane") is never rewritten.
 */
object Wishes {
    const val SHEET_NAME = "Alınacaklar"

    /** The columns the app writes, in this order. */
    val COLUMNS: List<BookColumn> = listOf(BookColumn.TITLE, BookColumn.AUTHOR, BookColumn.PUBLISHER, BookColumn.NOTE)

    private const val EXTRA_WIDTH = 18.0
    private val LINE_END = Regex("\r\n?")

    /** True for a sheet that holds this list, however its name was typed ("ALINACAKLAR", " Alinacaklar "). */
    fun isSheetName(name: String): Boolean = BookColumn.fold(name) == BookColumn.fold(SHEET_NAME)

    /**
     * What makes two wishes the same: title and author without case, Turkish letters and spacing.
     * The signed mark does not count. Adding a wish whose key is already on the list does nothing.
     */
    fun key(book: Book): String = fold(book.title) + "\u0000" + fold(book.author)

    /**
     * The wish the form should warn about before [title] / [author] is added, or null. A wish with
     * the same title and author comes first; else one with the same title where either has no
     * author. [except] is the wish being edited, which is no duplicate of itself.
     */
    fun duplicate(wishes: List<Book>, title: String, author: String, except: Book? = null): Book? {
        val foldedTitle = fold(title)
        if (foldedTitle.isEmpty()) return null
        val foldedAuthor = fold(author)
        val others = if (except == null) wishes else ArrayList(wishes).apply { remove(except) }
        var lenient: Book? = null
        for (wish in others) {
            if (fold(wish.title) != foldedTitle) continue
            val other = fold(wish.author)
            if (other == foldedAuthor) return wish
            if (lenient == null && (other.isEmpty() || foldedAuthor.isEmpty())) lenient = wish
        }
        return lenient
    }

    /**
     * The book a bought [wish] becomes in [library]: title, author, publisher and note, one copy,
     * no shelf yet. The wish's own unknown columns are not the library's, so they stay behind.
     */
    fun toLibraryBook(wish: Book, library: BookTable?): Book = Book(
        title = wish.title, author = wish.author, publisher = wish.publisher, note = wish.note,
        extra = List(library?.extraHeaders?.size ?: 0) { "" },
    )

    internal fun fold(text: String): String = Fold.ascii(TurkishText.squeeze(text))

    // ------------------------------------------------------------------ the sheet

    /** The list on a sheet; [rewritable] is false when writing [table] back would lose something of the sheet. */
    class Parsed(val table: BookTable, val rewritable: Boolean)

    /**
     * The wishes on [sheet]. Not rewritable: a sheet with content but no row naming the columns,
     * and a sheet with something typed above that row (the app writes the header in row 1).
     */
    fun parse(sheet: Sheet): Parsed {
        if (sheet.rows.none { row -> row.any { it.isNotBlank() } }) return Parsed(BookTable(emptyList()), rewritable = true)
        val parsed = BookTable.parse(sheet, columns = COLUMNS.toSet()) ?: return Parsed(BookTable(emptyList()), rewritable = false)
        val nothingAbove = sheet.rows.take(parsed.headerRow).none { row -> row.any { it.isNotBlank() } }
        // a known column that holds nothing ("Raf" of a copied header row) is not worth carrying
        val headers = parsed.table.extraHeaders
        val kept = headers.indices.filter { index -> BookColumn.match(headers[index]) == null || parsed.table.books.any { it.extra[index].isNotBlank() } }
        val books = parsed.table.books.map { book -> book.copy(extra = kept.map { book.extra[it].replace(LINE_END, "\n") }) }
        return Parsed(BookTable(books, kept.map { headers[it] }), nothingAbove)
    }

    /** [table] with every wish holding exactly one cell per carried column, as a read delivers them; no cell is dropped. */
    fun aligned(table: BookTable): BookTable {
        val columns = maxOf(table.extraHeaders.size, table.books.maxOfOrNull { book -> book.extra.indexOfLast { it.isNotBlank() } + 1 } ?: 0)
        if (columns == table.extraHeaders.size && table.books.all { it.extra.size == columns }) return table
        return BookTable(
            table.books.map { book -> if (book.extra.size == columns) book else book.copy(extra = List(columns) { book.extra.getOrNull(it).orEmpty() }) },
            List(columns) { table.extraHeaders.getOrNull(it).orEmpty() },
        )
    }

    /** The sheet to write: [COLUMNS] first, the carried columns after them, every cell text. */
    fun toSheetSpec(table: BookTable, name: String): SheetSpec = SheetSpec(
        name = name,
        header = COLUMNS.map { it.header } + table.extraHeaders,
        rows = table.books.map { book -> listOf(book.title, book.author, book.publisher, book.note) + List(table.extraHeaders.size) { book.extra.getOrNull(it).orEmpty() } },
        columnWidths = COLUMNS.map { it.width } + List(table.extraHeaders.size) { EXTRA_WIDTH },
    )
}

/**
 * Both libraries by title, for telling which wishes are already owned. Built once per change of the
 * lists; a question looks only at the rows with that title. A row matches a wish when the titles are
 * the same and so are the authors, or one of the two has no author (many rows of the father's
 * list have none). The signed mark is ignored.
 */
class OwnedBooks private constructor(private val byTitle: Map<String, List<Row>>) {

    /** One library row that matches a wish: whose it is and the row itself (shelf, copies, signed mark). */
    data class Owned(val owner: Owner, val book: Book)

    private class Row(val author: String, val owned: Owned)

    /** Every library row that matches; rows with the same author first, then those matched without one. Empty when not owned. */
    fun find(title: String, author: String): List<Owned> {
        val rows = byTitle[Wishes.fold(title)] ?: return emptyList()
        val folded = Wishes.fold(author)
        val (same, other) = rows.partition { it.author == folded }
        return (same + other.filter { it.author.isEmpty() || folded.isEmpty() }).map { it.owned }
    }

    fun find(wish: Book): List<Owned> = find(wish.title, wish.author)

    companion object {
        val EMPTY = OwnedBooks(emptyMap())

        /** [libraries]: the library table of each owner, null while nothing was read. */
        fun of(libraries: Map<Owner, BookTable?>): OwnedBooks {
            val byTitle = HashMap<String, ArrayList<Row>>()
            for (owner in Owner.entries) for (book in libraries[owner]?.books.orEmpty()) {
                val title = Wishes.fold(book.title)
                if (title.isNotEmpty()) byTitle.getOrPut(title) { ArrayList(1) }.add(Row(Wishes.fold(book.author), Owned(owner, book)))
            }
            return OwnedBooks(byTitle)
        }
    }
}
