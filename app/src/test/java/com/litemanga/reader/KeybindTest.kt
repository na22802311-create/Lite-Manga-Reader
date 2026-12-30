package com.litemanga.reader

import com.litemanga.reader.models.KeyAction
import com.litemanga.reader.settings.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class KeybindTest {
    @Test fun offByDefaultWithVolumeDefaults() {
        val p = Prefs()
        assertFalse(p.keybind)
        assertEquals(KeyAction.NEXT_PAGE, p.volUp)
        assertEquals(KeyAction.PREV_PAGE, p.volDown)
    }

    @Test fun everyActionSurvivesNameRoundTrip() {
        KeyAction.entries.forEach { assertEquals(it, KeyAction.valueOf(it.name)) }
        assertEquals(7, KeyAction.entries.size)
    }
}
