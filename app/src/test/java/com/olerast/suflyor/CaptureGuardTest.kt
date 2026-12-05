package com.olerast.suflyor

import com.olerast.suflyor.speech.CaptureError
import com.olerast.suflyor.speech.CaptureGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureGuardTest {
    /** Stands in for SessionEngine.onAudio failing deep in the recognizer. */
    private fun throwingListener(): Unit = throw IllegalStateException("recognizer died")

    @Test
    fun anExceptionInTheLoopIsReportedOnceInsteadOfEscaping() {
        val reports = mutableListOf<CaptureError>()
        CaptureGuard.run({ true }, { error, _ -> reports += error }) { throwingListener() }
        assertEquals(listOf<CaptureError>(CaptureError.Failed("IllegalStateException: recognizer died")), reports)
    }

    @Test
    fun aLoopThatEndsNormallyReportsNothing() {
        val reports = mutableListOf<CaptureError>()
        CaptureGuard.run({ true }, { error, _ -> reports += error }) {}
        assertTrue(reports.isEmpty())
    }

    @Test
    fun anExceptionWhileStoppingIsNotAFailure() {
        val reports = mutableListOf<CaptureError>()
        CaptureGuard.run({ false }, { error, _ -> reports += error }) { throwingListener() }
        assertTrue(reports.isEmpty())
    }

    @Test
    fun anExceptionWithoutAMessageIsNamedByItsClass() {
        assertEquals("NullPointerException", CaptureGuard.describe(NullPointerException()))
    }
}
