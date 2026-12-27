package com.hesaplarimdijital.kitapbulucu.store

import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.text.Fold
import com.hesaplarimdijital.kitapbulucu.text.TurkishText

/** What moving a book, or some of its copies, to the other list changes (S-19). */
object BookMove {

    /**
     * [after] goes to [to]'s list; [stay] copies of [before] stay in [from]'s. The old row leaves,
     * or its count goes down, only once the new file holds the book ([Change.waitFor]).
     */
    fun changes(from: Owner, before: Book, to: Owner, after: Book, stay: Int): List<Change> {
        val add = Change.Add(to, after)
        val source = if (stay > 0) Change.Edit(from, before, before.copy(copies = stay), waitFor = add.id) else Change.Remove(from, before, waitFor = add.id)
        return listOf(add, source)
    }

    /** [extra] laid out for the new file, and the headings of the filled cells that have no column there. */
    class Fitted(val extra: List<String>, val left: List<String>)

    /**
     * The cells of the columns the app does not know belong to their own file's headings: each goes
     * under the same heading of the new file ([to]), and one whose heading is not there cannot go along.
     * Unnamed columns never match, since nothing says they mean the same thing.
     */
    fun fitExtra(extra: List<String>, from: List<String>, to: List<String>): Fitted {
        val fitted = MutableList(to.size) { "" }
        val free = to.indices.toMutableList()
        val left = ArrayList<String>()
        extra.forEachIndexed { i, cell ->
            val heading = from.getOrNull(i).orEmpty()
            val at = free.firstOrNull { heading.isNotBlank() && key(to[it]) == key(heading) }
            if (at != null) {
                free.remove(at)
                fitted[at] = cell
            } else if (cell.isNotBlank()) {
                left.add(heading)
            }
        }
        return Fitted(fitted, left)
    }

    private fun key(heading: String) = Fold.ascii(TurkishText.squeeze(heading))
}
