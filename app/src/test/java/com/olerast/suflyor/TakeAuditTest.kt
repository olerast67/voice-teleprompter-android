package com.olerast.suflyor

import com.olerast.suflyor.script.ScriptSection
import com.olerast.suflyor.script.SectionTakes
import com.olerast.suflyor.session.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.zip.GZIPInputStream

class TakeAuditTest {
    @get:Rule val temp = TemporaryFolder()

    private fun stats(vararg log: Reading) =
        analyzeTake(log.toList(), listOf(0, 3, 6), listOf(0, 6), 1f)

    @Test fun rewindToBoundary() {
        val result = stats(Reading(0, 0), Reading(4500, 9), Reading(5000, 6), Reading(6500, 9))
        assertEquals(setOf(2), result.repeated)
        assertTrue(result.skipped.isEmpty())
    }

    @Test fun lateBatchIsNotASkip() {
        for (start in listOf(-1, 0)) {
            val result = stats(Reading(0, 0), Reading(4500, 9, matchStart = start))
            assertEquals(120, result.wpm)
            assertTrue(result.skipped.isEmpty())
            assertEquals(listOf(3000L, 1500L), result.sections)
        }
    }

    @Test fun longSilence() {
        val result = stats(Reading(0, 0), Reading(1500, 3), Reading(33000, 6), Reading(34500, 9))
        assertEquals(120, result.wpm)
        assertEquals(34500L, result.duration)
    }

    @Test fun explicitPauseAndSeek() {
        val result = stats(Reading(0, 0), Reading(1500, 3), Reading(1600, 3, paused = true),
            Reading(31600, 3), Reading(32000, 6, manual = true), Reading(33500, 9))
        assertEquals(120, result.wpm)
        assertEquals(33500L, result.duration)
        assertTrue(result.skipped.isEmpty())
        assertTrue(result.repeated.isEmpty())
    }

    @Test fun anotherAppRecordingCounts() {
        fun filmed(ours: Boolean, source: Int, muted: Boolean): Boolean {
            val rec = RecordingMonitor.Rec(ours, source, muted, 44100, 1, null)
            val takes = SectionTakes(listOf(ScriptSection("part", "begin", 0, 10, 10, "s")))
            return (0..9).any { takes.onProgress(it, rec.isTake) != null }
        }
        assertFalse(filmed(true, 5, false)) // our own microphone
        assertFalse(filmed(false, 5, true)) // a camera Android silenced
        assertFalse(filmed(false, 6, false)) // the assistant listening for its wake word
        assertFalse(filmed(false, 1998, false)) // a system source
        assertTrue(filmed(false, 5, false)) // CAMCORDER
        // MIC from any app: Instagram, TikTok, YouTube or a camera opened from the tile or by hand
        assertTrue(filmed(false, 1, false))
    }

    @Test fun largeScriptStoredOnceAndReopened() {
        val dir = temp.newFolder()
        val store = TakeStore(dir)
        val text = "абв".repeat(100000)
        val records = JSONArray()
        repeat(7) { records.put(JSONObject().put("text", if (it == 2) "older" else text).put("n", it)) }
        store.write("abc", records)
        val packed = GZIPInputStream(dir.listFiles()!!.single().inputStream()).bufferedReader().use { it.readText() }
        assertEquals(2, JSONObject(packed).getJSONArray("texts").length())
        val restored = TakeStore(dir).read("abc")
        val take = restored.getJSONObject(0).put("skip", JSONArray().put(0)).put("repeat", JSONArray())
        val lines = takeLines(take)
        assertTrue(lines.all { it.skipped && !it.repeated && it.text.length <= 2048 })
        assertEquals(text, lines.joinToString("") { it.text })
        assertEquals(5, restored.length())
        assertEquals("older", restored.getJSONObject(2).getString("text"))
        assertEquals(text, restored.getJSONObject(4).getString("text"))
        store.write("abc", restored)
        store.delete("abc")
        assertFalse(store.exists("abc"))
        assertEquals(0, store.read("abc").length())
    }
}
