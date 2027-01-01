package com.olerast.suflyor

import com.olerast.suflyor.doc.MarkdownImporter
import com.olerast.suflyor.doc.Paragraph
import com.olerast.suflyor.doc.ScriptDocument
import com.olerast.suflyor.overlay.KeyAction
import com.olerast.suflyor.script.ScriptLayout
import com.olerast.suflyor.script.SpeechLang
import com.olerast.suflyor.session.RecordingMonitor
import com.olerast.suflyor.session.SessionEngine
import com.olerast.suflyor.session.SessionPlatform
import com.olerast.suflyor.speech.AsrEngine
import com.olerast.suflyor.speech.AsrUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionEngineTest {
    @Test
    fun followsPartialAndFinalResults() {
        val session = Session()

        session.hear("BRIGHT LANTERNS GUIDE")
        session.assertPosition(3, "sailors")
        assertEquals("BRIGHT LANTERNS GUIDE", session.engine.state.partial)
        assertEquals("", session.engine.state.lastFinal)

        session.hear(FIRST_LINE, isFinal = true)
        session.assertPosition(6, "quiet")
        assertEquals("", session.engine.state.partial)
        assertEquals(FIRST_LINE, session.engine.state.lastFinal)
    }

    @Test
    fun rereadingASentenceMovesTheHighlightBack() {
        val session = Session()
        session.hear(FIRST_LINE, isFinal = true)
        session.hear("QUIET RIVERS CARRY PAINTED")
        session.assertPosition(10, "boats")

        session.hear("BRIGHT LANTERNS GUIDE SAILORS")

        session.assertPosition(4, "past")
    }

    @Test
    fun pausesRecognitionAndResetsItWhenResuming() {
        val session = Session()
        session.hear("BRIGHT LANTERNS GUIDE")
        val accepted = session.recognizer.acceptCount
        val resets = session.recognizer.resetCount

        KeyAction.PAUSE.perform(session.engine)
        assertTrue(session.engine.state.paused)
        session.feed()
        assertEquals(accepted, session.recognizer.acceptCount)
        session.assertPosition(3, "sailors")

        KeyAction.PAUSE.perform(session.engine)
        assertFalse(session.engine.state.paused)
        session.hear(FIRST_LINE, isFinal = true)
        assertEquals(accepted + 1, session.recognizer.acceptCount)
        assertEquals(resets + 1, session.recognizer.resetCount)
        session.assertPosition(6, "quiet")
    }

    @Test
    fun keyPressDiscardsAnInFlightResult() {
        val session = Session(leadWords = 1)
        session.hear(FIRST_LINE, isFinal = true)
        session.hear(SECOND_LINE_START, isFinal = true)
        session.assertPosition(9, "painted")

        // The result began decoding before the key press and is returned after it.
        session.recognizer.beforeReturning = { KeyAction.BACK.perform(session.engine) }
        session.hear("QUIET RIVERS CARRY PAINTED BOATS")

        session.assertPosition(6, "quiet")
        assertEquals("", session.engine.state.partial)
        assertEquals(SECOND_LINE_START, session.engine.state.lastFinal)

        // A stale partial must not activate the display lead for the next valid final result.
        session.hear(SECOND_LINE_START, isFinal = true)
        session.assertPosition(9, "painted")
    }

    @Test
    fun keyPressDiscardsAResultAlreadyQueuedForDisplay() {
        val session = Session()
        session.hear(FIRST_LINE, isFinal = true)
        session.platform.queueUpdates = true
        session.hear(SECOND_LINE_START, isFinal = true)
        session.platform.queueUpdates = false

        KeyAction.BACK.perform(session.engine)
        session.assertPosition(6, "quiet")
        session.platform.publishQueuedUpdates()

        session.assertPosition(6, "quiet")
        assertEquals(FIRST_LINE, session.engine.state.lastFinal)
    }

    @Test
    fun voiceTakesOverWhereTimedScrollingGotTo() {
        val session = Session()
        session.hear(FIRST_LINE, isFinal = true)
        session.hear("QUIET RIVERS CARRY PAINTED BOATS DOWNSTREAM", isFinal = true)

        session.engine.setScroll(SessionEngine.Scroll.AUTO)
        session.engine.advance(3)
        session.assertPosition(15, "nesting")
        session.engine.setScroll(SessionEngine.Scroll.VOICE)
        // Talk that is not in the script, then the next word of it.
        session.hear("OKAY")
        session.assertPosition(15, "nesting")
        session.hear("NESTING")

        assertEquals(16, session.engine.state.position)
    }

    @Test
    fun sectionKeysGoToTheNextSectionThenToThisOnesStartThenToTheOneBefore() {
        val session = Session()
        val model = ScriptLayout.build(
            MarkdownImporter.parse("# A\n\nOne two three.\n\n# B\n\nFour five six.", "t"),
            phraseMode = false,
            lang = SpeechLang.EN,
        )
        session.engine.setScript(model)
        fun next() = model.tokens[session.engine.state.nextToken].norm

        KeyAction.NEXT_SECTION.perform(session.engine)
        assertEquals("four", next())
        KeyAction.NEXT_SECTION.perform(session.engine)
        assertEquals("four", next())
        session.engine.jumpToToken(session.engine.state.nextToken + 1)
        KeyAction.PREVIOUS_SECTION.perform(session.engine)
        assertEquals("four", next())
        KeyAction.PREVIOUS_SECTION.perform(session.engine)
        assertEquals("one", next())
    }

    private class Session(leadWords: Int = 0) {
        val platform = TestPlatform(leadWords)
        val recognizer = ScriptedRecognizer()
        private val model = ScriptLayout.build(
            ScriptDocument(
                "session-test",
                "Session test",
                listOf(
                    Paragraph("Bright lanterns guide sailors past reefs."),
                    Paragraph("[Pause briefly]"),
                    Paragraph("Quiet rivers carry painted boats downstream."),
                    Paragraph("Golden orchards shelter nesting swallows."),
                ),
            ),
            phraseMode = false,
            lang = recognizer.lang,
        )
        val engine = SessionEngine(platform, recognizer).also { it.setScript(model) }

        fun hear(text: String, isFinal: Boolean = false) {
            recognizer.updates.addLast(AsrUpdate(text, isFinal))
            feed()
        }

        fun feed() = engine.feedRecognizer(floatArrayOf(0.1f), platform.sampleRate, longSilence = false)

        fun assertPosition(position: Int, nextWord: String) {
            assertEquals(position, engine.state.position)
            assertEquals(nextWord, model.tokens[engine.state.nextToken].norm)
        }
    }

    private class ScriptedRecognizer : AsrEngine {
        override val description = "scripted recognizer"
        override val lang = SpeechLang.EN
        override val hotwordsSetting = true
        val updates = ArrayDeque<AsrUpdate>()
        var beforeReturning: (() -> Unit)? = null
        var acceptCount = 0
            private set
        var resetCount = 0
            private set

        override fun accept(samples: FloatArray, sampleRate: Int): AsrUpdate? {
            acceptCount++
            val result = updates.removeFirstOrNull()
            val callback = beforeReturning
            beforeReturning = null
            callback?.invoke()
            return result
        }

        override fun setBiasWords(words: List<String>) = Unit
        override fun reset() { resetCount++ }
        override fun release() = Unit
    }

    private class TestPlatform(override val leadWords: Int) : SessionPlatform {
        override val audioSource = 0
        override val sampleRate = 16_000
        override val useHotwords = true
        override val countdownSec = 0
        override val autoScrollWpm = 130
        var queueUpdates = false
        private val queuedUpdates = ArrayDeque<() -> Unit>()

        override fun elapsedRealtime() = 10_000L

        override fun dispatch(action: () -> Unit) {
            if (queueUpdates) queuedUpdates.addLast(action) else action()
        }

        fun publishQueuedUpdates() {
            while (queuedUpdates.isNotEmpty()) queuedUpdates.removeFirst().invoke()
        }

        override fun post(task: Runnable, delayMs: Long) = error("Unexpected session timer")
        override fun remove(task: Runnable) = Unit
        override fun createRecognizer(lang: SpeechLang) = error("Unexpected recognizer creation")
        override fun createMonitor(sessionId: () -> Int, onUpdate: (List<RecordingMonitor.Rec>) -> Unit) =
            error("Unexpected recording monitor creation")
        override fun createMicRouter(onChange: () -> Unit) = error("Unexpected microphone routing")
        override fun logInfo(message: String) = Unit
        override fun logError(message: String, error: Throwable?) { throw AssertionError(message, error) }
    }

    private companion object {
        const val FIRST_LINE = "BRIGHT LANTERNS GUIDE SAILORS PAST REEFS"
        const val SECOND_LINE_START = "QUIET RIVERS CARRY"
    }
}
