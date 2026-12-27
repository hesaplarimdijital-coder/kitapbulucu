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
class WriteJournal(private val dir: File, private val write: (File, ByteArray) -> Unit = File::writeBytes) {

    /**
     * A write whose end nobody saw: the [ids] of its changes, the document as it was and as it was meant to
     * be. [done] are changes of a write before it that [before] holds already, though they still wait.
     */
    class Entry(val ids: Set<String>, val done: Set<String>, val before: ByteArray, val after: ByteArray, val beforeHash: String, val afterHash: String)

    /** Notes the write; throws [IOException] when that is not possible: then nothing may be written, and an older note still stands. */
    fun open(owner: Owner, uri: String, ids: Collection<String>, done: Collection<String>, before: ByteArray, after: ByteArray) {
        dir.mkdirs()
        // next to an older note and its bytes: they count until the new note is whole
        val slot = if (slotOf(owner) == "a") "b" else "a"
        write(beforeFile(owner, slot), before)
        write(afterFile(owner, slot), after)
        val json = JSONObject().put("uri", uri).put("ids", JSONArray(ids)).put("done", JSONArray(done)).put("before", LibraryCache.hashOf(before)).put("after", LibraryCache.hashOf(after)).put("slot", slot)
        replaceNote(owner, json.toString())
    }

    /** The unfinished write to the document [uri]; null when there is none, or its note is not whole. */
    fun load(owner: Owner, uri: String): Entry? {
        if (!note(owner).isFile) return null
        return try {
            val json = JSONObject(note(owner).readText())
            fun set(name: String) = json.getJSONArray(name).let { array -> (0 until array.length()).mapTo(HashSet()) { array.getString(it) } }
            val entry = Entry(set("ids"), set("done"), beforeFile(owner, json.getString("slot")).readBytes(), afterFile(owner, json.getString("slot")).readBytes(), json.getString("before"), json.getString("after"))
            entry.takeIf { json.getString("uri") == uri && LibraryCache.hashOf(it.before) == it.beforeHash && LibraryCache.hashOf(it.after) == it.afterHash }
        } catch (e: Exception) {
            null
        }
    }

    /** The write noted last did not begin: its changes are not in question. What an earlier write left behind stays noted. */
    fun notBegun(owner: Owner) {
        try {
            val json = JSONObject(note(owner).readText())
            replaceNote(owner, json.put("ids", JSONArray()).toString())
        } catch (e: Exception) {
            // the note as it was only asks about more changes than needed
        }
    }

    fun clear(owner: Owner) {
        note(owner).delete() // first: without a note the bytes mean nothing
        for (slot in listOf("a", "b")) {
            beforeFile(owner, slot).delete()
            afterFile(owner, slot).delete()
        }
    }

    /** Which of the two places for the bytes the note uses; null when there is no whole note. */
    private fun slotOf(owner: Owner): String? = try {
        JSONObject(note(owner).readText()).getString("slot")
    } catch (e: Exception) {
        null
    }

    /** The note is the old one or the new one at any moment, never half of one. */
    private fun replaceNote(owner: Owner, text: String) {
        val temp = File(dir, "writing-${owner.name}.tmp")
        write(temp, text.toByteArray())
        if (!temp.renameTo(note(owner))) throw IOException("The note could not be replaced")
    }

    private fun note(owner: Owner) = File(dir, "writing-${owner.name}.json")
    private fun beforeFile(owner: Owner, slot: String) = File(dir, "writing-${owner.name}-before-$slot.xlsx")
    private fun afterFile(owner: Owner, slot: String) = File(dir, "writing-${owner.name}-after-$slot.xlsx")
}
