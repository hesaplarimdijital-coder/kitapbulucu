package com.hesaplarimdijital.kitapbulucu.importing

import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookColumn
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.model.Shelves
import com.hesaplarimdijital.kitapbulucu.search.EditDistance
import com.hesaplarimdijital.kitapbulucu.store.Change
import com.hesaplarimdijital.kitapbulucu.text.Cleaning
import com.hesaplarimdijital.kitapbulucu.text.Fold
import com.hesaplarimdijital.kitapbulucu.text.TurkishText
import java.util.Collections
import java.util.IdentityHashMap

/**
 * Merging an Excel file into a list (S-23, ARCHITECTURE 10). The incoming rows are cleaned by
 * the first cleaning's rules, then compared with what the list holds: new books, books whose
 * details differ, books the file does not have, and pairs only the user can judge ("Suç ve
 * Ceza" and "Suç ve Ceza 1"). Nothing is written until the user applies the plan.
 */
object MergePlan {

    /** A field that differs: the list's value and the file's. An empty file value never clears a field. */
    data class FieldChange(val column: BookColumn, val old: String, val new: String)

    data class Changed(val existing: Book, val incoming: Book, val fields: List<FieldChange>) {
        /** The existing row with the file's non-empty values for the changed fields. */
        val merged: Book
            get() = fields.fold(existing) { book, change ->
                when (change.column) {
                    BookColumn.TITLE -> book.copy(title = change.new)
                    BookColumn.AUTHOR -> book.copy(author = change.new)
                    BookColumn.SHELF -> book.copy(shelf = change.new)
                    BookColumn.COPIES -> book.copy(copies = change.new.toIntOrNull() ?: book.copies)
                    BookColumn.SIGNED -> book.copy(signed = change.new.isNotEmpty())
                    BookColumn.PUBLISHER -> book.copy(publisher = change.new)
                    BookColumn.YEAR -> book.copy(year = change.new)
                    BookColumn.ISBN -> book.copy(isbn = change.new)
                    BookColumn.NOTE -> book.copy(note = change.new)
                }
            }
    }

    /** An incoming book that may or may not be [existing]: the user decides. */
    data class Ambiguous(val incoming: Book, val existing: Book) {
        val key: String get() = decisionKey(incoming, existing)
    }

    class Plan(
        val owner: Owner,
        val added: List<Book>,
        val changed: List<Changed>,
        val missing: List<Book>,
        val ambiguous: List<Ambiguous>,
        /** Rows of the file that were the same book and became one row with a count. */
        val mergedDuplicates: Int,
    ) {
        val isEmpty: Boolean get() = added.isEmpty() && changed.isEmpty() && missing.isEmpty() && ambiguous.isEmpty()
    }

    /** The user's choices on the summary screen. */
    class Choices(
        val addedOff: Set<Int> = emptySet(),
        val changedOff: Set<Int> = emptySet(),
        val missingOn: Set<Int> = emptySet(),
        /** Ambiguous pair key -> true when it is the same book. Unanswered pairs block applying. */
        val sameBook: Map<String, Boolean> = emptyMap(),
    )

    /** Counts for the result line: "47 kitap eklendi, 3 kitap güncellendi, 0 kitap silindi." */
    data class Result(val added: Int, val changed: Int, val removed: Int)

    /** Incoming books shaped like [target]'s rows: its unknown columns, left empty. */
    fun fitTo(incoming: BookTable, target: BookTable): BookTable =
        BookTable(incoming.books.map { it.copy(extra = List(target.extraHeaders.size) { "" }) }, target.extraHeaders)

    // ------------------------------------------------------------------ cleaning

