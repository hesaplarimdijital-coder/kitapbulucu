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
        file("writing-DAD-before.xlsx").writeBytes(byteArrayOf(1))
        assertNull(journal.load(Owner.DAD, "content://a"))
        journal.open(Owner.DAD, "content://a", listOf("x"), emptyList(), before, after)
        assertNotNull(journal.load(Owner.DAD, "content://a"))
        file("writing-DAD.json").writeText("{\"uri\":")
        assertNull(journal.load(Owner.DAD, "content://a"))
    }

    @Test
    fun aNoteThatCannotBeWrittenStopsTheWrite() {
        file("writing-DAD-after.xlsx").mkdirs()
        try {
            journal().open(Owner.DAD, "content://a", listOf("x"), emptyList(), before, after)
        } catch (e: IOException) {
            assertNull(journal().load(Owner.DAD, "content://a"))
            return
        }
        fail("a write without its note")
    }
}
