package com.hesaplarimdijital.kitapbulucu.ui.add

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.search.BookGroups
import com.hesaplarimdijital.kitapbulucu.store.ChangeApplier
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.model.Wishes
import com.hesaplarimdijital.kitapbulucu.ui.FormState

/** What the add form holds, as typed. */
data class AddBookFields(
    val title: String = "",
    val author: String = "",
    val owner: Owner = Owner.DAD,
    val shelf: String = "",
    val copies: String = "1",
    val signed: Boolean = false,
    val publisher: String = "",
    val year: String = "",
    val isbn: String = "",
    val note: String = "",
) {
    companion object {
        fun of(owner: Owner, book: Book) = AddBookFields(
            title = book.title, author = book.author, owner = owner, shelf = book.shelf, copies = book.copies.toString(),
            signed = book.signed, publisher = book.publisher, year = book.year, isbn = book.isbn, note = book.note,
        )
    }

    /** After a save the form stays open for the next book: same library and shelf, the rest empty. */
    fun next(): AddBookFields = AddBookFields(owner = owner, shelf = shelf)
}

/** The book the form edits (or the bought wish) and the list it is in now. */
data class EditTarget(val owner: Owner, val book: Book)

/**
 * The book form while it is open: adding, [editing] a book, or filing a [bought] wish. The shell
 * holds it, so a redraw (dark mode, a resized window) cannot put the first values back.
 */
@Stable
class AddFormState private constructor(start: AddBookFields, val editing: EditTarget?, val bought: EditTarget?) : FormState {
    private var start by mutableStateOf(start)
    private var typed by mutableStateOf(start)

    var fields: AddBookFields
        get() = typed
        set(value) {
            typed = value
            // an answer to the old values says nothing about the new ones
            check = null
            refused = false
        }
    var check by mutableStateOf<AddBookForm.Check?>(null)
    var refused by mutableStateOf(false)

    /** "“X” … eklendi." after a save that left the form open. */
    var done by mutableStateOf<String?>(null)

    /** A bought wish shows its publisher and note, which would otherwise be filled in out of sight. */
    var showMore by mutableStateOf(editing != null || bought != null && (bought.book.publisher.isNotBlank() || bought.book.note.isNotBlank()))

    /** The user agreed to write to the other person's list; asked once while the form is open, not for every book. */
    var confirmedOther by mutableStateOf(false)

    /** Goes up on every "Kaydet", so that the same message is brought into view again. */
    var attempts by mutableIntStateOf(0)
    override var resumed by mutableStateOf(false)

    /** Saved and on its way out: a second Enter must not save again. */
    var finished by mutableStateOf(false)
        private set

    // a new book's list is a choice, not something typed; for an edit it is the move itself
    override val changed: Boolean get() = !finished && fields != if (editing == null) start.copy(owner = fields.owner) else start

    /** The book was saved and the form stays open for the next one. */
    fun next(done: String) {
        restart(fields.next())
        this.done = done
    }

    /** "Temizle". */
    fun clear() {
        restart(AddBookFields(owner = fields.owner))
        done = null
    }

    fun finish() {
        finished = true
    }

    private fun restart(fields: AddBookFields) {
        start = fields
        this.fields = fields
        resumed = false
    }

    companion object {
        fun adding(owner: Owner, title: String = "") = AddFormState(AddBookFields(title = title, owner = owner), null, null)
        fun editing(target: EditTarget) = AddFormState(AddBookFields.of(target.owner, target.book), target, null)
        fun bought(target: EditTarget) = AddFormState(AddBookFields.of(target.owner, Wishes.toLibraryBook(target.book, null)), null, target)
    }
}

/** The rules of the add form, kept apart from the screen so they are tested on their own. */
object AddBookForm {
    sealed class Check {
        object NeedTitle : Check()
        object BadCopies : Check()
        /** That list has no file yet: the book would be kept nowhere the user can see. */
        data class NotLinked(val owner: Owner) : Check()
        /**
         * The same title, author and signed mark is already in that library. [joins]: the count of
         * [existing] goes up; else the two cannot be one row (another shelf or edition) and the book gets its own.
         */
        data class Exists(val book: Book, val existing: Book, val joins: Boolean) : Check()
        /** Writing to the other person's list: ask first. */
        data class OtherList(val book: Book) : Check()
        /** A bought wish leaves the other person's to-buy list: ask first. */
        data class OtherWishes(val book: Book) : Check()
        data class Ready(val book: Book) : Check()
    }

    /** The edited book: [before] keeps its unknown columns; only the form's fields change. */
    fun edited(fields: AddBookFields, before: Book): Check {
        if (fields.title.isBlank()) return Check.NeedTitle
        val copies = fields.copies.trim().ifEmpty { "1" }.toIntOrNull()
        if (copies == null || copies < 1) return Check.BadCopies
        return Check.Ready(
            LibraryStore.tidy(
                before.copy(
                    title = fields.title, author = fields.author, shelf = fields.shelf, copies = copies, signed = fields.signed,
                    publisher = fields.publisher, year = fields.year, isbn = fields.isbn, note = fields.note,
                ),
            ),
        )
    }

    /**
     * [me] is whose device this is; [table] what the chosen library holds now (pending changes
     * included). [confirmedOther] and [confirmedDuplicate] are the user's answers so far.
     * [wishOwner] is whose to-buy list the book leaves when a wish was bought. [linked]: a file is
     * chosen for that library.
     */
    fun check(
        fields: AddBookFields,
        me: Owner?,
        table: BookTable?,
        confirmedOther: Boolean = false,
        confirmedDuplicate: Boolean = false,
        wishOwner: Owner? = null,
        linked: Boolean = true,
    ): Check {
        if (fields.title.isBlank()) return Check.NeedTitle
        val copies = fields.copies.trim().ifEmpty { "1" }.toIntOrNull()
        if (copies == null || copies < 1) return Check.BadCopies
        if (!linked) return Check.NotLinked(fields.owner)
        val book = LibraryStore.tidy(
            Book(
                title = fields.title, author = fields.author, shelf = fields.shelf, copies = copies, signed = fields.signed,
                publisher = fields.publisher, year = fields.year, isbn = fields.isbn, note = fields.note,
                extra = List(table?.extraHeaders?.size ?: 0) { "" },
            ),
        )
        if (!confirmedDuplicate) {
            // the row the copy would join, else the same book with other marks ("A.Hamdi" / "A. Hamdi")
            val identity = ChangeApplier.identity(book)
            val key = BookGroups.key(book.title, book.author)
            val joined = table?.let { ChangeApplier.foldsInto(it.books, book) }
            val existing = joined
                ?: table?.books?.firstOrNull { ChangeApplier.identity(it) == identity }
                ?: table?.books?.firstOrNull { it.signed == book.signed && BookGroups.key(it.title, it.author) == key }
            if (existing != null) return Check.Exists(book, existing, joins = joined != null)
        }
        if (!confirmedOther && me != null && fields.owner != me) return Check.OtherList(book)
        if (!confirmedOther && me != null && wishOwner != null && wishOwner != me) return Check.OtherWishes(book)
        return Check.Ready(book)
    }
}
