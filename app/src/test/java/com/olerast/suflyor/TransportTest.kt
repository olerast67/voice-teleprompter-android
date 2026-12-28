package com.olerast.suflyor

import androidx.compose.ui.unit.dp
import com.olerast.suflyor.ui.transportInset
import org.junit.Assert.assertEquals
import org.junit.Test

class TransportTest {
    @Test fun portraitInsetLeavesRoomForAllFiveTargetsAndGaps() {
        assertEquals(24.dp, transportInset(360.dp))
        assertEquals(14.dp, transportInset(320.dp))
        assertEquals(0.dp, transportInset(292.dp))
        assertEquals(0.dp, transportInset(260.dp))
    }
}
