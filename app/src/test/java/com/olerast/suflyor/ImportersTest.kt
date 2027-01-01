package com.olerast.suflyor

import com.olerast.suflyor.doc.DocumentImporter
import com.olerast.suflyor.doc.DocxImporter
import com.olerast.suflyor.doc.HtmlImporter
import com.olerast.suflyor.doc.ImportError
import com.olerast.suflyor.doc.ImportException
import com.olerast.suflyor.doc.ImportWarning
import com.olerast.suflyor.doc.MarkdownImporter
import com.olerast.suflyor.doc.OdtImporter
import com.olerast.suflyor.doc.Paragraph
import com.olerast.suflyor.doc.PdfTextLayout
import com.olerast.suflyor.doc.PlainTextImporter
import com.olerast.suflyor.doc.RtfImporter
import com.olerast.suflyor.doc.Sax
import com.olerast.suflyor.doc.ScriptDocument
import com.olerast.suflyor.doc.SubtitleImporter
import com.olerast.suflyor.doc.TextDecoding
import com.olerast.suflyor.script.PhraseBreaker
import com.olerast.suflyor.script.ScriptLayout
import com.olerast.suflyor.script.SpeechLang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

class ImportersTest {
    private val ru = "Привет, мир! Это проверка кодировки: ёжик и щука."

    @Test
    fun decodesCommonRussianEncodings() {
        assertEquals(ru, TextDecoding.decode(ru.toByteArray(Charsets.UTF_8)))
        assertEquals(ru, TextDecoding.decode(ru.toByteArray(Charset.forName("windows-1251"))))
        assertEquals(ru, TextDecoding.decode(ru.toByteArray(Charset.forName("KOI8-R"))))
        assertEquals(ru, TextDecoding.decode(ru.toByteArray(Charsets.UTF_16LE)))
        assertEquals(ru, TextDecoding.decode(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + ru.toByteArray()))
    }

    @Test
    fun decodesWesternEuropeanWindows1252() {
        val cp1252 = Charset.forName("windows-1252")
        for (text in listOf(
            "Für die Straße müssen wir früh los. Größe und Übung zählen.",
            "Où est passé l'élève ? Il a déjà mangé à midi, ça va.",
            "¿Qué pasó mañana? El niño comió piña.",
            "Tom è felice",
            "La vita è bella. Tom è felice e Maria è a casa.",
            "Questa città è bella, ma è lontana ed è cara.",
            "Il est à Paris, à côté de la gare, à midi.",
            "Het kost € 50.",
        )) {
            assertEquals(text, TextDecoding.decode(text.toByteArray(cp1252)))
        }
    }

    @Test
    fun decodesPolishWindows1250() {
        val text = "Zażółć gęślą jaźń. Wczoraj byłam na zakupach i książka leżała na półce."
        assertEquals(text, TextDecoding.decode(text.toByteArray(Charset.forName("windows-1250"))))
    }

    @Test
    fun shortLatinTextsKeepTheirDistinctiveLetters() {
        for ((encoding, samples) in listOf(
            "windows-1250" to listOf("książka", "Włącz nagrywanie"),
            "windows-1254" to listOf("yağmur", "Bugün yağmur yağıyor.", "İyi akşamlar, bugün hava çok güzel."),
            "windows-1252" to listOf("Þetta er nýtt.", "Það er nýtt.", "Þýska", "x³y + x¹y"),
        )) {
            for (sample in samples) {
                assertEquals(sample, TextDecoding.decode(sample.toByteArray(Charset.forName(encoding))))
            }
        }
    }

    @Test
    fun decodesTurkishWindows1254() {
        val text = "İyi akşamlar, bugün hava çok güzel. Işığı açıp yağmurun sesini dinliyorum."
        assertEquals(text, TextDecoding.decode(text.toByteArray(Charset.forName("windows-1254"))))
    }

    @Test
    fun keepsWindows1252TextThatSharesBytesWithPolishAndTurkish() {
        val cp1252 = Charset.forName("windows-1252")
        for (text in listOf(
            "Das Becken fasst 50 m³ Wasser¹ und kostet 20 £.",
            "¿Qué tal?¿Vienes mañana? La 1ª sesión es el nº 3.",
            "Það er ný bók á borðinu og hún er mjög góð.",
            "Hvernig býr maður til kökur? Ég veit það ekki.",
        )) {
            assertEquals(text, TextDecoding.decode(text.toByteArray(cp1252)))
        }
    }

    @Test
    fun keepsRussianWithLatinWordsAsCyrillic() {
        for (text in listOf(
            "Откройте файл в Google Docs и нажмите Сохранить, версия 2.1 уже готова.",
            "iPhone и Android",
            "Meta, Google и Apple",
            "Google Docs for her и её Mac",
            "Instagram, TikTok, YouTube Shorts и Telegram: где снимать",
        )) {
            assertEquals(text, TextDecoding.decode(text.toByteArray(Charset.forName("windows-1251"))))
            assertEquals(text, TextDecoding.decode(text.toByteArray(Charset.forName("KOI8-R"))))
        }
    }