    /**
     * The first cleaning's rules on an incoming table: the signed marker out of title and author
     * (İmzalı = Evet, a dedication to the note), and identical rows as one row with their count.
     */
    fun clean(table: BookTable): Pair<List<Book>, Int> {
        val cleaned = table.books.map { book ->
            val title = Cleaning.extractSigned(book.title)
            val author = Cleaning.extractSigned(book.author)
            val notes = listOfNotNull(title.note, author.note)
            val dedication = notes.filter { it != Cleaning.SIGNED_NOTE }.distinct()
            book.copy(
                title = title.text,
                author = author.text,
                signed = book.signed || notes.isNotEmpty(),
                note = (listOf(book.note).filter { it.isNotBlank() } + dedication).distinct().joinToString("; "),
            )
        }.filter { it.title.isNotBlank() || it.author.isNotBlank() }
        val merged = LinkedHashMap<String, Book>()
        var duplicates = 0
        for (book in cleaned) {
            val key = strictKey(book)
            val previous = merged[key]
            if (previous == null) {
                merged[key] = book
            } else {
                merged[key] = previous.copy(copies = previous.copies + book.copies)
                duplicates++
            }
        }
        return merged.values.toList() to duplicates
    }

    /** Every field but the count, ignoring only spacing and letter case: "the same row". */
    private fun strictKey(book: Book): String = listOf(book.title, book.author, book.shelf, book.publisher, book.year, book.isbn, book.note)
        .joinToString("\u0000") { TurkishText.lower(TurkishText.squeeze(it)) } + "\u0000" + book.signed

    // ------------------------------------------------------------------ comparing

    fun plan(owner: Owner, current: List<Book>, incomingTable: BookTable, decisions: Map<String, Boolean> = emptyMap()): Plan {
        val (incoming, duplicates) = clean(incomingTable)
        val unmatched = current.indices.toMutableSet()
        val byIdentity = HashMap<String, MutableList<Int>>()
        val byTitleAuthor = HashMap<String, MutableList<Int>>()
        // typos and doubtful pairs are only looked for among books of the same author
        val byAuthor = HashMap<String, MutableList<Int>>()
        current.forEachIndexed { index, book ->
            byIdentity.getOrPut(identity(book)) { ArrayList() }.add(index)
            byTitleAuthor.getOrPut(titleAuthor(book)) { ArrayList() }.add(index)
            byAuthor.getOrPut(authorKey(book)) { ArrayList() }.add(index)
        }
        val added = ArrayList<Book>()
        val changed = ArrayList<Changed>()
        val ambiguous = ArrayList<Ambiguous>()
        val distance = EditDistance()

        // the sure matches of every row come first, so a looser one never takes a row that another row of the file is
        val ids = incoming.map(::identity)
        val matches = arrayOfNulls<Int>(incoming.size)
        fun settle(find: (Int, Book) -> Int?) = incoming.forEachIndexed { i, book ->
            if (matches[i] == null) find(i, book)?.let { matches[i] = it; unmatched.remove(it) }
        }
        fun free(candidates: List<Int>?): List<Int> = candidates.orEmpty().filter { it in unmatched }
        // 1) the same title, author and signed mark; among several rows of one book, the one on the same shelf
        settle { i, book -> if (book.shelf.isBlank()) null else free(byIdentity[ids[i]]).firstOrNull { sameShelf(current[it], book) } }
        settle { i, _ -> free(byIdentity[ids[i]]).firstOrNull() }
        // 2) the same title and author, the signed mark differs, when unique in the list and in the file
        val rowsInFile = incoming.groupingBy(::titleAuthor).eachCount()
        settle { i, book -> if (ids[i] in byIdentity || rowsInFile[titleAuthor(book)] != 1) null else free(byTitleAuthor[titleAuthor(book)]).singleOrNull() }

        // How many more copies of a book the whole file has than the whole list: a book standing on two
        // shelves is two rows here and may be one row with a count there. Never less than none.
        val surplus = HashMap<String, Int>()
        incoming.forEachIndexed { i, book -> if (ids[i] in byIdentity) surplus[ids[i]] = (surplus[ids[i]] ?: 0) + book.copies }
        for (id in surplus.keys.toList()) surplus[id] = surplus.getValue(id) - byIdentity.getValue(id).sumOf { current[it].copies }
        fun grant(id: String, wanted: Int): Int {
            val given = minOf(wanted, surplus.getValue(id)).coerceAtLeast(0)
            surplus[id] = surplus.getValue(id) - given
            return given
        }

        incoming.forEachIndexed { i, book ->
            val match = matches[i]
            if (match != null) {
                val existing = current[match]
                val copies = if (ids[i] in byIdentity) existing.copies + grant(ids[i], book.copies - existing.copies) else maxOf(existing.copies, book.copies)
                val fields = differences(existing, book, copies)
                if (fields.isNotEmpty()) changed.add(Changed(existing, book, fields))
                return@forEachIndexed
            }
            if (ids[i] in byIdentity) {
                // one more row of a book whose rows in the list are all matched: only copies the list does not count yet are new
                val copies = grant(ids[i], book.copies)
                if (copies > 0) added.add(book.copy(copies = copies))
                return@forEachIndexed
            }
            // 3) a typo away, the same words with another number, or one title extending the other: ask (or remember)
            val doubtful = byAuthor[authorKey(book)].orEmpty().filter { it in unmatched && (isTypo(book, current[it], distance) || isDoubtful(book, current[it])) }
            val same = doubtful.firstOrNull { decisions[decisionKey(book, current[it])] == true }
            val open = doubtful.firstOrNull { decisions[decisionKey(book, current[it])] == null }
            when {
                same != null -> {
                    unmatched.remove(same)
                    val fields = differences(current[same], book)
                    if (fields.isNotEmpty()) changed.add(Changed(current[same], book, fields))
                }
                open != null -> ambiguous.add(Ambiguous(book, current[open]))
                else -> added.add(book)
            }
        }
        // a pair the user is asked about keeps its existing row out of "missing", and so does another row of a book the file has
        val asked = ambiguous.map { it.existing }.toSet()
        val inFile = ids.toSet()
        val missing = unmatched.sorted().map { current[it] }.filter { it !in asked && identity(it) !in inFile }
        return Plan(owner, added, changed, missing, ambiguous, duplicates)
    }

