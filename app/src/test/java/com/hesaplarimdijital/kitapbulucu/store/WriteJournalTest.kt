package com.hesaplarimdijital.kitapbulucu.store

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.model.Owner
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException

/** Needs Robolectric for org.json. */
@RunWith(AndroidJUnit4::class)
class WriteJournalTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val before = byteArrayOf(1, 2)
    private val after = byteArrayOf(1, 2, 3)

    private fun journal() = WriteJournal(folder.root)
    private fun file(name: String) = File(folder.root, name)

    @Test
    fun aWriteIsKnownAfterARestartUntilItIsSettled() {
        journal().open(Owner.DAD, "content://a", listOf("x", "y"), listOf("z"), before, after)
        val entry = journal().load(Owner.DAD, "content://a")!!
        assertEquals(setOf("x", "y"), entry.ids)
        assertEquals(setOf("z"), entry.done)
        assertArrayEquals(before, entry.before)
        assertArrayEquals(after, entry.after)
        assertNull(journal().load(Owner.ME, "content://a"))
        assertNull(journal().load(Owner.DAD, "content://b")) // the list has another file by now
        journal().clear(Owner.DAD)
        assertNull(journal().load(Owner.DAD, "content://a"))
        assertEquals(emptyList<File>(), folder.root.listFiles()!!.toList())
    }

    @Test
    fun aWriteThatDidNotBeginLeavesOnlyWhatWasDoneBefore() {
        val journal = journal()
        journal.open(Owner.DAD, "content://a", listOf("x"), listOf("z"), before, after)
        journal.notBegun(Owner.DAD)
        val entry = journal.load(Owner.DAD, "content://a")!!
        assertEquals(emptySet<String>(), entry.ids)
        assertEquals(setOf("z"), entry.done)
    }

    @Test
    fun aNoteThatIsNotWholeSaysNothing() {
        val journal = journal()
        journal.open(Owner.DAD, "content://a", listOf("x"), emptyList(), before, after)
        file("writing-DAD-before-a.xlsx").writeBytes(byteArrayOf(1))
        assertNull(journal.load(Owner.DAD, "content://a"))
        journal.open(Owner.DAD, "content://a", listOf("x"), emptyList(), before, after)
        assertNotNull(journal.load(Owner.DAD, "content://a"))
        file("writing-DAD.json").writeText("{\"uri\":")
        assertNull(journal.load(Owner.DAD, "content://a"))
    }

    /** Whatever step of the next note fails (a full device, the app killed), the last write is still known as it was. */
    @Test
    fun aNoteThatCannotBeWrittenStopsTheWriteAndLeavesTheOldOne() {
        for (failing in 1..3) for (half in listOf(false, true)) {
            journal().open(Owner.DAD, "content://a", listOf("x"), listOf("z"), before, after)
            var step = 0
            val full = WriteJournal(folder.root) { file, bytes ->
                if (++step == failing) {
                    if (half) file.writeBytes(bytes.copyOf(bytes.size / 2))
                    throw IOException("no space left")
                }
                file.writeBytes(bytes)
            }
            try {
                full.open(Owner.DAD, "content://a", listOf("y"), emptyList(), after, before)
                fail("a write without its note")
            } catch (e: IOException) {
                val entry = journal().load(Owner.DAD, "content://a")!!
                assertEquals(setOf("x"), entry.ids)
                assertEquals(setOf("z"), entry.done)
                assertArrayEquals(before, entry.before)
                assertArrayEquals(after, entry.after)
            }
        }
        journal().open(Owner.DAD, "content://a", listOf("y"), emptyList(), after, before)
        assertEquals(setOf("y"), journal().load(Owner.DAD, "content://a")!!.ids)
    }
}