    @Test
    fun quotedAppNamesDoNotTurnWindows1251IntoLatin() {
        val cp1251 = Charset.forName("windows-1251")
        for (text in listOf(
            "Я снимаю «Reels» и «Shorts»",
            "Я работаю в “Google” и “Apple”",
            "Я в «Telegram»",
            "Я снимаю «Reels» и «Shorts».\n".repeat(4),
        )) {
            assertEquals(text, TextDecoding.decode(text.toByteArray(cp1251)))
        }
    }

    @Test
    fun plainTextParagraphs() {
        val lines = PlainTextImporter.parse("Первая строка\nВторая строка\nТретья", "t")
        assertEquals(3, lines.paragraphs.size)
        val blocks = PlainTextImporter.parse("Абзац один,\nпродолжение.\n\nАбзац два.", "t")
        assertEquals(listOf("Абзац один, продолжение.", "Абзац два."), blocks.paragraphs.map { it.text })
    }

    @Test
    fun srtKeepsSpokenNumbersAndJoinsLinesWithinEachCue() {
        val srt = """
            1
            00:00:01,000 --> 00:00:04,000
            <i>Count</i> to
            three.

            2
            00:00:05,000 --> 00:00:06,000
            123
        """.trimIndent().replace("\n", "\r\n")
        val doc = DocumentImporter.import(srt.toByteArray(), "count.SRT", "text/plain", "Untitled") { _, _ -> error("no PDF here") }
        assertEquals(listOf("Count to three.", "123"), doc.paragraphs.map { it.text })
        assertEquals("SRT", doc.format)
    }

    @Test
    fun srtDropsPositionAndStyleCodesButKeepsOrdinaryBraces() {
        val srt = """
            1
            00:00:01,000 --> 00:00:04,000
            {\an8}Hello {\i1}there{\i0}!
            {\pos(192,20)}{laughs}

            2
            00:00:05,000 --> 00:00:06,000
            {\an8}{\i0}
        """.trimIndent()
        val doc = DocumentImporter.import(srt.toByteArray(), "hello.srt", null, "Untitled") { _, _ -> error("no PDF here") }
        assertEquals(listOf("Hello there! {laughs}"), doc.paragraphs.map { it.text })
    }

    @Test
    fun srtWithoutBlankLinesLeavesOutCueNumbers() {
        fun texts(srt: String) = SubtitleImporter.parse(srt, "t", "SRT").paragraphs.map { it.text }
        val time = "00:00:01,000 --> 00:00:02,000"
        assertEquals(
            listOf("Count to three.", "123", "Done."),
            texts("1\n$time\nCount to\nthree.\n2\n$time\n123\n3\n$time\n4\n$time\nDone."),
        )
        assertEquals(listOf("In", "2026", "we moved."), texts("$time\nIn\n$time\n2026\n$time\nwe moved."))
        assertEquals(listOf("In 2026", "we moved."), texts("1\n$time\nIn\n2026\n$time\nwe moved."))
        assertEquals(listOf("First", "Second"), texts("\uFEFF09\n$time\nFirst\n10\n$time\nSecond"))
        assertEquals(listOf("Ten", "9", "8"), texts("1\n$time\nTen\n\n2\n$time\n9\n\n3\n$time\n8"))
    }

    @Test
    fun webVttSkipsMetadataAndCueSettings() {
        val vtt = """
            WEBVTT - Captions

            STYLE
            ::cue { color: lime }

            NOTE unused cue
            00:00.000 --> 00:01.000
            Ignore this.

            intro
            00:01.000 --> 00:04.000 align:start
            <v Sam>Welcome <00:02.000>back!</v>

            00:00:05.000 --> 00:00:06.000
            <c.green>Tea &amp; coffee</c> {\an8}
        """.trimIndent()
        val bytes = ("\uFEFF" + vtt).toByteArray()
        val doc = DocumentImporter.import(bytes, "notes.txt", null, "Untitled") { _, _ -> error("no PDF here") }
        assertEquals(listOf("Welcome back!", "Tea & coffee {\\an8}"), doc.paragraphs.map { it.text })
        assertEquals("VTT", doc.format)
    }

    @Test
    fun subtitleDetectionByExtensionMimeAndHeader() {
        val text = "WEBVTTish".toByteArray()
        assertEquals(DocumentImporter.Kind.TXT, DocumentImporter.detect(text, "notes.txt", null))
        assertEquals(DocumentImporter.Kind.VTT, DocumentImporter.detect("WEBVTT\n".toByteArray(), null, null))
        assertEquals(DocumentImporter.Kind.VTT, DocumentImporter.detect(text, "clip.vtt", null))
        assertEquals(DocumentImporter.Kind.VTT, DocumentImporter.detect(text, null, "text/vtt"))
        assertEquals(DocumentImporter.Kind.SRT, DocumentImporter.detect(text, null, "application/x-subrip"))
    }

