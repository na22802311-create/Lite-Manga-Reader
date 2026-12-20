package com.litemanga.reader

import com.litemanga.reader.library.docKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DocKeyTest {
    @Test fun sameFileThroughDifferentGrantsHasSameKey() {
        val a = "content://com.android.externalstorage.documents/tree/primary%3AMH/document/primary%3AMH%2Fa.cbz"
        val b = "content://com.android.externalstorage.documents/tree/primary%3AMH%2Fdownloads/document/primary%3AMH%2Fa.cbz"
        val c = "content://com.android.externalstorage.documents/document/primary%3AMH%2Fa.cbz"
        assertEquals(docKey(a), docKey(b))
        assertEquals(docKey(a), docKey(c))
    }

    @Test fun differentFilesDiffer() {
        val a = "content://x.documents/document/primary%3Aa.cbz"
        val b = "content://x.documents/document/primary%3Ab.cbz"
        assertNotEquals(docKey(a), docKey(b))
    }

    @Test fun nonDocumentUriIsReturnedAsIs() {
        assertEquals("file:///sdcard/a.cbz", docKey("file:///sdcard/a.cbz"))
    }
}
