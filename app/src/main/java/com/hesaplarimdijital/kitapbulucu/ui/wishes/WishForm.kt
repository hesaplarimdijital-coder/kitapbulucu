package com.hesaplarimdijital.kitapbulucu.ui.wishes

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookList
import com.hesaplarimdijital.kitapbulucu.model.BookTable
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.model.Wishes
import com.hesaplarimdijital.kitapbulucu.store.Change
import com.hesaplarimdijital.kitapbulucu.store.LibraryStore
import com.hesaplarimdijital.kitapbulucu.ui.FormState
import com.hesaplarimdijital.kitapbulucu.ui.add.EditTarget

/** What the wish form holds, as typed. */
data class WishFields(
    val title: String = "",
    val author: String = "",
    val publisher: String = "",
    val note: String = "",
    val owner: Owner = Owner.DAD,
) {
    companion object {
        fun of(target: EditTarget) = WishFields(target.book.title, target.book.author, target.book.publisher, target.book.note, target.owner)
    }
}

/** The wish form while it is open, held by the shell as [com.hesaplarimdijital.kitapbulucu.ui.add.AddFormState] is; [editing] an old wish or adding one. */
@Stable
class WishFormState private constructor(private val start: WishFields, val editing: EditTarget?) : FormState {
    private var typed by mutableStateOf(start)

    var fields: WishFields
        get() = typed
        set(value) {
            typed = value
            // an answer to the old values says nothing about the new ones
            check = null
            refused = false
        }
    var check by mutableStateOf<WishForm.Check?>(null)
    var refused by mutableStateOf(false)

    /** Goes up on every "Kaydet", so that the same message is brought into view again. */
    var attempts by mutableIntStateOf(0)
    override var resumed by mutableStateOf(false)

    /** Saved and on its way out: a second Enter must not save again. */
    var finished by mutableStateOf(false)

    // whose list is a choice, not something typed; for an edit it is a move
    override val changed: Boolean get() = !finished && fields != if (editing == null) start.copy(owner = fields.owner) else start

    companion object {
        fun adding(owner: Owner, title: String = "") = WishFormState(WishFields(title = title, owner = owner), null)
        fun editing(target: EditTarget) = WishFormState(WishFields.of(target), target)
    }
}

/** The rules of the wish form, kept apart from the screen so they are tested on their own. */
object WishForm {
    sealed class Check {
        object NeedTitle : Check()
        /** The same title and author is already on that to-buy list; adding it again would do nothing. */
        data class Listed(val existing: Book) : Check()
        /** [owner]'s list would change and it is the other person's: ask first. */
        data class OtherList(val wish: Book, val owner: Owner) : Check()
        data class Ready(val wish: Book) : Check()
    }

    /**
     * The wish on the chosen list the typed book repeats or may repeat (Wishes.duplicate), the
     * edited one left out. [isSame] tells the two apart: only the same title and author block.
     */
    fun duplicate(fields: WishFields, wishes: BookTable?, editing: EditTarget?): Book? =
        Wishes.duplicate(wishes?.books.orEmpty(), fields.title, fields.author, except = editing?.book?.takeIf { editing.owner == fields.owner })

    fun isSame(fields: WishFields, wish: Book): Boolean = Wishes.key(wish) == Wishes.key(Book(title = fields.title, author = fields.author))

    /**
     * [me] is whose device this is; [wishes] the chosen owner's to-buy list as shown now.
     * [confirmedOther]: the user already agreed to change the other person's list.
     */
    fun check(fields: WishFields, me: Owner?, wishes: BookTable?, editing: EditTarget? = null, confirmedOther: Boolean = false): Check {
        if (fields.title.isBlank()) return Check.NeedTitle
        duplicate(fields, wishes, editing)?.let { if (isSame(fields, it)) return Check.Listed(it) }
        // an edited wish keeps its unknown columns
        val wish = LibraryStore.tidy(
            (editing?.book ?: Book(title = fields.title, extra = List(wishes?.extraHeaders?.size ?: 0) { "" }))
                .copy(title = fields.title, author = fields.author, publisher = fields.publisher, note = fields.note),
        )
        if (!confirmedOther && me != null) {
            val other = listOfNotNull(fields.owner, editing?.owner).firstOrNull { it != me }
            if (other != null) return Check.OtherList(wish, other)
        }
        return Check.Ready(wish)
    }

    /** The changes that save [wish] on [owner]'s list, one step; empty when an edit changed nothing. */
    fun changes(owner: Owner, wish: Book, editing: EditTarget?): List<Change> = when {
        editing == null -> listOf(Change.Add(owner, wish, list = BookList.WISHES))
        editing.owner != owner -> listOf(Change.Add(owner, wish, list = BookList.WISHES), Change.Remove(editing.owner, editing.book, list = BookList.WISHES))
        wish == editing.book -> emptyList()
        else -> listOf(Change.Edit(owner, editing.book, wish, list = BookList.WISHES))
    }
}
