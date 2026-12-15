package com.olerast.suflyor

import com.olerast.suflyor.session.*
import org.junit.Assert.*
import org.junit.Test

class TakeStatsTest {
    @Test fun skipAndRepeat() {
        val log = listOf(Reading(0, 0), Reading(1000, 3), Reading(2000, 9),
            Reading(3000, 7), Reading(4000, 9), Reading(5000, 0, true))
        val result = analyzeTake(log, listOf(0, 3, 6), listOf(0, 6), 1f)
        assertEquals(setOf(1), result.skipped)
        assertEquals(setOf(2), result.repeated)
        assertEquals(96, result.wpm)
        assertEquals(listOf(2000L, 3000L), result.sections)
    }
}
