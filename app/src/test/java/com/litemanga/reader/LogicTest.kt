package com.litemanga.reader

import com.litemanga.reader.models.MangaFormat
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
}
