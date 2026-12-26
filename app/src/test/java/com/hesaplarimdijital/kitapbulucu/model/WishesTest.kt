package com.hesaplarimdijital.kitapbulucu.model

import com.hesaplarimdijital.kitapbulucu.xlsx.Sheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WishesTest {

    private fun sheet(vararg rows: List<String>) = Sheet("Alınacaklar", rows.toList())

    @Test
    fun knowsTheSheetByItsNameHoweverItWasTyped() {
        for (name in listOf("Alınacaklar", "ALINACAKLAR", "alinacaklar", "ALİNACAKLAR", "  Alinacaklar ", "alınacaklar\u00A0")) assertTrue(name, Wishes.isSheetName(name))
        for (name in listOf("", "Babam", "Alınacaklar 2", "Alınacak", "Alınanlar")) assertFalse(name, Wishes.isSheetName(name))
    }

    @Test
    fun readsItsFourColumnsAndCarriesEveryOther() {
        val parsed = Wishes.parse(
            sheet(
                listOf("Yazar", "KİTAP ADI", "Adet", "Fiyat", "Notlar", "Raf"),
                listOf("Halit Oruç", " Sefil  Fenerciler ", "2 tane", "120", "Ali önerdi", ""),
                listOf("", "Kar Tanesi", "", "", "", "", "Ayşe'ye de sor"),
            ),
        )
        assertTrue(parsed.rewritable)
        assertEquals(listOf("Adet", "Fiyat", ""), parsed.table.extraHeaders) // Raf holds nothing; the last one has no heading
        assertEquals(
            listOf(
                Book("Sefil Fenerciler", "Halit Oruç", note = "Ali önerdi", extra = listOf("2 tane", "120", "")),
                Book("Kar Tanesi", extra = listOf("", "", "Ayşe'ye de sor")),
            ),
            parsed.table.books,
        )
    }

    @Test
    fun whatItWritesReadsBackTheSame() {
        val table = BookTable(
            listOf(
                Book("Sefil Fenerciler", "Halit Oruç", publisher = "Pusula", note = "Ali önerdi", extra = listOf("2 tane", "x")),
                Book("Kitap", "Yazar", extra = listOf("", "")), // looks like the header row, but is a wish
            ),
            listOf("Adet", ""),
        )
        val spec = Wishes.toSheetSpec(table, "Alınacaklar")!!
        assertEquals(listOf("Kitap Adı", "Yazar", "Yayınevi", "Not", "Adet", ""), spec.header)
        assertTrue(spec.numericColumns.isEmpty())
        assertFalse(spec.plain)
        val back = Wishes.parse(Sheet(spec.name, listOf(spec.header) + spec.rows))
        assertTrue(back.rewritable)
        assertEquals(table.books, back.table.books)
        assertEquals(table.extraHeaders, back.table.extraHeaders)
    }

    @Test
    fun anEmptyListHasNoSheetUnlessItHoldsSomebodysColumns() {
        assertNull(Wishes.toSheetSpec(BookTable(emptyList()), "Alınacaklar"))
        assertNull(Wishes.toSheetSpec(Wishes.parse(sheet(listOf("Kitap Adı", "Yazar", "Raf"))).table, "Alınacaklar"))
        assertEquals(
            listOf("Kitap Adı", "Yazar", "Yayınevi", "Not", "Fiyat"),
            Wishes.toSheetSpec(Wishes.parse(sheet(listOf("Kitap Adı", "Yazar", "Fiyat"))).table, "Alınacaklar")!!.header,
        )
    }

    @Test
    fun aSheetThatWouldLoseSomethingIsNotRewritable() {
        assertTrue(Wishes.parse(sheet()).rewritable)
        assertTrue(Wishes.parse(sheet(emptyList(), listOf("", " "))).rewritable)
        val noHeader = Wishes.parse(sheet(listOf("Sefil Fenerciler", "Halit Oruç")))
        assertFalse(noHeader.rewritable)
        assertTrue(noHeader.table.books.isEmpty())
        val lineAbove = Wishes.parse(sheet(listOf("Kitap fuarında bakılacaklar"), listOf("Kitap Adı", "Yazar"), listOf("Kar Tanesi", "Orhan Pamir")))
        assertFalse(lineAbove.rewritable) // the line above the header would be lost
        assertEquals(listOf("Kar Tanesi"), lineAbove.table.books.map { it.title }) // but the list can be shown
        assertTrue(Wishes.parse(sheet(emptyList(), listOf("Kitap Adı", "Yazar"), listOf("Kar Tanesi"))).rewritable) // an empty row above is nothing
    }

    @Test
    fun aRowPutBackFindsItsColumnsByTheirNames() {
        val book = Book("Kar Tanesi", extra = listOf("2", "120", "", "sor"))
        val headings = listOf("Adet", "Fiyat", "Dil", "")
        val same = ArrayList(headings)
        assertEquals(book, Wishes.place(book, headings, same))
        assertEquals(headings, same)
        val moved = arrayListOf("FİYAT", "Sıra")
        assertEquals(listOf("120", "", "2", "sor"), Wishes.place(book, headings, moved).extra)
        assertEquals(listOf("FİYAT", "Sıra", "Adet", ""), moved)
    }

    @Test
    fun warnsAboutAWishAlreadyListed() {
        val noAuthor = Book("Sefil Fenerciler")
        val withAuthor = Book("SEFİL FENERCİLER", "Halit Oruc")
        val wishes = listOf(noAuthor, withAuthor, Book("Kar Tanesi", "Orhan Pamir"))
        assertSame(withAuthor, Wishes.duplicate(wishes, " sefil fenerciler", "Halit Oruç")) // the same author wins over none
        assertSame(noAuthor, Wishes.duplicate(wishes, "Sefil Fenerciler", ""))
        assertSame(noAuthor, Wishes.duplicate(wishes, "Sefil Fenerciler", "Başka Biri"))
        assertSame(withAuthor, Wishes.duplicate(wishes, "Sefil Fenerciler", "", except = noAuthor))
        assertNull(Wishes.duplicate(wishes, "Kar Tanesi", "Başka Biri"))
        assertNull(Wishes.duplicate(wishes, "Kar Tanesi", "Orhan Pamir", except = wishes[2]))
        assertNull(Wishes.duplicate(listOf(Book("", "Orhan Pamir")), "", "Orhan Pamir"))
    }

    @Test
    fun tellsWhoOwnsAWishAndWhere() {
        val owned = OwnedBooks.of(
            mapOf(
                Owner.DAD to BookTable(listOf(Book("SEFİL FENERCİLER", "", "A1", 2), Book("Kar Tanesi", "Orhan Pamir", "B4"), Book("Kar Tanesi", "Başka Biri", "B5"))),
                Owner.ME to BookTable(listOf(Book("Sefil Fenerciler", "Halit Oruç", "3", signed = true))),
            ),
        )
        // same author first (mine), then the father's row that has none; the signed mark does not matter
        assertEquals(listOf(Owner.ME to "3", Owner.DAD to "A1"), owned.find(Book("Sefil Fenerciler", "HALİT ORUÇ")).map { it.owner to it.book.shelf })
        assertEquals(listOf("A1"), owned.find("sefil fenerciler", "Orhan Pamir").map { it.book.shelf }) // another author, but the father's row has none
        assertEquals(listOf("B4"), owned.find("Kar Tanesi", "orhan pamir").map { it.book.shelf })
        assertEquals(listOf("B4", "B5"), owned.find("Kar Tanesi", "").map { it.book.shelf })
        assertTrue(owned.find("Kar", "").isEmpty())
        assertTrue(owned.find("", "").isEmpty())
        assertTrue(OwnedBooks.of(mapOf(Owner.DAD to null)).find("Kar Tanesi", "").isEmpty())
    }

    @Test
    fun aBoughtWishBecomesALibraryBook() {
        val wish = Book("Kar Tanesi", "Orhan Pamir", publisher = "Pusula", note = "Ali önerdi", extra = listOf("120"))
        assertEquals(
            Book("Kar Tanesi", "Orhan Pamir", shelf = "", copies = 1, publisher = "Pusula", note = "Ali önerdi", extra = listOf("", "")),
            Wishes.toLibraryBook(wish, BookTable(emptyList(), listOf("Dil", "Boy"))),
        )
        assertEquals(emptyList<String>(), Wishes.toLibraryBook(wish, null).extra)
    }
}
