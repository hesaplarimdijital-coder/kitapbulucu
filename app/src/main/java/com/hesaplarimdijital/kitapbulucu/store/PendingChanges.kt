package com.hesaplarimdijital.kitapbulucu.store

import com.hesaplarimdijital.kitapbulucu.model.Owner
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * Changes not yet written to their file, kept on disk so that nothing is lost when the app is
 * closed before a write succeeds (ARCHITECTURE 7). The file is rewritten whole on every change;
 * it holds at most a handful of records.
 */
class PendingChanges(private val file: File) {
    private val changes = ArrayList<Change>()
    private var loaded = false

    /** True when the file of an earlier run could not be read: changes that were waiting in it are not in their Excel file. */
    val unreadable: Boolean
        @Synchronized get() {
            ensureLoaded()
            return setAside
        }
    private var setAside = false

    @Synchronized
    fun all(): List<Change> {
        ensureLoaded()
        return changes.toList()
    }

    @Synchronized
    fun forOwner(owner: Owner): List<Change> = all().filter { it.owner == owner }

    @Synchronized
    fun add(change: Change) {
        ensureLoaded()
        changes.add(change)
        save()
    }

    /** Many changes with one save: a merge of thousands of books writes the file once. */
    @Synchronized
    fun addAll(added: Collection<Change>) {
        ensureLoaded()
        changes.addAll(added)
        save()
    }

    /** Takes out changes that have been written; whatever waited for them may go now. */
    @Synchronized
    fun remove(ids: Collection<String>) {
        ensureLoaded()
        if (changes.removeAll { it.id in ids }) save()
    }

    /**
     * Drops [owner]'s changes unwritten. A change to the other file that waits for one of them goes
     * with it: the book was never written to its new place, so it must not leave the old one.
     */
    @Synchronized
    fun clear(owner: Owner) {
        ensureLoaded()
        val dropped = changes.filter { it.owner == owner }.mapTo(HashSet()) { it.id }
        if (dropped.isEmpty()) return
        drop(dropped)
        save()
    }

    /** Drops the changes with these [ids] unwritten, and what waits for them, as [clear] does. */
    @Synchronized
    fun discard(ids: Collection<String>) {
        ensureLoaded()
        drop(HashSet(ids))
        save()
    }

    /** Removes the changes with these [ids] and, step by step, every change that waits for a removed one. */
    private fun drop(ids: MutableSet<String>) {
        do {
            val waiting = changes.filter { it.id !in ids && it.waitFor in ids }
            waiting.mapTo(ids) { it.id }
        } while (waiting.isNotEmpty())
        changes.removeAll { it.id in ids }
    }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        if (!file.isFile) return
        try {
            val array = JSONObject(file.readText()).optJSONArray("changes") ?: return
            val skipped = HashSet<String>()
            for (i in 0 until array.length()) {
                val json = array.getJSONObject(i)
                val change = ChangeJson.fromJson(json)
                if (change != null) changes.add(change) else skipped.add(json.optString("id"))
            }
            drop(skipped) // a record that cannot be read will never be written: what waits for it must not go either
        } catch (e: Exception) {
            // an unreadable pending file is kept aside rather than silently dropped
            setAside = true
            file.renameTo(File(file.parentFile, file.name + ".bozuk-" + System.currentTimeMillis()))
        }
    }

    /**
     * Writes the file. On a full device the changes stay in memory and are written to their Excel file as
     * usual; the older pending file stays as it was.
     */
    private fun save() {
        try {
            write()
        } catch (e: IOException) {
            // nothing more to do here: see above
        }
    }

    private fun write() {
        file.parentFile?.mkdirs()
        if (changes.isEmpty()) {
            file.delete()
            return
        }
        val json = JSONObject().put("changes", JSONArray().apply { changes.forEach { put(ChangeJson.toJson(it)) } })
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(json.toString())
        if (!temp.renameTo(file)) {
            file.writeText(json.toString())
            temp.delete()
        }
    }
}