    @Test
    fun markdownKeepsHeadingsAndBoldDropsMarkup() {
        val md = """
            ---
            tags: [script]
            ---
            # Вступление
            Привет, это **важно** и ==очень== *просто*. Ссылка: [канал](https://t.me/x), [[Заметка|алиас]].
            ~~удалённый текст~~ Остаток.

            - первый пункт
            - второй пункт
            <!-- комментарий -->
            %% obsidian comment %%
        """.trimIndent()
        val doc = MarkdownImporter.parse(md, "t")
        assertEquals(Paragraph.Kind.HEADING, doc.paragraphs[0].kind)
        assertEquals("Вступление", doc.paragraphs[0].text)
        val body = doc.paragraphs[1]
        assertEquals("Привет, это важно и очень просто. Ссылка: канал, алиас. Остаток.", body.text)
        assertEquals(listOf("важно", "очень"), body.emphasis.map { body.text.substring(it.first, it.last + 1) })
        assertEquals(listOf("первый пункт", "второй пункт"), doc.paragraphs.drop(2).map { it.text })
    }

    @Test
    fun markdownItalicAroundAndInsideBold() {
        fun check(md: String, text: String, vararg bold: String) {
            val p = MarkdownImporter.parse(md, "t").paragraphs.single()
            assertEquals(md, text, p.text)
            assertEquals(md, bold.toList(), p.emphasis.map { text.substring(it.first, it.last + 1) })
        }
        check("Say ***this*** now", "Say this now", "this")
        check("___All of it___", "All of it", "All of it")
        check("*all **of** it*", "all of it", "of")
        check("**bold *both***", "bold both", "bold both")
        check("*soft **both***", "soft both", "both")
        check("***both** soft*", "both soft", "both")
        check("**a***b* and _**c**_", "ab and c", "a", "c")
        check("5 * **3** * 2 and **5***", "5 * 3 * 2 and 5*", "3", "5")
        check("Files `*.kt` and **not** `*.java`, `<b>` or `\\*x*`", "Files *.kt and not *.java, <b> or *x*", "not")
    }

    @Test
    fun docxParagraphsHeadingsBoldAndDeletions() {
        val w = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
        val document = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="$w"><w:body>
              <w:p><w:pPr><w:pStyle w:val="1"/></w:pPr><w:r><w:t>Заголовок</w:t></w:r></w:p>
              <w:p><w:r><w:t xml:space="preserve">Обычный </w:t></w:r><w:r><w:rPr><w:b/></w:rPr><w:t>жирный</w:t></w:r>
                <w:del><w:r><w:delText>удалено</w:delText></w:r></w:del><w:r><w:t xml:space="preserve"> текст</w:t></w:r></w:p>
              <w:p><w:r><w:rPr><w:b w:val="0"/></w:rPr><w:t>Не</w:t></w:r><w:r><w:tab/><w:t>жирный</w:t></w:r></w:p>
            </w:body></w:document>
        """.trimIndent()
        val styles = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:styles xmlns:w="$w"><w:style w:type="paragraph" w:styleId="1"><w:name w:val="heading 1"/></w:style></w:styles>
        """.trimIndent()
        val doc = DocxImporter.parse(zip("word/document.xml" to document, "word/styles.xml" to styles), "t")
        assertEquals(listOf("Заголовок", "Обычный жирный текст", "Не жирный"), doc.paragraphs.map { it.text })
        assertEquals(Paragraph.Kind.HEADING, doc.paragraphs[0].kind)
        val p = doc.paragraphs[1]
        assertEquals(listOf("жирный"), p.emphasis.map { p.text.substring(it.first, it.last + 1) })
        assertTrue(doc.paragraphs[2].emphasis.isEmpty())
        assertEquals(DocumentImporter.Kind.DOCX, DocumentImporter.detect(zip("word/document.xml" to document), "x.bin", null))
    }

    @Test
    fun odtParagraphs() {
        val content = """
            <?xml version="1.0" encoding="UTF-8"?>
            <office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
                xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"><office:body><office:text>
              <text:h>Тема</text:h><text:p>Раз<text:s/>два<text:note><text:note-body><text:p>сноска</text:p></text:note-body></text:note></text:p>
            </office:text></office:body></office:document-content>
        """.trimIndent()
        val doc = OdtImporter.parse(zip("content.xml" to content), "t")
        assertEquals(listOf("Тема", "Раз два"), doc.paragraphs.map { it.text })
    }

