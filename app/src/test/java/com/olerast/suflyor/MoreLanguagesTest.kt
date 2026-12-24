package com.olerast.suflyor

import com.olerast.suflyor.doc.Paragraph
import com.olerast.suflyor.doc.ScriptDocument
import com.olerast.suflyor.script.MoreLanguages
import com.olerast.suflyor.script.ScriptLayout
import com.olerast.suflyor.script.SpeechLang
import com.olerast.suflyor.track.ScriptTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The languages of [MoreLanguages]: following real recognizer output, detection, and the rules only some of them need. */
class MoreLanguagesTest {
    private class Case(val lang: SpeechLang, val lines: List<String>, val heard: String)

    private val cases = javaClass.getResourceAsStream("/more_languages.tsv")!!.bufferedReader().readLines()
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .map { row -> row.split("\t").let { Case(SpeechLang.fromCode(it[0])!!, it[1].split("|"), it[2]) } }

    private fun doc(lines: List<String>) = ScriptDocument("t", "test", lines.map { Paragraph(it) })

    private fun detect(text: String) = SpeechLang.detect(doc(listOf(text)))

    @Test
    fun followsRealRecognizerOutputInEveryLanguage() {
        assertEquals(27, cases.size)
        val lost = mutableListOf<String>()
        for (c in cases) {
            val model = ScriptLayout.build(doc(c.lines), phraseMode = true, lang = c.lang)
            val tracker = ScriptTracker(model.tokens, c.lang)
            val history = mutableListOf<String>()
            for (w in c.lang.words(c.heard)) {
                history += w
                tracker.onHypothesis(history.takeLast(c.lang.history))
            }
            // The last words of a piece may be misheard, with nothing after them to catch up on.
            if (tracker.position < tracker.size * 0.9) lost += "${c.lang} ${tracker.position} of ${tracker.size}"
        }
        assertEquals(emptyList<String>(), lost)
    }

    @Test
    fun detectsTheLanguageOfAScript() {
        for (c in cases) {
            // Bosnian differs from Croatian, and Malay from Indonesian, in too few words: they are chosen by hand.
            if (c.lang == SpeechLang.BS || c.lang == SpeechLang.MS) continue
            assertEquals(c.lang, SpeechLang.detect(doc(c.lines)))
        }
        assertEquals(SpeechLang.SR, detect("Данас ћу вам показати како да изаберете први дрон."))
        assertEquals(SpeechLang.RU, detect("Сегодня я покажу, как выбрать дрон, и расскажу про Київ."))
        assertEquals(SpeechLang.RU, detect("Он сам не знал, что им нужно."))
    }

    @Test
    fun ignoresSignsInsideWords() {
        for (word in listOf("п'ять", "п’ять", "пʼять")) assertEquals(listOf("пять"), SpeechLang.UK.words(word))
        assertEquals(listOf("ինչպես", "ես"), SpeechLang.HY.words("Ինչպե՞ս ես։"))
        val model = ScriptLayout.build(doc(listOf("Բարև ձեզ։ Այսօր լավ օր է։")), phraseMode = true, lang = SpeechLang.HY)
        assertEquals(2, model.displayText.lines().filter { it.isNotBlank() }.size)
    }

    @Test
    fun comparesSerbianInOneAlphabet() {
        assertEquals(SpeechLang.SR.words("Ljubav, njegov džep, đak i ćup"), SpeechLang.SR.words("Љубав, његов џеп, ђак и ћуп"))
        assertFalse(SpeechLang.SR.isForeign("љубав"))
        assertFalse(SpeechLang.SR.isForeign("ljubav"))
    }

    @Test
    fun comparesLettersTypedInAnotherWay() {
        assertEquals(SpeechLang.RO.normalize("şi"), SpeechLang.RO.normalize("și"))
        assertTrue(SpeechLang.PL.similarity("światło", "swiatlo") >= 0.95f)
        assertTrue(SpeechLang.EL.similarity("καιρός", "καιρος") >= 0.95f)
        assertTrue(SpeechLang.AZ.similarity("gəlir", "gelir") >= 0.95f)
        // An initial is not the end of a sentence in Cyrillic either.
        assertTrue(MoreLanguages.UK.isAbbreviation("М."))
    }
}
