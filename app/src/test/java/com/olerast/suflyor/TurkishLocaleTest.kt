package com.olerast.suflyor

import com.olerast.suflyor.doc.DocxImporter
import com.olerast.suflyor.doc.HtmlImporter
import com.olerast.suflyor.doc.Paragraph
import com.olerast.suflyor.script.EnglishNorm
import com.olerast.suflyor.script.PhraseBreaker
import com.olerast.suflyor.script.SpeechLang
import com.olerast.suflyor.script.TurkishNorm
import com.olerast.suflyor.speech.hotwordList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Verifies that locale-independent case conversions (hotwords, HTML tags, DOCX style names,
 * English abbreviations and phrase breaks) do not break when the phone runs in Turkish locale,
 * where "I".lowercase() is "ı" and "i".uppercase() is "İ".
 */
class TurkishLocaleTest {
    private fun withTurkishDefaultLocale(block: () -> Unit) {
        val previous = Locale.getDefault()
        Locale.setDefault(TurkishNorm.LOCALE)
        try {
            block()
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun englishHotwordsKeepWordsWithLetterI() = withTurkishDefaultLocale {
        assertEquals(
            "VIDEO/INSTAGRAM/SCRIPT",
            hotwordList(SpeechLang.EN, listOf("video", "instagram", "script")),
        )
    }

    @Test
    fun htmlImporterRecognizesUppercaseBlockTagsWithI() = withTurkishDefaultLocale {
        val doc = HtmlImporter.parse("<DIV>First line</DIV><LI>Second line</LI>", "t")
        assertEquals(listOf("First line", "Second line"), doc.paragraphs.map { it.text })
    }

    @Test
    fun docxImporterRecognizesUppercaseHeadingStyles() = withTurkishDefaultLocale {
        val w = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
        val styles = """
            <w:styles xmlns:w="$w">
              <w:style w:type="paragraph" w:styleId="T1"><w:name w:val="TITLE"/></w:style>
            </w:styles>
        """.trimIndent()
        val document = """
            <w:document xmlns:w="$w"><w:body>
              <w:p><w:pPr><w:pStyle w:val="T1"/></w:pPr><w:r><w:t>Intro</w:t></w:r></w:p>
              <w:p><w:pPr><w:pStyle w:val="HEADING1"/></w:pPr><w:r><w:t>Chapter</w:t></w:r></w:p>
            </w:body></w:document>
        """.trimIndent()
        val zip = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry("word/styles.xml"))
                z.write(styles.toByteArray(Charsets.UTF_8))
                z.closeEntry()
                z.putNextEntry(ZipEntry("word/document.xml"))
                z.write(document.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
        }.toByteArray()
        val doc = DocxImporter.parse(zip, "t")
        assertEquals(listOf(Paragraph.Kind.HEADING, Paragraph.Kind.HEADING), doc.paragraphs.map { it.kind })
    }

    @Test
    fun englishAbbreviationAndPhraseBreakerHandleLetterI() = withTurkishDefaultLocale {
        assertFalse(EnglishNorm.isAbbreviation("I."))
        assertTrue(EnglishNorm.isAbbreviation("INC."))
        assertTrue(EnglishNorm.isAbbreviation("FIG."))

        val text = "One two three four five If you want more"
        val breaks = PhraseBreaker.breakPositions(text, maxWords = 7, lang = SpeechLang.EN)
        assertTrue(breaks.contains(text.indexOf(" If")))
    }

    @Test
    fun languageDetectionCountsCapitalizedIFunctionWords() = withTurkishDefaultLocale {
        // Without Locale.ROOT, "In/It/Is/If/I" lowercase to "ın/ıt/ıs/ıf/ı" and score 0 English hits,
        // letting three French words ("de la le") misclassify the script as French.
        assertEquals(SpeechLang.EN, SpeechLang.latinByFunctionWords("In It Is If I de la le"))
    }
}