    @Test
    fun odtLeavesOutFootnoteNumbersAndPictureDescriptions() {
        val content = """
            <?xml version="1.0" encoding="UTF-8"?>
            <office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
                xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
                xmlns:draw="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
                xmlns:svg="urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0"><office:body><office:text>
              <text:p>Sales grew<text:note text:note-class="footnote"><text:note-citation>1</text:note-citation><text:note-body><text:p>Report, page 4</text:p></text:note-body></text:note> again.</text:p>
              <text:p>Look<draw:frame><draw:image/><svg:title>Chart</svg:title><svg:desc>A rising line</svg:desc></draw:frame> here.</text:p>
              <text:p><draw:frame><draw:text-box><text:p>In a box</text:p></draw:text-box><svg:desc>Box</svg:desc></draw:frame></text:p>
            </office:text></office:body></office:document-content>
        """.trimIndent()
        val doc = OdtImporter.parse(zip("content.xml" to content), "t")
        assertEquals(listOf("Sales grew again.", "Look here.", "In a box"), doc.paragraphs.map { it.text })
    }

    @Test
    fun rtfWithCodepageUnicodeAndBold() {
        val rtf = "{\\rtf1\\ansi\\ansicpg1251{\\fonttbl{\\f0 Arial;}}\\f0 \\'cf\\'f0\\'e8\\'e2\\'e5\\'f2 {\\b \\u1084?\\u1080?\\u1088?}!\\par Второй\\par}"
        val doc = RtfImporter.parse(rtf.toByteArray(Charsets.UTF_8), "t")
        // Non-ASCII typed directly into RTF is not valid RTF; only the first paragraph is checked for escapes.
        val p = doc.paragraphs[0]
        assertEquals("Привет мир!", p.text)
        assertEquals(listOf("мир"), p.emphasis.map { p.text.substring(it.first, it.last + 1) })
    }

    @Test
    fun htmlBlocksAndEntities() {
        val html = "<html><head><title>T</title><style>p{}</style></head><body><h1>Тема</h1><p>Раз&nbsp;&laquo;два&raquo; <b>три</b></p><p>Четыре<br>пять</p></body></html>"
        val doc = HtmlImporter.parse(html, "t")
        assertEquals(listOf("Тема", "Раз «два» три", "Четыре", "пять"), doc.paragraphs.map { it.text })
        assertEquals(Paragraph.Kind.HEADING, doc.paragraphs[0].kind)
    }

    @Test
    fun htmlTableCellsAndSmallBlocksStayApart() {
        fun texts(html: String) = HtmlImporter.parse(html, "t").paragraphs.map { it.text }
        assertEquals(
            listOf("Plan", "Time Topic", "9:30 Opening words", "10:00 Questions"),
            texts(
                "<table><caption>Plan</caption><tr><th>Time</th><th>Topic</th></tr>" +
                    "<tr><td>9:30</td><td></td><td>Opening <b>words</b></td></tr><tr><td>10:00<td>Questions</table>",
            ),
        )
        assertEquals(listOf("One", "Two"), texts("<table><tr><td><p>One</p></td><td><p>Two</p></td></tr></table>"))
        assertEquals(listOf("Question", "Answer", "End"), texts("<details><summary>Question</summary>Answer</details>End"))
    }

    @Test
    fun htmlLettersSavedByName() {
        val html = "<head><title>Caf&eacute;</title></head><p>&iquest;D&oacute;nde est&aacute; el ni&ntilde;o? &Uuml;ber die Stra&szlig;e, &oelig;uvre, " +
            "&Alpha;&rho;&chi;&iota;&kappa;&#972;&sigmaf; &Sigma;&omega;, 5&nbsp;&euro;, &frac12;, a&zwnj;b</p><p>&AMP; &unknown; R&D;</p>"
        val doc = HtmlImporter.parse(html, "t")
        assertEquals("Café", doc.title)
        assertEquals(
            listOf("¿Dónde está el niño? Über die Straße, œuvre, Αρχικός Σω, 5 €, ½, ab", "&AMP; &unknown; R&D;"),
            doc.paragraphs.map { it.text },
        )
        assertEquals("\u00A0 \u00FF \u0391 \u03A1 \u03A3 \u03A9 \u03B1 \u03C9", HtmlImporter.decode("&nbsp; &yuml; &Alpha; &Rho; &Sigma; &Omega; &alpha; &omega;"))
        val srt = "1\n00:00:01,000 --> 00:00:02,000\nVoil&agrave; d&eacute;j&agrave;\n"
        assertEquals("Voilà déjà", SubtitleImporter.parse(srt, "t", "SRT").paragraphs.single().text)
    }

    @Test
    fun rtfFontCharsetOverridesDocumentCodepage() {
        // WordPad on an English Windows: \ansicpg1252, Cyrillic text in a \fcharset204 font.
        val rtf = "{\\rtf1\\ansi\\ansicpg1252\\deff0{\\fonttbl{\\f0\\fnil\\fcharset0 Calibri;}{\\f1\\fnil\\fcharset204 Calibri;}}" +
            "\\f1 \\'cf\\'f0\\'e8\\'e2\\'e5\\'f2 \\f0 caf\\'e9\\par}"
        val doc = RtfImporter.parse(rtf.toByteArray(Charsets.ISO_8859_1), "t")
        assertEquals("Привет café", doc.paragraphs[0].text)
    }

