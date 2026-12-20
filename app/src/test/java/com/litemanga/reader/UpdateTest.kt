package com.litemanga.reader

import com.litemanga.reader.update.isNewer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateTest {
    @Test fun newerPatchMinorMajor() {
        assertTrue(isNewer("1.0.1", "1.0.0"))
        assertTrue(isNewer("1.1.0", "1.0.9"))
        assertTrue(isNewer("2.0.0", "1.99.99"))
    }

    @Test fun sameOrOlderIsNotNewer() {
        assertFalse(isNewer("1.0.0", "1.0.0"))
        assertFalse(isNewer("1.0.0", "1.0.1"))
        assertFalse(isNewer("1.9.0", "1.10.0")) // numeric, not text, comparison
    }

    @Test fun tagPrefixAndMissingPartsAreTolerated() {
        assertTrue(isNewer("v1.2.0", "1.1.9"))
        assertFalse(isNewer("v1.2", "1.2.0"))
        assertTrue(isNewer("1.2.1", "1.2"))
    }
}
