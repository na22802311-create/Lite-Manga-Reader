package com.litemanga.reader

import com.litemanga.reader.database.MangaEntity
import com.litemanga.reader.library.LibItem
import com.litemanga.reader.library.buildItems
import com.litemanga.reader.library.cleanTitle
import com.litemanga.reader.library.NsfwTitles
import com.litemanga.reader.library.isAdult
import com.litemanga.reader.library.label
import com.litemanga.reader.library.looksAdult
import com.litemanga.reader.models.MangaFormat
import com.litemanga.reader.models.SortOrder
import com.litemanga.reader.reader.EpubParser
import com.litemanga.reader.utils.NaturalOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    @Test fun naturalOrderSortsNumbersByValue() {
        val sorted = listOf("p10.jpg", "p2.jpg", "P1.jpg", "p02a.jpg").sortedWith(NaturalOrder)
        assertEquals(listOf("P1.jpg", "p2.jpg", "p02a.jpg", "p10.jpg"), sorted)
    }

    @Test fun adultDetectionByName() {
        assertTrue(looksAdult("Cool Series 18+", ""))
        assertTrue(looksAdult("Chapter 01", "My Comic [R-18]"))
        assertTrue(looksAdult("NSFW pack_a3d984"))
        assertTrue(looksAdult("Komik Dewasa"))
        assertFalse(looksAdult("Chapter 18", "Crimson Reset"))
        assertFalse(looksAdult("Chapter 18+19"))
        assertFalse(looksAdult("Kedewasaan", "xxxHOLiC"))
        // source-site folders
        assertTrue(looksAdult("Doujindesu (ID)"))
        assertTrue(looksAdult("NHentai.xxx (ALL)"))
        assertTrue(looksAdult("Manhwa18.cc (ALL)"))
        assertTrue(looksAdult("Uncensored Manga (EN)"))
        assertTrue(looksAdult("ComicLand (EN)"))
        assertTrue(looksAdult("FAKKU (EN)"))
        assertTrue(looksAdult("fakku.net"))
        assertFalse(looksAdult("MG Komik (ID)", "West Manga (ID)", "KomikIndoID (ID)"))
    }

    @Test fun docIdFromFilePath() {
        assertEquals("primary:MH/downloads/A/Chapter 01.cbz", com.litemanga.reader.library.docIdFromPath("/storage/emulated/0/MH/downloads/A/Chapter 01.cbz"))
        assertEquals("primary:x/y.cbz", com.litemanga.reader.library.docIdFromPath("/sdcard/x/y.cbz"))
        assertEquals("1A2B-3C4D:Comics/y.cbz", com.litemanga.reader.library.docIdFromPath("/storage/1A2B-3C4D/Comics/y.cbz"))
        assertNull(com.litemanga.reader.library.docIdFromPath("/data/user/0/app/cache/y.cbz"))
    }

    @Test fun tempNamesAreSkipped() {
        assertTrue(com.litemanga.reader.library.isTempName("Chapter 09.1_56fb71_tmp"))
        assertTrue(com.litemanga.reader.library.isTempName("Chapter 01.cbz.tmp"))
        assertTrue(com.litemanga.reader.library.isTempName("a.cbz.part"))
        assertFalse(com.litemanga.reader.library.isTempName("Chapter 09.1_56fb71"))
        assertFalse(com.litemanga.reader.library.isTempName("Attempt 2.cbz"))
    }

    @Test fun adultDetectionByTitleList() {
        NsfwTitles.load(sequenceOf("# comment", "Love Quest", "Ab"))
        try {
            assertTrue(NsfwTitles.has("love-quest!"))
            assertFalse(NsfwTitles.has("Ab")) // too short to be a safe match
            assertFalse(NsfwTitles.has("Crimson Reset"))
        } finally {
            NsfwTitles.load(emptySequence())
        }
        assertTrue(looksAdult("Tsumino"))
        assertTrue(looksAdult("hitomi.la"))
        assertFalse(looksAdult("Hitomi-chan wa Sunao"))
    }

    @Test fun adultDetectionUsesSourceFolderInPath() {
        val uri = "content://x/tree/a/document/primary%3AMH%2Fdownloads%2FDoujindesu%20(ID)%2FLove%20Quest%2FChapter%2001.cbz"
        assertTrue(MangaEntity(uri = uri, title = "Chapter 01", format = "ZIP", folder = "Love Quest", addedAt = 0).isAdult())
        val ok = "content://x/tree/a/document/primary%3AMH%2Fdownloads%2FMG%20Komik%20(ID)%2FCrimson%20Reset%2FChapter%2001.cbz"
        assertFalse(MangaEntity(uri = ok, title = "Chapter 01", format = "ZIP", folder = "Crimson Reset", addedAt = 0).isAdult())
    }

    @Test fun formatDetection() {
        assertEquals(MangaFormat.ZIP, MangaFormat.fromName("a.CBZ"))
        assertEquals(MangaFormat.RAR, MangaFormat.fromName("a.cbr"))
        assertEquals(MangaFormat.SEVEN_Z, MangaFormat.fromName("a.7z"))
        assertEquals(MangaFormat.TAR, MangaFormat.fromName("a.cbt"))
        assertEquals(MangaFormat.PDF, MangaFormat.fromName("a.pdf"))
        assertEquals(MangaFormat.EPUB, MangaFormat.fromName("a.epub"))
        assertEquals(MangaFormat.IMAGE, MangaFormat.fromName("a.AVIF"))
        assertNull(MangaFormat.fromName("a.docx"))
        assertNull(MangaFormat.fromName("noextension"))
    }

    @Test fun imageFilterSkipsJunk() {
        assertTrue(MangaFormat.isImage("ch1/001.png"))
        assertFalse(MangaFormat.isImage("__MACOSX/ch1/001.png"))
        assertFalse(MangaFormat.isImage("ch1/._001.png"))
        assertFalse(MangaFormat.isImage("ch1/readme.txt"))
    }

    @Test fun resolvePath() {
        assertEquals("OEBPS/images/a.jpg", EpubParser.resolvePath("OEBPS/text", "../images/a.jpg"))
        assertEquals("images/a.jpg", EpubParser.resolvePath("", "./images/a.jpg#x"))
        assertEquals("x/a.jpg", EpubParser.resolvePath("OEBPS", "/x/a.jpg"))
    }

    @Test fun epubFollowsSpineOrder() {
        val files = mapOf(
            "META-INF/container.xml" to """<container><rootfiles><rootfile full-path="OEBPS/content.opf"/></rootfiles></container>""",
            "OEBPS/content.opf" to """<package><manifest>
                <item id="p1" href="text/p1.xhtml" media-type="application/xhtml+xml"/>
                <item id="p2" href="text/p2.xhtml" media-type="application/xhtml+xml"/>
                </manifest><spine><itemref idref="p2"/><itemref idref="p1"/></spine></package>""",
            "OEBPS/text/p1.xhtml" to """<html><body><img src="../images/a.jpg"/></body></html>""",
            "OEBPS/text/p2.xhtml" to """<html><body><svg><image xlink:href="../images/b.jpg"/></svg></body></html>""",
            "OEBPS/images/a.jpg" to "", "OEBPS/images/b.jpg" to "",
        )
        val order = EpubParser.pageOrder(files.keys) { files[it] }
        assertEquals(listOf("OEBPS/images/b.jpg", "OEBPS/images/a.jpg"), order)
    }

    @Test fun epubWithoutMetadataFallsBackToNaturalOrder() {
        val names = listOf("img/10.jpg", "img/2.jpg", "x.txt")
        assertEquals(listOf("img/2.jpg", "img/10.jpg"), EpubParser.pageOrder(names) { null })
    }

    private fun ch(id: Long, title: String, folder: String) =
        MangaEntity(id = id, uri = "u$id", title = title, format = "ZIP", folder = folder, addedAt = id)

    @Test fun cleanTitleStripsDownloaderHash() {
        assertEquals("Chapter 01", cleanTitle("Chapter 01_a3d984"))
        assertEquals("Chapter 02", cleanTitle("Chapter 02_166218"))
        assertEquals("Chapter 1", cleanTitle("Chapter 1"))
    }

    @Test fun foldersBecomeSeriesInChapterOrder() {
        val list = listOf(
            ch(1, "Chapter 10_aaaaaa", "Crimson Reset"), ch(2, "Chapter 02_bbbbbb", "Crimson Reset"),
            ch(3, "Chapter 01_cccccc", "Crimson Reset"), ch(4, "One shot", "Lonely"), ch(5, "Loose file", ""),
        )
        val items = buildItems(list, true, SortOrder.NAME)
        assertEquals(3, items.size)
        val series = items.filterIsInstance<LibItem.Series>().single()
        assertEquals("Crimson Reset", series.g.name)
        assertEquals(listOf(3L, 2L, 1L), series.g.chapters.map { it.id })
        assertEquals("Crimson Reset · Chapter 01", series.g.chapters.first().label())
        assertEquals(5, buildItems(list, false, SortOrder.NAME).size)
    }
}
