package com.olerast.suflyor

import com.olerast.suflyor.data.RecentScripts
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentScriptsTest {
    @Test
    fun openedScriptComesFirst() {
        assertEquals(listOf("c", "a", "b"), RecentScripts.opened(listOf("a", "b"), "c"))
        assertEquals(listOf("a"), RecentScripts.opened(emptyList(), "a"))
    }

    @Test
    fun fourthScriptPushesOutTheOldest() {
        assertEquals(listOf("d", "a", "b"), RecentScripts.opened(listOf("a", "b", "c"), "d"))
    }

    @Test
    fun reopenedScriptMovesUpWithoutADuplicate() {
        assertEquals(listOf("c", "a", "b"), RecentScripts.opened(listOf("a", "b", "c"), "c"))
        assertEquals(listOf("a", "b", "c"), RecentScripts.opened(listOf("a", "b", "c"), "a"))
    }

    @Test
    fun extraShortcutsAreTrimmed() {
        // More dynamic shortcuts than the limit (left by a failed removal): only the newest stay.
        assertEquals(listOf("e", "a", "b"), RecentScripts.opened(listOf("a", "b", "c", "d"), "e"))
    }
}
