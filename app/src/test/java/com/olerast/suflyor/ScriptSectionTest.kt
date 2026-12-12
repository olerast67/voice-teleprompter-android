package com.olerast.suflyor

import com.olerast.suflyor.doc.MarkdownImporter
import com.olerast.suflyor.script.ScriptLayout
import com.olerast.suflyor.script.ScriptModel
import com.olerast.suflyor.script.ScriptSection
import com.olerast.suflyor.script.SectionTakes
import com.olerast.suflyor.script.SpeechLang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptSectionTest {
    private fun model(md: String): ScriptModel =
        ScriptLayout.build(MarkdownImporter.parse(md, "t"), phraseMode = true, lang = SpeechLang.EN)

    private val three = model(
        "Hello and welcome back everyone.\n\n# Parts\n\nFirst we need a small board and wires.\n\n[show it]\n\n" +
            "# Result\n\nNow it works and shines brightly today.",
    )

    @Test
    fun splitsByHeadingsAndKeepsTheTextBeforeTheFirstOne() {
        assertEquals(listOf("", "Parts", "Result"), three.sections.map { it.title })
        assertEquals("Hello and welcome back", three.sections[0].opening)
        assertEquals(listOf("hello", "first", "now"), three.sections.map { three.tokens[it.first].norm })
        assertEquals(three.spokenTokens, three.sections.sumOf { it.spokenTokens })
        assertEquals(three.tokens.size, three.sections.last().end)
    }

    @Test
    fun aTitleAboveAHeadingMakesNoSection() {
        val m = model("# My video\n\n## Intro\n\nOne two three.\n\n## End\n\nFour five six.")
        assertEquals(listOf("Intro", "End"), m.sections.map { it.title })
    }

    @Test
    fun oneHeadingOrNoneMeansNoSections() {
        assertTrue(model("# Only\n\nOne two three.").sections.isEmpty())
        assertTrue(model("One two three.").sections.isEmpty())
        assertEquals(-1, model("One two three.").sectionAt(1))
    }

    @Test
    fun equalHeadingsHaveDifferentKeysThatSurviveEdits() {
        val before = model("# Take\n\nOne two.\n\n# Take\n\nThree four.").sections.map { it.key }
        val after = model("# Take\n\nOne two and more words.\n\n# Take\n\nThree four.").sections.map { it.key }
        assertEquals(2, before.toSet().size)
        assertEquals(before, after)
    }

    @Test
    fun findsTheSectionOfAWord() {
        assertEquals(0, three.sectionAt(0))
        assertEquals(1, three.sectionAt(three.sections[1].first))
        assertEquals(2, three.sectionAt(three.tokens.size))
    }

    private fun SectionTakes.read(tokens: IntRange, recording: Boolean = true): List<ScriptSection> =
        tokens.mapNotNull { onProgress(it, recording) }

    @Test
    fun aSectionReadToTheEndWhileRecordingIsFilmedOnce() {
        val s = three.sections
        assertEquals(s, SectionTakes(s).read(0..three.tokens.size))
        assertEquals(listOf(s[1]), SectionTakes(s).read(s[1].first until s[1].end))
    }

    @Test
    fun rehearsingOrStartingInTheMiddleDoesNotCount() {
        val long = model("# A\n\n" + "word ".repeat(40) + "\n\n# B\n\nOne two three.")
        assertTrue(SectionTakes(long.sections).read(0..long.tokens.size, recording = false).isEmpty())
        assertTrue(SectionTakes(long.sections).read(20 until long.sections[0].end).isEmpty())
    }

    @Test
    fun aRecordingStartedBeforeTheFirstWordCounts() {
        val takes = SectionTakes(three.sections)
        takes.onProgress(0, recording = false)
        takes.onProgress(0, recording = false)
        assertEquals(three.sections, takes.read(0..three.tokens.size))
    }

    @Test
    fun aScriptWithoutHeadingsIsOneTake() {
        val m = model("[smile] One two three four five six seven eight.")
        val takes = SectionTakes(ScriptSection.whole(m.tokens))
        assertEquals(1, takes.read(m.tokens.indexOfFirst { it.spoken }..m.tokens.size).size)
        assertTrue(ScriptSection.whole(model("[only a note]").tokens).isEmpty())
    }

    @Test
    fun aJumpToTheNextSectionDoesNotFilmThisOne() {
        val long = model("# A\n\n" + "word ".repeat(40) + "\n\n# B\n\nOne two three four.")
        val takes = SectionTakes(long.sections)
        takes.read(long.sections[0].first..10)
        assertNull(takes.onProgress(long.sections[1].first, recording = true))
        assertEquals(listOf(long.sections[1]), takes.read(long.sections[1].first + 1..long.tokens.size))
    }
}
