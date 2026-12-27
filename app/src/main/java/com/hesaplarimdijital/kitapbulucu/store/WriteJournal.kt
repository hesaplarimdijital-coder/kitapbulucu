package com.hesaplarimdijital.kitapbulucu.store

import com.hesaplarimdijital.kitapbulucu.model.Owner
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * The write under way of each list, noted on disk right before the document is touched and forgotten
 * once its changes left the pending file (ARCHITECTURE 7). Rows have no lasting identity, so a
 * change cannot be looked for in the file; the write can. A note still there at the next write
 * means that nobody saw how the last one ended, and tells the three ends apart: the document holds
 * the bytes from before, the bytes meant for it, or half of them.
 */
class WriteJournal(private val dir: File) {

    /**
     * A write whose end nobody saw: the [ids] of its changes, the document as it was and as it was meant to
     * be. [done] are changes of a write before it that [before] holds already, though they still wait.
     */
    class Entry(val ids: Set<String>, val done: Set<String>, val before: ByteArray, val after: ByteArray, val beforeHash: String, val afterHash: String)

    /** Notes the write; throws [IOException] when that is not possible, and then nothing may be written. */
    fun open(owner: Owner, uri: String, ids: Collection<String>, done: Collection<String>, before: ByteArray, after: ByteArray) {
        dir.mkdirs()
        note(owner).delete() // an older note must not stand next to the new bytes
        beforeFile(owner).writeBytes(before)
        afterFile(owner).writeBytes(after)
        val json = JSONObject().put("uri", uri).put("ids", JSONArray(ids)).put("done", JSONArray(done)).put("before", LibraryCache.hashOf(before)).put("after", LibraryCache.hashOf(after))
        note(owner).writeText(json.toString()) // last: without a whole note the bytes mean nothing
    }

    /** The unfinished write to the document [uri]; null when there is none, or its note is not whole. */
    fun load(owner: Owner, uri: String): Entry? {
        if (!note(owner).isFile) return null
        return try {
            val json = JSONObject(note(owner).readText())
            fun set(name: String) = json.getJSONArray(name).let { array -> (0 until array.length()).mapTo(HashSet()) { array.getString(it) } }
            val entry = Entry(set("ids"), set("done"), beforeFile(owner).readBytes(), afterFile(owner).readBytes(), json.getString("before"), json.getString("after"))
            entry.takeIf { json.getString("uri") == uri && LibraryCache.hashOf(it.before) == it.beforeHash && LibraryCache.hashOf(it.after) == it.afterHash }
        } catch (e: Exception) {
            null
        }
    }

    /** The write noted last did not begin: its changes are not in question. What an earlier write left behind stays noted. */
    fun notBegun(owner: Owner) {
        try {
            val json = JSONObject(note(owner).readText())
            note(owner).writeText(json.put("ids", JSONArray()).toString())
        } catch (e: Exception) {
            // the note as it was only asks about more changes than needed
        }
    }

    fun clear(owner: Owner) {
        note(owner).delete() // first, see [open]
        beforeFile(owner).delete()
        afterFile(owner).delete()
    }

    private fun note(owner: Owner) = File(dir, "writing-${owner.name}.json")
    private fun beforeFile(owner: Owner) = File(dir, "writing-${owner.name}-before.xlsx")
    private fun afterFile(owner: Owner) = File(dir, "writing-${owner.name}-after.xlsx")
}
