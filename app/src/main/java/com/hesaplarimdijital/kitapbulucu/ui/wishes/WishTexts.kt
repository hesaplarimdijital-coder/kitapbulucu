package com.hesaplarimdijital.kitapbulucu.ui.wishes

import android.content.res.Resources
import com.hesaplarimdijital.kitapbulucu.R
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.OwnedBooks
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.store.LibraryState
import com.hesaplarimdijital.kitapbulucu.store.LoadStatus
import com.hesaplarimdijital.kitapbulucu.store.WishesBlocked
import com.hesaplarimdijital.kitapbulucu.ui.LibraryTexts

/** The sentences of the to-buy list: who already has a book, how many there are, why it cannot change. */
object WishTexts {

    /** "Barış'ın listesi 3 dk önce güncellendi · alınacak 5 kitap"; what is wrong instead of the count while the file is not read. */
    fun subtitle(resources: Resources, state: LibraryState, now: Long): String {
        val count = state.wishes?.books?.size
        val status = when {
            state.status != LoadStatus.READY || count == null -> LibraryTexts.status(resources, state)
            count == 0 -> null
            else -> resources.getString(R.string.wishes_count, count)
        }
        return listOfNotNull(LibraryTexts.updated(resources, state.owner, state, now), status).joinToString(" · ")
    }

    /** "MKE'de var" / "Barış'ta var". */
    fun has(resources: Resources, owner: Owner): String = resources.getString(if (owner == Owner.DAD) R.string.owned_dad else R.string.owned_me)

    /** One per library that has the book: "MKE'de var · C2", "Barış'ta var · rafsız". */
    fun tags(resources: Resources, owned: List<OwnedBooks.Owned>): List<String> = byOwner(owned).map { (owner, shelves) ->
        has(resources, owner) + " · " + shelves.ifEmpty { listOf(resources.getString(R.string.owned_no_shelf)) }.joinToString(", ")
    }

    /** One sentence per library that has the book: "Bu kitap MKE'nin kütüphanesinde var (Raf C2)." */
    fun sentences(resources: Resources, owned: List<OwnedBooks.Owned>): List<String> = byOwner(owned).map { (owner, shelves) ->
        val where = if (shelves.isEmpty()) resources.getString(R.string.wish_owned_no_shelf) else resources.getString(R.string.wish_owned_shelf, shelves.joinToString(", "))
        resources.getString(if (owner == Owner.DAD) R.string.wish_owned_dad else R.string.wish_owned_me, where)
    }

    private fun byOwner(owned: List<OwnedBooks.Owned>): List<Pair<Owner, List<String>>> =
        owned.groupBy { it.owner }.map { (owner, rows) -> owner to rows.map { it.book.shelf.trim() }.filter { it.isNotEmpty() }.distinct() }

    /** Why the to-buy list of [state] cannot be changed, with the way out; null when it can. */
    fun blocked(resources: Resources, state: LibraryState): String? {
        val file = state.displayName ?: LibraryTexts.listName(resources, state.owner)
        return when {
            !state.isLinked -> resources.getString(R.string.library_not_linked)
            state.wishesBlocked == WishesBlocked.UNREADABLE_SHEET -> resources.getString(R.string.wishes_blocked_sheet, file)
            state.wishesBlocked == WishesBlocked.NOT_XLSX -> resources.getString(R.string.wishes_blocked_csv, file)
            else -> null
        }
    }

    /** "Tutunamayanlar — Oğuz Atay", for the clipboard. */
    fun copy(wish: Book): String = listOf(wish.title, wish.author).filter { it.isNotBlank() }.joinToString(" — ")
}
