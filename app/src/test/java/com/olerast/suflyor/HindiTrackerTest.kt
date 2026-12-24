package com.olerast.suflyor

import com.olerast.suflyor.doc.Paragraph
import com.olerast.suflyor.doc.ScriptDocument
import com.olerast.suflyor.script.HindiNorm
import com.olerast.suflyor.script.ScriptLayout
import com.olerast.suflyor.script.SpeechLang
import com.olerast.suflyor.track.ScriptTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hindi: vowel signs, spellings, English words in either alphabet, and following real recognizer output. */
class HindiTrackerTest {
    private fun doc(text: String) = ScriptDocument("t", "test", text.split("\n").map { Paragraph(it) })

    private fun track(script: String, heard: String): Pair<Int, Int> {
        val model = ScriptLayout.build(doc(script), phraseMode = true, lang = SpeechLang.HI)
        val tracker = ScriptTracker(model.tokens, model.lang)
        val history = mutableListOf<String>()
        for (w in SpeechLang.HI.words(heard)) {
            history += w
            tracker.onHypothesis(history.takeLast(SpeechLang.HI.history))
        }
        return tracker.position to model.spokenTokens
    }

    @Test
    fun detectsHindi() {
        assertEquals(SpeechLang.HI, SpeechLang.detect(doc("नमस्ते दोस्तों! आज हम नए कैमरे की बात करेंगे।")))
        assertEquals(SpeechLang.HI, SpeechLang.detect(doc("मैंने iPhone 16 Pro के साथ Instagram पर वीडियो बनाया और नतीजा शानदार रहा।")))
        assertEquals(SpeechLang.EN, SpeechLang.detect(doc("Hi! Say नमस्ते to your guests and show them the room.")))
    }

    @Test
    fun keepsVowelSignsAndEvensOutSpellings() {
        assertEquals(listOf("की", "के", "को"), HindiNorm.words("की, के को।"))
        assertTrue(HindiNorm.similarity("की", "को") < 0.6f)
        for ((a, b) in listOf("हिन्दी" to "हिंदी", "गये" to "गए", "गयी" to "गई", "ज़्यादा" to "ज्यादा", "हाँ" to "हां", "क्\u200Dया" to "क्या")) {
            assertTrue("$a / $b", HindiNorm.similarity(HindiNorm.normalizeWord(a), HindiNorm.normalizeWord(b)) >= 0.95f)
        }
        assertTrue(HindiNorm.similarity("लड़का", "लड़के") >= 0.8f)
        assertTrue(HindiNorm.similarity("कैमरा", "मौसम") < 0.6f)
        assertEquals("2026", HindiNorm.normalizeWord("२०२६"))
        assertEquals(0f, HindiNorm.weight("2026", false))
        assertFalse(HindiNorm.isForeign("camera"))
        assertTrue(HindiNorm.isForeign("камера"))
    }

    @Test
    fun dandaEndsASentence() {
        val model = ScriptLayout.build(doc("आज मौसम अच्छा है। हम बाहर जाएंगे। कैमरा साथ लेंगे।"), phraseMode = true, lang = SpeechLang.HI)
        assertEquals(3, model.displayText.lines().filter { it.isNotBlank() }.size)
    }

    /** Scripts are FLEURS sentences; "heard" is what tinyasr printed for their recordings. */
    @Test
    fun followsRealRecognizerOutput() {
        val cases = listOf(
            "मेजरकेन खाना, भूमध्य सागर में समान क्षेत्रों की तरह, रोटी, सब्जियों और मांस (विशेष रूप से सूअर का मांस) पर आधारित है और जैतून के तेल का उपयोग करता है।" to
                "मेजर किनखाना भूमध्य सागर में सामान्य क्षेत्रों की तरह रोटी सब्जियों और मांस विशेष रूप से सूअर का मांस पर आधारित है और जैतून के तेल का उपयोग करता है",
            "आर्मंड वर्सास ने कहा, मैंने अपनी बहन और उसकी दोस्त को खो दिया, और रास्ते में व्हीलचेयर में दो दिव्यांग लोग थे और लोग उनपर उछल रहे थे और उन्हें धक्का दे रहे थे।" to
                "armed versus ने कहा मैंने अपनी बहन और उनके दोस्त को खो दिया और रास्ते में whole chair में दो दिव्यांग लोग थे और लोग उन पर उछल रहे थे और उन्हें धक्का दे रहे थे",
        )
        for ((script, heard) in cases) {
            val (pos, total) = track(script, heard)
            assertEquals(script, total, pos)
        }
    }
}