    /** The changes [choices] make of [plan]; null while an ambiguous pair is unanswered. */
    fun changes(plan: Plan, choices: Choices): Pair<List<Change>, Result>? {
        if (plan.ambiguous.any { choices.sameBook[it.key] == null }) return null
        val changes = ArrayList<Change>()
        var added = 0
        var changed = 0
        var removed = 0
        plan.changed.forEachIndexed { index, change ->
            if (index !in choices.changedOff) {
                changes.add(Change.Edit(plan.owner, change.existing, change.merged))
                changed++
            }
        }
        // one row of the list can be one book of the file only: a second "same book" for it is a book of its own
        val taken = Collections.newSetFromMap(IdentityHashMap<Book, Boolean>())
        val apart = ArrayList<Book>()
        for (pair in plan.ambiguous) {
            if (choices.sameBook[pair.key] == true && taken.add(pair.existing)) {
                val fields = differences(pair.existing, pair.incoming)
                if (fields.isNotEmpty()) {
                    changes.add(Change.Edit(plan.owner, pair.existing, Changed(pair.existing, pair.incoming, fields).merged))
                    changed++
                }
            } else {
                apart.add(pair.incoming)
            }
        }
        plan.missing.forEachIndexed { index, book ->
            if (index in choices.missingOn) {
                changes.add(Change.Remove(plan.owner, book))
                removed++
            }
        }
        // after the edits: an added book may join a row of the same book, and an edit made for the row as it was would undo that
        for (book in plan.added.filterIndexed { index, _ -> index !in choices.addedOff } + apart) {
            changes.add(Change.Add(plan.owner, book))
            added++
        }
        return changes to Result(added, changed, removed)
    }

