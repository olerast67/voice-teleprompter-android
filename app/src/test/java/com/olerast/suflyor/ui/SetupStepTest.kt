package com.olerast.suflyor.ui

import org.junit.Assert.*
import org.junit.Test

class SetupStepTest {
    @Test fun sequence() {
        assertEquals(SetupStep.MIC, setupStep(false, false, false))
        assertEquals(SetupStep.SERVICE, setupStep(true, false, false))
        assertEquals(SetupStep.PACK, setupStep(true, true, false))
        assertEquals(SetupStep.DONE, setupStep(true, true, true))
        assertEquals(SetupStep.SERVICE, setupStep(true, false, true))
    }

    @Test fun restrictedSettings() {
        assertFalse(offerDetails(32, true, false))
        assertFalse(offerDetails(33, false, false))
        assertFalse(offerDetails(33, true, true))
        assertTrue(offerDetails(33, true, false))
    }
}
