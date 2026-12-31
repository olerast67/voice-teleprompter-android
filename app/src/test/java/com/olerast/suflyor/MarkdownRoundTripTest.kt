package com.olerast.suflyor

import com.olerast.suflyor.doc.MarkdownImporter
import com.olerast.suflyor.doc.Paragraph
import com.olerast.suflyor.doc.ScriptDocument
import org.junit.Assert.assertEquals
import org.junit.Test

/** The editor and backups store a script as [MarkdownImporter.toMarkdown] text and read it back with parse. */
class MarkdownRoundTripTest {
    private fun roundTrip(vararg paragraphs: Paragraph) {
        val doc = ScriptDocument("t", "Markdown", paragraphs.toList())
        val text = MarkdownImporter.toMarkdown(doc)
        assertEquals(text, doc.paragraphs, MarkdownImporter.parse(text, "t").paragraphs)
    }

    private fun body(text: String) = Paragraph(text)

    @Test
    fun literalFormattingMarkersSurviveEditing() = roundTrip(
        body("Keep \uE0000\uE001 and \uE000123456789012345\uE001 with * and &amp;"),
        body("Keep \uFDD0 and \uFDD1 as written"),
    )

    @Test
    fun namedCharactersInsideBoldItalicAndCode() {
        val p = MarkdownImporter.parse("***caf&eacute;*** and `&amp; **raw**`", "t").paragraphs.single()
        assertEquals("café and &amp; **raw**", p.text)
        assertEquals(listOf(0..3), p.emphasis)
    }

    @Test
    fun lineStartMarkersStayText() = roundTrip(
        body("1. Intro"),
        body("12) Second point"),
        body("- a dash line"),
        body("+ plus"),
        body("* star"),
        body("# not a heading"),
        body("> not a quote"),
        body("| a | table |"),
        body("---"),
        body("~~~ fence"),
        body("```"),
    )

    @Test
    fun inlineMarkupStaysText() = roundTrip(
        body("See [the site](https://example.com) and ![photo](a.png)"),
        body("Links [[like this]] and <b>tags</b> and <!-- not a comment --> and <https://x.y>"),
        body("~~kept~~ and %%kept%% and ==kept== and `code`"),
        body("2*3*4 = 24, snake_case, _under_ and *stars*"),
        body("Path C:\\Users\\me and a backslash at the end \\"),
        body("[note] stays a stage direction"),
        body("&amp; and &#8212; in a lesson about HTML, R&D; and \\&amp;"),
    )

    @Test
    fun headingsAndEmphasisSurvive() = roundTrip(
        Paragraph("Part #", Paragraph.Kind.HEADING),
        Paragraph("C# and **not bold**", Paragraph.Kind.HEADING),
        Paragraph("Say this loudly, then *this* softly", emphasis = listOf(4..9)),
        Paragraph("1. Bold start", emphasis = listOf(0..1)),
        Paragraph("ends with a star*", emphasis = listOf(15..16)),
    )

    @Test
    fun ordinaryTextIsNotEscaped() {
        val doc = ScriptDocument("t", "Markdown", listOf(body("Hello, world! It costs 1.5 dollars (about 2-3 euros) & R&D.")))
        assertEquals("Hello, world! It costs 1.5 dollars (about 2-3 euros) & R&D.", MarkdownImporter.toMarkdown(doc))
    }

    @Test
    fun numberedParagraphKeepsItsNumber() {
        val doc = ScriptDocument("t", "Markdown", listOf(body("1. Intro")))
        assertEquals("1\\. Intro", MarkdownImporter.toMarkdown(doc))
    }
}
