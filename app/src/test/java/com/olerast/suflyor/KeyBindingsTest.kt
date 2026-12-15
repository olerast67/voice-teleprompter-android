package com.olerast.suflyor

import com.olerast.suflyor.overlay.KeyAction
import com.olerast.suflyor.overlay.KeyBindings
import org.junit.Assert.assertEquals
import org.junit.Test

class KeyBindingsTest {
    @Test
    fun customBindingsRoundTrip() {
        val keys = mapOf(24 to KeyAction.PAUSE, 25 to KeyAction.PAUSE, 66 to KeyAction.NEXT_SECTION)
        assertEquals(keys, KeyBindings.parse(KeyBindings.format(keys)))
    }

    @Test
    fun skipsMalformedEntriesAndUnknownActions() {
        val saved = "broken,no:BACK,24:PAUSE,25:UNKNOWN,66:FORWARD:extra,92:BACK"
        assertEquals(mapOf(24 to KeyAction.PAUSE, 92 to KeyAction.BACK), KeyBindings.parse(saved))
        assertEquals(emptyMap<Int, KeyAction>(), KeyBindings.parse("garbage"))
    }

    @Test
    fun onlyMissingPreferencesLoadDefaults() {
        assertEquals(KeyBindings.DEFAULT, KeyBindings.parse(null))
        assertEquals(emptyMap<Int, KeyAction>(), KeyBindings.parse(""))
        assertEquals(emptyMap<Int, KeyAction>(), KeyBindings.parse(KeyBindings.format(emptyMap())))
    }
}
