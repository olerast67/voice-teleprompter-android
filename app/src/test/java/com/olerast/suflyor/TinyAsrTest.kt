package com.olerast.suflyor

import com.olerast.suflyor.speech.AsrUpdate
import com.olerast.suflyor.speech.Resampler
import com.olerast.suflyor.speech.TinyAsrEvents
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/** tinyasr's events as recognizer updates, and the sample rate conversion in front of it. */
class TinyAsrTest {
    private fun words(vararg w: String) = w.joinToString(",", "[", "]") { """{"text":"$it","start":0,"end":1}""" }

    @Test
    fun turnsEventsIntoUpdates() {
        val e = TinyAsrEvents()
        assertNull(e.apply("[]"))
        assertEquals(AsrUpdate("Hello wor", false), e.apply("""[{"type":"partial","open":${words("Hello")},"tail":${words("wor")}}]"""))
        assertNull(e.apply("""[{"type":"eou","at":3.1,"p":0.93}]"""))
        // A commit with more words still open goes on as one utterance...
        assertEquals(
            AsrUpdate("Hello, world. How are", false),
            e.apply("""[{"type":"commit","words":${words("Hello,", "world.")}},{"type":"partial","open":${words("How")},"tail":${words("are")}}]"""),
        )
        // ...and one that leaves nothing open ends it.
        assertEquals(AsrUpdate("Hello, world. How are you?", true), e.apply("""[{"type":"commit","words":${words("How", "are", "you?")}}]"""))
        assertEquals(AsrUpdate("Fine", false), e.apply("""[{"type":"partial","open":[],"tail":${words("Fine")}}]"""))
        e.clear()
        assertEquals(AsrUpdate("again", false), e.apply("""[{"type":"partial","open":${words("again")},"tail":[]}]"""))
    }

    @Test
    fun speechWithoutPausesDoesNotGrowForever() {
        val e = TinyAsrEvents()
        var last: AsrUpdate? = null
        repeat(50) { last = e.apply("""[{"type":"commit","words":${words("a$it", "b$it", "c$it")}},{"type":"partial","open":${words("x")},"tail":[]}]""") }
        val text = last!!.text.split(" ")
        assertEquals(61, text.size)
        assertEquals(listOf("c49", "x"), text.takeLast(2))
    }

    @Test
    fun resamplesTonesTheSameInAnyChunks() {
        for (rate in listOf(48000, 44100, 32000, 8000)) {
            fun tone(hz: Double) = FloatArray(rate) { (0.5 * sin(2 * PI * hz * it / rate)).toFloat() }
            val whole = Resampler(rate, 16000).process(tone(1000.0))
            assertTrue("$rate: ${whole.size}", abs(whole.size - 16000) < 40)
            // The tone keeps its level and pitch: compare with the ideal one away from the edges.
            val middle = 2000 until 14000
            val error = middle.maxOf { abs(whole[it] - 0.5 * sin(2 * PI * 1000 * it / 16000)) }
            assertTrue("$rate: error $error", error < 0.01)
            val chunked = Resampler(rate, 16000).let { r -> tone(1000.0).toList().chunked(rate / 10 + 7).flatMap { r.process(it.toFloatArray()).toList() } }
            assertArrayEquals(whole, chunked.toFloatArray(), 1e-6f)
        }
        // Above the new half rate: removed, or it would fold into speech.
        val high = Resampler(48000, 16000).process(FloatArray(48000) { sin(2 * PI * 11000 * it / 48000).toFloat() })
        val rms = sqrt((2000 until 14000).sumOf { (high[it] * high[it]).toDouble() } / 12000)
        assertTrue("rms $rms", rms < 0.01)
    }
}
