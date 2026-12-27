package com.hesaplarimdijital.kitapbulucu.store

import com.hesaplarimdijital.kitapbulucu.model.Owner
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A copy of each file as it was right before the app wrote it, in the app's private storage;
 * the last [KEEP] per owner stay (ARCHITECTURE 7).
 */
class Backups(private val dir: File, private val keep: Int = KEEP, private val write: (File, ByteArray) -> Unit = File::writeBytes) {

    class Backup(val file: File, val at: Long)

    /** Saves [bytes] as a backup stamped [at] and drops the oldest beyond [keep], but never [keeping], the one being put back. */
    fun save(owner: Owner, bytes: ByteArray, at: Long, keeping: File? = null): File {
        val folder = File(dir, owner.name)
        folder.mkdirs()
        val stamp = FORMAT.format(Date(at))
        // numbered after the last one of this second, never into a gap: the oldest of them may be gone already
        val last = list(owner).filter { it.file.name.startsWith(stamp) }.maxOfOrNull { numberOf(it.file) }
        val target = File(folder, if (last == null) "$stamp.xlsx" else "$stamp-${last + 1}.xlsx")
        // half a copy (a full device, the app killed) must not count as one of the backups and push a real one out
        val temp = File(folder, "${target.name}.tmp")
        try {
            write(temp, bytes)
            if (!temp.renameTo(target)) throw IOException("The backup could not be put in its place")
        } finally {
            temp.delete()
        }
        prune(owner, target, keeping)
        return target
    }

    /** Newest first. */
    fun list(owner: Owner): List<Backup> =
        File(dir, owner.name).listFiles { f -> f.isFile && f.name.endsWith(".xlsx") }
            ?.map { Backup(it, it.lastModified()) }
            // "…-120000.xlsx", then "…-120000-1.xlsx" made in the same second: the number counts, not the letters
            ?.sortedWith(compareByDescending<Backup> { it.file.name.take(STAMP_LENGTH) }.thenByDescending { numberOf(it.file) })
            .orEmpty()

    private fun numberOf(file: File): Int = file.name.drop(STAMP_LENGTH).removeSuffix(".xlsx").removePrefix("-").toIntOrNull() ?: 0

    /** Drops the oldest beyond [keep], never the copy just [made] (the device's clock may have been set back). */
    private fun prune(owner: Owner, made: File, keeping: File?) {
        list(owner).filter { it.file != made }.drop(keep - 1).filter { it.file != keeping }.forEach { it.file.delete() }
    }

    companion object {
        const val KEEP = 10
        private const val STAMP_LENGTH = 17
        private val FORMAT get() = SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.ROOT)
    }
}