    @Test
    fun rtfLeavesOutListNumbersAndCutText() {
        fun texts(body: String) = RtfImporter.parse(
            "{\\rtf1\\ansi\\ansicpg1251{\\fonttbl{\\f0\\fcharset204 Arial;}{\\f3\\fcharset2 Symbol;}}\\f0 $body}".toByteArray(Charsets.ISO_8859_1), "t",
        ).paragraphs.map { it.text }

        // TextEdit, Word and WordPad store the number or bullet as text in front of the item.
        assertEquals(listOf("First", "Second", "Dot"), texts("{\\listtext\t1\t}First\\\n{\\listtext\t2\t}Second\\\n{\\listtext\t\\uc0\\u8226 \t}Dot\\\n"))
        assertEquals(listOf("Раз", "Два"), texts("{\\listtext\\pard\\plain\\f3 \\'b7\\tab}\\'d0\\'e0\\'e7\\par{\\pntext\\f0 2.\\tab}\\'c4\\'e2\\'e0\\par"))
        // A number typed by hand is part of the text.
        assertEquals(listOf("1. Intro"), texts("1.\\tab Intro\\par"))

        for (cut in listOf("strike", "striked1", "v", "deleted")) {
            assertEquals(cut, listOf("Keep this"), texts("Keep {\\$cut \\'cd\\'e5\\u1090?}this\\par{\\$cut gone\\par}"))
            assertEquals(cut, listOf("Keep this"), texts("Keep \\$cut not \\plain this\\par"))
        }
        assertEquals(listOf("ab", "d"), texts("a\\strike0\\striked0\\v0 b\\par\\strike\\v c\\strike0 c\\v0 d\\par"))
    }

    @Test
    fun hostileMarkupStaysLinear() {
        val html = "<p>" + "<".repeat(20_000) + "a <!-- x" + "<script".repeat(2_000) + "</p>"
        val started = System.nanoTime()
        HtmlImporter.parse(html, "t")
        HtmlImporter.parse("<s><p hidden \"' style=text-decoration:text-decoration:>".repeat(20_000) + "</p>".repeat(20_000), "t")
        val md = "[".repeat(20_000) + "**".repeat(10_000) + "~~".repeat(10_000) + "<!--" + "%%x".repeat(1)
        MarkdownImporter.parse(md, "t")
        assertTrue((System.nanoTime() - started) / 1_000_000 < 3_000)
        // Closed comments still disappear; an unclosed one keeps the text.
        assertEquals(listOf("Раз три"), MarkdownImporter.parse("Раз <!-- два --> три", "t").paragraphs.map { it.text })
        assertEquals(listOf("<p>Текст</p>"), HtmlImporter.parse("<script>alert(1)</script><p>Текст</p><!-- c -->", "t").paragraphs.map { "<p>${it.text}</p>" })
    }

    @Test
    fun pdfLinesBecomeParagraphs() {
        val page = listOf(
            "Это длинная строка текста, которая переносится на следующую стро-",
            "ку и продолжается дальше почти до самого конца этой строки текста,",
            "а потом заканчивается коротко.",
            "12",
            "Новый абзац начинается здесь и тоже идёт на всю ширину строки.",
        ).joinToString("\n")
        val out = PdfTextLayout.paragraphs(listOf(page))
        assertEquals(
            "Это длинная строка текста, которая переносится на следующую строку и продолжается дальше почти " +
                "до самого конца этой строки текста, а потом заканчивается коротко.",
            out[0],
        )
        assertEquals(2, out.size)
    }

    @Test
    fun phraseBreaking() {
        val text = "Это очень важный момент, который стоит запомнить навсегда. Да."
        val positions = PhraseBreaker.breakPositions(text, 7)
        val chars = text.toCharArray()
        positions.forEach { chars[it] = '\n' }
        assertEquals(listOf("Это очень важный момент,", "который стоит запомнить навсегда.", "Да."), String(chars).lines())
    }

    @Test
    fun layoutOffsetsStayConsistent() {
        val doc = ScriptDocument("t", "t", listOf(Paragraph("Раз два, три четыре пять шесть семь восемь девять десять.", emphasis = listOf(4..6))))
        val m = ScriptLayout.build(doc, phraseMode = true, maxWords = 4)
        m.tokens.forEach { t -> assertEquals(t.norm, m.displayText.substring(t.start, t.end).lowercase()) }
        assertEquals("два", m.displayText.substring(m.emphasis[0].first, m.emphasis[0].last + 1))
        assertTrue(m.displayText.contains('\n'))
    }

