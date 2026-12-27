package com.hesaplarimdijital.kitapbulucu.store

import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookList
import com.hesaplarimdijital.kitapbulucu.model.Owner
import com.hesaplarimdijital.kitapbulucu.xlsx.XmlText
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * What the user did, kept as an operation rather than a snapshot (ARCHITECTURE 7), so it can
 * be applied to the file as it is at writing time, after someone else may have changed it.
 * A move is an [Add] to the target and, once that is written, a [Remove] from the source; moving
 * one of several copies is an [Add] and, once that is written, an [Edit] that lowers the count.
 */
sealed interface Change {
    val owner: Owner
    val id: String
    val at: Long
    /**
     * The id of a change to the other file that must be written first, or null: a moved book leaves
     * its old file, and a moved copy its old row's count, only once it is safely in the new one. While
     * the awaited change is pending this one is held back; if it is dropped unwritten, so is this one.
     */
    val waitFor: String? get() = null
    /** Which of the owner's lists changes: the library, or the to-buy list on the workbook's second sheet. */
    val list: BookList

    /**
     * [headings] is set only when undo puts a removed row back: the headings of its [Book.extra]
     * cells. Such a book or wish comes back as its own row with everything it held, next to another row
     * of the same book and with a column that had left the sheet along with it.
     */
    data class Add(
        override val owner: Owner,
        val book: Book,
        override val id: String = newId(),
        override val at: Long = 0L,
        override val list: BookList = BookList.LIBRARY,
        val headings: List<String>? = null,
    ) : Change

    data class Edit(
        override val owner: Owner,
        val before: Book,
        val after: Book,
        override val id: String = newId(),
        override val at: Long = 0L,
        override val waitFor: String? = null,
        override val list: BookList = BookList.LIBRARY,
    ) : Change

    data class Remove(
        override val owner: Owner,
        val before: Book,
        override val id: String = newId(),
        override val at: Long = 0L,
        override val waitFor: String? = null,
        override val list: BookList = BookList.LIBRARY,
    ) : Change

    companion object {
        fun newId(): String = UUID.randomUUID().toString()
    }
}

/** Changes and books as JSON, for the pending file. */
object ChangeJson {
    fun toJson(change: Change): JSONObject {
        val json = JSONObject().put("id", change.id).put("owner", change.owner.name).put("at", change.at)
        if (change.list != BookList.LIBRARY) json.put("list", change.list.name)
        when (change) {
            is Change.Add -> json.put("type", "add").put("book", book(change.book)).apply { change.headings?.let { put("headings", JSONArray(it)) } }
            is Change.Edit -> json.put("type", "edit").put("before", book(change.before)).put("after", book(change.after)).apply { change.waitFor?.let { put("waitFor", it) } }
            is Change.Remove -> json.put("type", "remove").put("before", book(change.before)).apply { change.waitFor?.let { put("waitFor", it) } }
        }
        return json
    }

    /** Null for a record this version does not understand; the rest of the file still loads. */
    fun fromJson(json: JSONObject): Change? {
        val owner = Owner.entries.firstOrNull { it.name == json.optString("owner") } ?: return null
        val id = json.optString("id").ifEmpty { return null }
        val at = json.optLong("at", 0L)
        val listName = json.optString("list").ifEmpty { BookList.LIBRARY.name }
        val list = BookList.entries.firstOrNull { it.name == listName } ?: return null
        return when (json.optString("type")) {
            "add" -> Change.Add(owner, book(json.optJSONObject("book") ?: return null), id, at, list, json.optJSONArray("headings")?.let { a -> List(a.length()) { a.optString(it) } })
            "edit" -> Change.Edit(owner, book(json.optJSONObject("before") ?: return null), book(json.optJSONObject("after") ?: return null), id, at, json.optString("waitFor").ifEmpty { null }, list)
            "remove" -> Change.Remove(owner, book(json.optJSONObject("before") ?: return null), id, at, json.optString("waitFor").ifEmpty { null }, list)
            else -> null
        }
    }

    fun book(book: Book): JSONObject = JSONObject()
        .put("title", book.title)
        .put("author", book.author)
        .put("shelf", book.shelf)
        .put("copies", book.copies)
        .put("signed", book.signed)
        .put("publisher", book.publisher)
        .put("year", book.year)
        .put("isbn", book.isbn)
        .put("note", book.note)
        .put("extra", JSONArray(book.extra))

    fun book(json: JSONObject): Book {
        val extra = json.optJSONArray("extra") ?: JSONArray()
        // a change an older version could not write for such a character gets through now
        fun text(name: String) = XmlText.writable(json.optString(name))
        return Book(
            title = text("title"),
            author = text("author"),
            shelf = text("shelf"),
            copies = json.optInt("copies", 1).coerceAtLeast(1),
            signed = json.optBoolean("signed", false),
            publisher = text("publisher"),
            year = text("year"),
            isbn = text("isbn"),
            note = text("note"),
            extra = List(extra.length()) { XmlText.writable(extra.optString(it)) },
        )
    }
}
