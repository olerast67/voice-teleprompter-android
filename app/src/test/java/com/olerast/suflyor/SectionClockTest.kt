package com.olerast.suflyor

import com.olerast.suflyor.session.SectionClock
import org.junit.Assert.*
import org.junit.Test

class SectionClockTest {
    @Test fun paceAndPause() {
        val clock = SectionClock()
        assertNull(clock.estimate(0, 0, 30, true))
        assertEquals(12, clock.estimate(3000, 6, 30, true))
        assertNull(clock.estimate(3100, 6, 30, false))
        assertNull(clock.estimate(4000, 7, 30, true))
        assertNull(clock.estimate(9000, 7, 30, true))
    }
}