    @Test
    fun markdownReadsNamedCharactersAndLineBreaks() {
        fun text(md: String) = MarkdownImporter.parse(md, "t").paragraphs.map { it.text }
        assertEquals(listOf("Tom & Jerry — café"), text("Tom &amp; Jerry &#8212; caf&eacute;"))
        assertEquals(listOf("one two three"), text("one<br>two<BR />three"))
        // A line of its own that only keeps a distance.
        assertEquals(listOf("one", "two"), text("one\n\n&nbsp;\n\ntwo"))
        // What they stand for is text, not markup; in code and after a backslash they are not read at all.
        assertEquals(listOf("<b> is *not* bold"), text("&lt;b&gt; is &#42;not&#42; bold"))
        assertEquals(listOf("&amp; and &amp; and &unknown; and R&D;"), text("`&amp;` and \\&amp; and &unknown; and R&D;"))
    }

    @Test
    fun markdownLongSpansAndHostileLines() {
        val cut = "вырезано ".repeat(150)
        assertEquals(
            listOf("Вступление ОСТАВИТЬ конец"),
            MarkdownImporter.parse("Вступление ~~$cut~~ ОСТАВИТЬ ~~коротко~~ конец", "t").paragraphs.map { it.text },
        )
        val bold = MarkdownImporter.parse("**${"жирно ".repeat(200)}** обычные **кратко**", "t").paragraphs[0]
        assertTrue(!bold.text.contains('*') && bold.emphasis.any { it.first == 0 })
        val image = "Вступление ![кадр](data:image/png;base64,${"A".repeat(6000)}) конец"
        assertEquals(listOf("Вступление конец"), MarkdownImporter.parse(image, "t").paragraphs.map { it.text })
        assertEquals("C#", MarkdownImporter.parse("# C#", "t").paragraphs[0].text)
        assertEquals("Заголовок", MarkdownImporter.parse("## Заголовок ##", "t").paragraphs[0].text)
        assertEquals(listOf("курсив и snake_case и 2*3*4"), MarkdownImporter.parse("*курсив* и _snake_case_ и 2*3*4", "t").paragraphs.map { it.text })

        val started = System.nanoTime()
        MarkdownImporter.parse("# a" + " ".repeat(20_000) + "b\n\n|--" + " ".repeat(20_000) + "x\n\n" + "*a ".repeat(100_000), "t")
        MarkdownImporter.parse("[a](x ".repeat(100_000) + "![a](x ".repeat(100_000), "t")
        assertTrue((System.nanoTime() - started) / 1_000_000 < 3_000)
    }

    @Test
    fun markdownRuleAtTheStartIsNotFrontMatter() {
        fun texts(md: String) = MarkdownImporter.parse(md, "t").paragraphs.map { it.text }
        assertEquals(listOf("Welcome to the show!", "First topic.", "Bye."), texts("---\nWelcome to the show!\n\n---\n\nFirst topic.\n\n---\nBye."))
        assertEquals(listOf("Welcome", "First topic."), texts("---\r\n\r\n# Welcome\r\n\r\n---\r\nFirst topic."))
        assertEquals(listOf("We start at 10:30.", "First topic."), texts("---\nWe start at 10:30.\n---\nFirst topic."))
        val properties = "tags:\n- script\n  - video\nDue date: 2026-12-31\n# comment\n\naliases: [\n  a\n]\nsummary: >\n  Long\n  text"
        assertEquals(listOf("Text."), texts("---\n$properties\n---\nText."))
        assertEquals(listOf("Text."), texts("---\n\n# metadata\n$properties\n---\nText."))
        assertEquals(listOf("Intro", "Text."), texts("---\n# Intro\n---\nText."))
        assertEquals(listOf("Text."), texts("---\n---\nText."))
    }

    @Test
    fun htmlDeclarationsDataUrisAndOptionalHead() {
        val html = "<!DOCTYPE html><html><head><meta charset=utf-8><title>Мой</title>\n<body>" +
            "<p>Первый <img src=\"data:image/png;base64,${"A".repeat(6000)}\"> абзац.</p>" +
            "<![if !supportLists]>1. <![endif]><p>Второй.</p><noscript>без закрытия<p>Третий.</p></body></html>"
        val doc = HtmlImporter.parse(html, "t")
        assertEquals("Мой", doc.title)
        assertEquals(listOf("Первый абзац.", "1.", "Второй.", "без закрытия", "Третий."), doc.paragraphs.map { it.text })
        val xhtml = "<?xml version=\"1.0\" encoding=\"utf-8\"?><html><body><p>Текст</p></body></html>"
        assertEquals(listOf("Текст"), HtmlImporter.parse(xhtml, "t").paragraphs.map { it.text })
    }

