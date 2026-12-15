package com.olerast.suflyor

import com.olerast.suflyor.session.*
import org.junit.Assert.*
import org.junit.Test

class TakeStatsTest {
    @Test fun skipAndRepeat() {
        val log = listOf(Reading(0, 0), Reading(1000, 3), Reading(2000, 9, matchStart = 6),
            Reading(3000, 7), Reading(4000, 9), Reading(5000, 0, true))
        val result = analyzeTake(log, listOf(0, 3, 6), listOf(0, 6), 1f)
        assertEquals(setOf(1), result.skipped)
        assertEquals(setOf(2), result.repeated)
        assertEquals(160, result.wpm)
        // The second recognition starts in part two. The skipped line took no reading time.
        assertEquals(listOf(1000L, 4000L), result.sections)
    }
}
