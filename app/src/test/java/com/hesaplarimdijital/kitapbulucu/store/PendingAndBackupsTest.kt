package com.hesaplarimdijital.kitapbulucu.store

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hesaplarimdijital.kitapbulucu.model.Book
import com.hesaplarimdijital.kitapbulucu.model.BookList
import com.hesaplarimdijital.kitapbulucu.model.Owner
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException

/** Needs Robolectric for org.json. */
@RunWith(AndroidJUnit4::class)
class PendingAndBackupsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val book = Book("Çatıdaki Rasathane", "Ayşe İnce", "C2", 2, true, "Kuyu & Kalem", "1998", "9786050000017", "Kapak \"yırtık\"", listOf("Türkçe", ""))

    @Test
    fun pendingChangesSurviveARestart() {
        val file = File(folder.root, "pending.json")
        val first = PendingChanges(file)
        val add = Change.Add(Owner.ME, book, at = 5L)
        val edit = Change.Edit(Owner.DAD, book, book.copy(shelf = "D1"), at = 6L)
        val remove = Change.Remove(Owner.ME, book.copy(signed = false), at = 7L)
        first.add(add)
        first.add(edit)
        first.add(remove)
        assertTrue(file.isFile)

        val second = PendingChanges(file)
        assertEquals(listOf(add, edit, remove), second.all())
        assertEquals(listOf(add, remove), second.forOwner(Owner.ME))
        second.remove(listOf(add.id, remove.id))
        assertEquals(listOf(edit), PendingChanges(file).all())
        second.discard(second.forOwner(Owner.DAD).map { it.id })
        assertFalse(file.exists()) // nothing pending, nothing on disk
        assertEquals(emptyList<Change>(), PendingChanges(file).all())
    }

    @Test
    fun whatAnEditWaitsForSurvivesARestart() {
        val file = File(folder.root, "pending.json")
        val add = Change.Add(Owner.ME, book, at = 5L)
        val waiting = Change.Edit(Owner.DAD, book, book.copy(copies = 1), at = 5L, waitFor = add.id)
        PendingChanges(file).addAll(listOf(add, waiting))
        assertEquals(listOf(add, waiting), PendingChanges(file).all())

        // a file from before edits could wait
        file.writeText("""{"changes":[{"type":"edit","owner":"DAD","id":"e","at":1,"before":{"title":"Kar","copies":2},"after":{"title":"Kar"}}]}""")
        assertEquals(Change.Edit(Owner.DAD, Book("Kar", copies = 2), Book("Kar"), "e", 1L), PendingChanges(file).all().single())
    }

    @Test
    fun whichListAChangeIsForSurvivesARestart() {
        val file = File(folder.root, "pending.json")
        val wish = Book("Kar Tanesi", "Orhan Pamir", extra = listOf("120"))
        val changes = listOf(
            Change.Add(Owner.ME, book, at = 5L),
            Change.Add(Owner.ME, wish, at = 5L, list = BookList.WISHES),
            Change.Add(Owner.ME, wish, at = 5L, list = BookList.WISHES, headings = listOf("Fiyat")),
            Change.Edit(Owner.DAD, wish, wish.copy(note = "acil"), at = 6L, list = BookList.WISHES),
            Change.Remove(Owner.ME, wish, at = 7L, waitFor = "x", list = BookList.WISHES),
        )
        assertEquals(changes, changes.map { ChangeJson.fromJson(JSONObject(ChangeJson.toJson(it).toString())) })
        PendingChanges(file).addAll(changes.take(4))
        assertEquals(changes.take(4), PendingChanges(file).all())
        assertFalse(ChangeJson.toJson(changes[0]).has("list")) // a library change is stored as it always was

        // a file from before the to-buy list, and a list this version does not know
        file.writeText("""{"changes":[{"type":"add","owner":"ME","id":"a","at":1,"book":{"title":"Kar"}},{"type":"add","owner":"ME","id":"b","at":1,"list":"LOANS","book":{"title":"Kar"}}]}""")
        assertEquals(listOf(Change.Add(Owner.ME, Book("Kar"), "a", 1L, BookList.LIBRARY)), PendingChanges(file).all())
    }

    @Test
    fun droppingAChangeDropsWhatWaitsForIt() {
        val file = File(folder.root, "pending.json")
        val pending = PendingChanges(file)
        val add = Change.Add(Owner.ME, book)
        val waiting = Change.Edit(Owner.DAD, book, book.copy(copies = 1), waitFor = add.id)
        val chained = Change.Remove(Owner.DAD, book, waitFor = waiting.id)
        val unrelated = Change.Edit(Owner.DAD, book, book.copy(note = "x"))
        pending.addAll(listOf(add, waiting, chained, unrelated))
        pending.discard(pending.forOwner(Owner.ME).map { it.id })
        assertEquals(listOf(unrelated), pending.all())
        assertEquals(listOf(unrelated), PendingChanges(file).all())

        // written, not dropped: what waited stays and may go
        pending.addAll(listOf(add, waiting))
        pending.remove(listOf(add.id))
        assertEquals(listOf(unrelated, waiting), pending.all())
    }

    @Test
    fun whatWaitsForAnUnreadableRecordIsNotReleased() {
        val file = File(folder.root, "pending.json")
        file.writeText("""{"changes":[{"type":"teleport","owner":"ME","id":"x"},{"type":"remove","owner":"DAD","id":"y","waitFor":"x","before":{"title":"Kar"}},{"type":"remove","owner":"DAD","id":"z","waitFor":"written","before":{"title":"Kül"}}]}""")
        assertEquals(listOf("z"), PendingChanges(file).all().map { it.id })
    }

    @Test
    fun aFullDeviceKeepsTheChangesInMemory() {
        val file = File(folder.root, "pending.json")
        File(folder.root, "pending.json.tmp").mkdirs() // the file cannot be written
        val pending = PendingChanges(file)
        pending.add(Change.Add(Owner.ME, book))
        assertEquals(1, pending.all().size)
    }

    @Test
    fun anUnreadablePendingFileIsSetAsideNotLost() {
        val file = File(folder.root, "pending.json")
        file.writeText("{bozuk")
        val pending = PendingChanges(file)
        assertEquals(emptyList<Change>(), pending.all())
        assertFalse(file.exists())
        assertTrue(folder.root.listFiles()!!.any { it.name.startsWith("pending.json.bozuk-") })
    }

    @Test
    fun unknownRecordsAreSkippedNotFatal() {
        val file = File(folder.root, "pending.json")
        file.writeText("""{"changes":[{"type":"teleport","owner":"DAD","id":"x"},{"type":"add","owner":"DAD","id":"y","at":1,"book":{"title":"Kar"}}]}""")
        val all = PendingChanges(file).all()
        assertEquals(1, all.size)
        assertEquals(Book("Kar"), (all.single() as Change.Add).book)
    }

    @Test
    fun booksRoundTripThroughJson() {
        assertEquals(book, ChangeJson.book(ChangeJson.book(book)))
        assertEquals(Book("Kar"), ChangeJson.book(ChangeJson.book(Book("Kar"))))
    }

    @Test
    fun backupsKeepTheLastTen() {
        val backups = Backups(File(folder.root, "backups"))
        for (i in 1..12) backups.save(Owner.DAD, byteArrayOf(i.toByte()), 1_700_000_000_000L + i * 60_000L)
        val kept = backups.list(Owner.DAD)
        assertEquals(10, kept.size)
        assertEquals(12.toByte(), kept.first().file.readBytes().single()) // newest first
        assertEquals(3.toByte(), kept.last().file.readBytes().single())
        assertEquals(emptyList<Backups.Backup>(), backups.list(Owner.ME))
    }

    @Test
    fun aBackupMadeAfterTheClockWasSetBackStays() {
        val backups = Backups(File(folder.root, "backups"))
        for (i in 1..10) backups.save(Owner.DAD, byteArrayOf(i.toByte()), 1_700_000_000_000L + i * 60_000L)
        val made = backups.save(Owner.DAD, byteArrayOf(11), 1_600_000_000_000L)
        assertTrue(made.isFile)
        assertEquals(10, backups.list(Owner.DAD).size)
    }

    @Test
    fun aBackupThatCouldNotBeWrittenPushesNoneOut() {
        val folder = File(folder.root, "backups")
        val backups = Backups(folder)
        for (i in 1..10) backups.save(Owner.DAD, byteArrayOf(i.toByte()), 1_700_000_000_000L + i * 60_000L)
        val kept = backups.list(Owner.DAD).map { it.file.name }
        val full = Backups(folder) { file, bytes ->
            file.writeBytes(bytes.copyOf(bytes.size / 2))
            throw IOException("no space left")
        }
        repeat(12) {
            try {
                full.save(Owner.DAD, byteArrayOf(1, 2), 1_700_000_900_000L + it * 60_000L)
                fail("saved")
            } catch (e: IOException) {
                // the caller writes nothing then
            }
        }
        assertEquals(kept, backups.list(Owner.DAD).map { it.file.name })
        backups.save(Owner.DAD, byteArrayOf(11), 1_700_005_000_000L)
        assertEquals(kept.dropLast(1), backups.list(Owner.DAD).drop(1).map { it.file.name })
    }

    @Test
    fun twoBackupsInTheSameSecondBothStay() {
        val backups = Backups(File(folder.root, "backups"))
        val a = backups.save(Owner.ME, byteArrayOf(1), 1_700_000_000_000L)
        val b = backups.save(Owner.ME, byteArrayOf(2), 1_700_000_000_000L)
        assertTrue(a.name != b.name)
        assertEquals(2, backups.list(Owner.ME).size)
        for (i in 3..12) backups.save(Owner.ME, byteArrayOf(i.toByte()), 1_700_000_000_000L)
        assertEquals((12 downTo 3).toList(), backups.list(Owner.ME).map { it.file.readBytes().single().toInt() }) // newest first, the two oldest gone
    }
}