    /**
     * What the file says differently. Empty file values are not differences, nor are case and spacing. The
     * title and author stay as the list has them. The file can add a signed mark and raise the count (to
     * [copies]), but never takes either back: a file without those columns would clear them everywhere.
     */
    fun differences(existing: Book, incoming: Book, copies: Int = maxOf(existing.copies, incoming.copies)): List<FieldChange> {
        val result = ArrayList<FieldChange>()
        fun text(column: BookColumn, old: String, new: String) {
            if (new.isNotBlank() && TurkishText.lower(TurkishText.squeeze(new)) != TurkishText.lower(TurkishText.squeeze(old))) result.add(FieldChange(column, old, TurkishText.squeeze(new)))
        }
        if (!sameShelf(existing, incoming)) text(BookColumn.SHELF, existing.shelf, incoming.shelf)
        if (copies > existing.copies) result.add(FieldChange(BookColumn.COPIES, existing.copies.toString(), copies.toString()))
        if (incoming.signed && !existing.signed) result.add(FieldChange(BookColumn.SIGNED, "", BookTable.SIGNED_TEXT))
        text(BookColumn.PUBLISHER, existing.publisher, incoming.publisher)
        text(BookColumn.YEAR, existing.year, incoming.year)
        text(BookColumn.ISBN, existing.isbn, incoming.isbn)
        text(BookColumn.NOTE, existing.note, incoming.note)
        return result
    }

    // ------------------------------------------------------------------ keys

    private fun sameShelf(a: Book, b: Book): Boolean = Shelves.key(a.shelf) == Shelves.key(b.shelf)

    private fun authorKey(book: Book): String = Fold.ascii(Cleaning.fold(book.author))

    private fun titleAuthor(book: Book): String = Fold.ascii(Cleaning.fold(book.title)) + "\u0000" + Fold.ascii(Cleaning.fold(book.author))

    private fun identity(book: Book): String = titleAuthor(book) + "\u0000" + book.signed

    /** One or two letters off in a long enough title, the same author and signed mark, the same numbers. */
    private fun isTypo(a: Book, b: Book, distance: EditDistance): Boolean {
        if (a.signed != b.signed) return false
        val ta = Fold.ascii(Cleaning.fold(a.title))
        val tb = Fold.ascii(Cleaning.fold(b.title))
        if (ta.length < 6 || Cleaning.differsOnlyByNumber(a.title, b.title)) return false
        val bound = if (ta.length >= 12) 2 else 1
        val d = distance.bounded(ta, tb, bound)
        if (d > bound) return false
        // a typo must not change a number
        val numbersA = ta.split(" ").filter(Cleaning::isVolumeToken)
        val numbersB = tb.split(" ").filter(Cleaning::isVolumeToken)
        return numbersA == numbersB
    }

    /** "Suç ve Ceza" / "Suç ve Ceza 1", "Suç ve Ceza" / "Suç ve Ceza 1. Cilt": maybe the same, maybe not. */
    private fun isDoubtful(a: Book, b: Book): Boolean {
        if (a.signed != b.signed) return false
        val sameAuthor = Fold.ascii(Cleaning.fold(a.author)) == Fold.ascii(Cleaning.fold(b.author))
        if (!sameAuthor) return false
        if (Cleaning.differsOnlyByNumber(a.title, b.title)) return true
        val ta = Fold.ascii(Cleaning.fold(a.title)).split(" ")
        val tb = Fold.ascii(Cleaning.fold(b.title)).split(" ")
        val (short, long) = if (ta.size <= tb.size) ta to tb else tb to ta
        return short.any { it.isNotEmpty() } && long.size > short.size && long.take(short.size) == short &&
            long.drop(short.size).all { Cleaning.isVolumeToken(it) || it in VOLUME_WORDS }
    }

    private val VOLUME_WORDS = setOf("cilt", "c", "kitap", "bolum", "sayi", "cild", "vol", "volume", "part")

    /** The same pair in either order gives the same key, so a decision is asked once. */
    fun decisionKey(a: Book, b: Book): String = listOf(identity(a), identity(b)).sorted().joinToString("|")
}