    @Test
    fun htmlLeavesOutDeletedStruckAndHiddenText() {
        fun texts(html: String) = HtmlImporter.parse(html, "t").paragraphs.map { it.text }
        assertEquals(listOf("We meet on Friday."), texts("We meet on <s>Monday</s> <del>Tue<b>s</b>day</del> <strike>noon</strike> Friday."))
        // How Word saves hidden text, and Google Docs copies struck text.
        assertEquals(
            listOf("Say this and this."),
            texts(
                "<p>Say this <span style='display:none;mso-hide:all'>not <span>this</span> </span>" +
                    "<span style=\"font-weight:700;text-decoration:line-through\">nor this </span>and <span style=\"text-decoration:none\">this.</span></p>",
            ),
        )
        assertEquals(
            listOf("First", "Last"),
            texts("<h1>First</h1><div style=\"DISPLAY: none\"><h2>Menu</h2><div>One</div><p>Two</div><del><p>Three</p></del><p hidden>Four</p><p>Last</p>"),
        )
        // A class called "hidden" says nothing, and a tag without its end must not take the script with it.
        assertEquals(listOf("Shown", "Kept", "Rest"), texts("<p class=\"menu hidden md:block\">Shown</p><p><s>Kept</p><p>Rest</p>"))
        // Nor does a value of another attribute.
        assertEquals(
            listOf("Visible", "Still here"),
            texts("""<p title='use style="display:none" here'>Visible</p><p style="--display:none">Still here</p>"""),
        )
        assertEquals(listOf("Shown"), texts("<p style='display: none !important'>Hidden</p><p>Shown</p>"))
        assertEquals(listOf("One", "Two"), texts("<p title=\"display:none\" data-style='text-decoration:line-through'>One</p><p class = hidden>Two</p>"))
        val bold = HtmlImporter.parse("<p><b>One <s>two</b> three</s> four</p>", "t").paragraphs.single()
        assertEquals("One four", bold.text)
        assertEquals(listOf(0..2), bold.emphasis)
    }

    @Test
    fun docxWithDtdIsRefusedWhereverItHides() {
        val w = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
        val body = "<w:document xmlns:w=\"$w\"><w:body><w:p><w:r><w:t>&b;</w:t></w:r></w:p></w:body></w:document>"
        val dtd = "<!DOCTYPE w:document [<!ENTITY a \"aaaaaaaaaa\"><!ENTITY b \"&a;&a;&a;&a;&a;&a;&a;&a;\">]>"
        // The text check only sees the first 4 KB; the parser must still refuse a DTD after a long comment.
        val late = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><!--${"x".repeat(5000)}-->$dtd$body"
        for (androidLike in listOf(false, true)) {
            Sax.onlyLexicalGuard = androidLike
            try {
                val error = runCatching { DocxImporter.parse(zip("word/document.xml" to late), "t") }.exceptionOrNull()
                assertTrue("$error", error is ImportException && error.error == ImportError.UnsafeDocument)
            } finally {
                Sax.onlyLexicalGuard = false
            }
        }
    }

    @Test
    fun secondReviewRegressions() {
        // Link targets with parentheses (Wikipedia) and deep quote / rule lines.
        assertEquals(
            listOf("См. Меркурий и ."),
            MarkdownImporter.parse("См. [Меркурий](https://en.wikipedia.org/wiki/Mercury_(planet)) и ![фото](photo_(1).jpg).", "t")
                .paragraphs.map { it.text },
        )
        MarkdownImporter.parse(">".repeat(5000) + "x\n\n" + "> ".repeat(5000) + "\n\n" + "- ".repeat(5000) + "x\n\n" + "* ".repeat(5000), "t")
        assertEquals(listOf("цитата"), MarkdownImporter.parse("> > цитата", "t").paragraphs.map { it.text })
        assertTrue(MarkdownImporter.parse("* * *", "t").paragraphs.isEmpty())

        // "<body" mentioned inside a closed head must not end the head early.
        val html = "<html><head><style>/* <body> reset */ body{margin:0}</style><!-- <body> --><title>Статья</title></head>" +
            "<body><p>Текст</p></body></html>"
        assertEquals(listOf("Текст"), HtmlImporter.parse(html, "t").paragraphs.map { it.text })

        // DOCX: the text limit is an ImportException on the JVM too; nesting depth is capped.
        val w = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
        val long = "<w:document xmlns:w=\"$w\"><w:body><w:p><w:r><w:t>${"слово ".repeat(120_000)}</w:t></w:r></w:p></w:body></w:document>"
        val error = runCatching { DocxImporter.parse(zip("word/document.xml" to long), "t") }.exceptionOrNull()
        assertTrue("$error", error is ImportException && error.error is ImportError.TextTooLong)
        val nested = "<w:document xmlns:w=\"$w\"><w:body>" + "<w:p>".repeat(100_000) + "<w:r><w:t>глубоко</w:t></w:r>" +
            "</w:p>".repeat(100_000) + "</w:body></w:document>"
        assertEquals(listOf("глубоко"), DocxImporter.parse(zip("word/document.xml" to nested), "t").paragraphs.map { it.text })
    }

    @Test
    fun rtfWithAbsurdFontNumbersStillImports() {
        val rtf = "{\\rtf1\\ansi{\\fonttbl{\\f99999999999\\fnil\\fcharset99999999999 Arial;}}\\f0 Hello\\par}"
        assertEquals(listOf("Hello"), RtfImporter.parse(rtf.toByteArray(Charsets.ISO_8859_1), "t").paragraphs.map { it.text })
    }

    @Test
    fun importErrorsAndDefaultTitle() {
        fun importFile(bytes: ByteArray, name: String?) =
            DocumentImporter.import(bytes, name, null, "Untitled") { _, _ -> error("no PDF here") }
        fun errorOf(block: () -> Any) = (runCatching(block).exceptionOrNull() as? ImportException)?.error

        assertEquals(ImportError.EmptyFile, errorOf { importFile(ByteArray(0), "a.txt") })
        assertEquals(ImportError.NoText, errorOf { importFile(" \n\n ".toByteArray(), "a.txt") })
        assertEquals(ImportError.NoText, errorOf { importFile("WEBVTT\n\nNOTE no cues".toByteArray(), "a.vtt") })
        assertEquals(ImportError.NotText, errorOf { importFile(ByteArray(100) { 1 }, "a.bin") })
        val ole2 = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0, 0)
        assertEquals(ImportError.LegacyDoc, errorOf { importFile(ole2, "a.doc") })
        assertEquals(ImportError.UnknownZip, errorOf { importFile(zip("mimetype" to "x"), "a.zip") })
        assertEquals(ImportError.NotRtf, errorOf { RtfImporter.parse("{\\rt".toByteArray(), "t") })
        val long = "слово ".repeat(60_000)
        assertEquals(ImportError.TextTooLong(359, 300), errorOf { DocumentImporter.checkSize(DocumentImporter.fromPlainText(long, "t")) })

        // The caller's title (in the UI language) only when the file has no name.
        assertEquals("Untitled", importFile("Text".toByteArray(), null).title)
        assertEquals("notes", importFile("Text".toByteArray(), "notes.txt").title)
    }

    @Test
    fun warningCodesAndLegacySentences() {
        for (warning in listOf(ImportWarning.PdfParagraphsRebuilt, ImportWarning.DocxTables(3), ImportWarning.Raw("Что-то: raw:1"))) {
            assertEquals(warning, ImportWarning.fromCode(warning.code))
        }
        assertNull(ImportWarning.fromCode("from_a_newer_version"))

        // What 0.3 saved with the script.
        assertEquals(
            ImportWarning.PdfParagraphsRebuilt,
            ImportWarning.fromLegacyText("Абзацы в PDF восстановлены по строкам — проверь, как разбился текст."),
        )
        assertEquals(
            ImportWarning.DocxTables(2),
            ImportWarning.fromLegacyText("В документе есть таблицы (2): их ячейки показаны по порядку, как обычный текст."),
        )
        assertEquals(ImportWarning.Raw("Другое"), ImportWarning.fromLegacyText("Другое"))

        val w = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
        val table = "<w:document xmlns:w=\"$w\"><w:body><w:tbl><w:tr><w:tc><w:p><w:r><w:t>ячейка</w:t></w:r></w:p></w:tc></w:tr>" +
            "</w:tbl></w:body></w:document>"
        assertEquals(listOf(ImportWarning.DocxTables(1)), DocxImporter.parse(zip("word/document.xml" to table), "t").warnings)
    }

    @Test
    fun builtInSampleInBothLanguages() {
        for ((dir, lang, bold) in listOf(
            Triple("values", SpeechLang.EN, "Read a couple of lines"),
            Triple("values-ru", SpeechLang.RU, "Прочитай пару строк"),
        )) {
            val doc = MarkdownImporter.parse(resourceString(dir, "sample_script"), resourceString(dir, "sample_title"))
            assertEquals(Paragraph.Kind.HEADING, doc.paragraphs[0].kind)
            assertEquals(5, doc.paragraphs.size)
            assertEquals(listOf(bold), doc.paragraphs.flatMap { p -> p.emphasis.map { p.text.substring(it.first, it.last + 1) } })
            assertTrue(doc.paragraphs[3].text.startsWith("["))
            assertEquals(lang, SpeechLang.detect(doc))
        }
        // Lint isn't part of the build: every string of this area needs its Russian twin.
        assertEquals(resourceNames("values"), resourceNames("values-ru"))
    }

    private fun resourceElements(dir: String): List<Element> {
        val file = listOf("src/main/res", "app/src/main/res").map { File(it, "$dir/strings_import.xml") }.first { it.exists() }
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        return (0 until root.childNodes.length).mapNotNull { root.childNodes.item(it) as? Element }
    }

    private fun resourceNames(dir: String) = resourceElements(dir).map { it.getAttribute("name") }.toSet()

    /** A string as the app sees it: the resource compiler resolves these escapes. */
    private fun resourceString(dir: String, name: String): String =
        resourceElements(dir).first { it.tagName == "string" && it.getAttribute("name") == name }.textContent
            .replace("\\n", "\n").replace("\\'", "'").replace("\\\"", "\"")

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((name, content) in entries) {
                z.putNextEntry(ZipEntry(name))
                z.write(content.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
