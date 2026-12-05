package com.olerast.suflyor

import com.olerast.suflyor.data.ScriptRestore
import com.olerast.suflyor.doc.ImportError
import com.olerast.suflyor.doc.ImportException
import com.olerast.suflyor.doc.MarkdownImporter
import com.olerast.suflyor.doc.ScriptArchive
import com.olerast.suflyor.doc.ScriptArchive.Entry
import com.olerast.suflyor.doc.ScriptDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ScriptArchiveTest {
    private fun archive(scripts: List<Entry>): ByteArray =
        ByteArrayOutputStream().also { ScriptArchive.write(scripts, it) }.toByteArray()

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z ->
            for ((name, data) in entries) {
                z.putNextEntry(ZipEntry(name))
                z.write(data)
                z.closeEntry()
            }
        }
    }.toByteArray()

    @Test
    fun roundTripKeepsTitlesTextLanguageAndOrder() {
        val scripts = listOf(
            Entry("Дрон для путешествий", "# Вступление\n\nСегодня **разберём**, как выбрать дрон.\n\n[пауза] И не переплатить."),
            Entry("Second", "Plain English text.", speechLang = "en"),
        )
        val bytes = archive(scripts)
        assertTrue(ScriptArchive.isArchive(bytes))
        val contents = ScriptArchive.read(bytes)
        assertEquals(scripts, contents.entries)
        assertEquals(0, contents.dropped)
        // What the app does with an entry: the Markdown parses back into the same document.
        assertEquals(3, MarkdownImporter.parse(contents.entries[0].text, "t").paragraphs.size)
    }

    @Test
    fun restoringSameArchiveTwiceWritesEachScriptOnlyOnce() {
        val bytes = archive(listOf(Entry("First", "Hello **world**"), Entry("Second", "Other text", speechLang = "en")))
        val stored = mutableListOf<ScriptDocument>()
        fun restore(): ScriptRestore.Result {
            val docs = ScriptArchive.read(bytes).entries.map {
                MarkdownImporter.parse(it.text, it.title).copy(speechLang = it.speechLang)
            }
            return ScriptRestore.write(stored.asSequence(), docs) { _, doc -> stored.add(doc) }
        }

        assertEquals(ScriptRestore.Result(2, 0, 0), restore())
        val firstRestore = stored.toList()
        assertEquals(ScriptRestore.Result(0, 2, 0), restore())
        assertEquals(firstRestore, stored)
    }

    @Test
    fun restoreSkipsSameTitleAndTextButKeepsOtherVersions() {
        val original = MarkdownImporter.parse("First **version**", "Intro")
            .copy(format = ScriptDocument.FORMAT_TEXT, speechLang = "en")
        val duplicate = MarkdownImporter.parse("First version", "Intro")
        val edited = MarkdownImporter.parse("Second version", "Intro")
        val renamed = duplicate.copy(title = "Opening")
        val written = mutableListOf<ScriptDocument>()
        val result = ScriptRestore.write(sequenceOf(original), listOf(duplicate, edited, renamed, edited)) { _, doc ->
            written.add(doc)
        }

        assertEquals(ScriptRestore.Result(2, 2, 0), result)
        assertEquals(listOf(edited, renamed), written)
    }

    @Test
    fun failedWriteDoesNotMarkScriptAsAlreadyRestored() {
        val doc = MarkdownImporter.parse("Text", "Title")
        val writes = mutableListOf<Int>()
        val result = ScriptRestore.write(emptySequence(), listOf(doc, doc, doc)) { i, _ ->
            writes.add(i)
            i != 0
        }

        assertEquals(ScriptRestore.Result(1, 1, 1), result)
        assertEquals(listOf(0, 1), writes)
    }

    @Test
    fun sameUnsafeAndHiddenTitlesGetDistinctVisibleNames() {
        val bytes = archive(
            listOf(Entry("a/b:c?", "one"), Entry("a/b:c?", "two"), Entry("", "three"), Entry("...", "four"), Entry(".NET notes", "five")),
        )
        val titles = ScriptArchive.read(bytes).entries.map { it.title }
        assertEquals(listOf("a b c", "a b c (2)", "script", "script (2)", "NET notes"), titles)
    }

    @Test
    fun officeDocumentsAndForeignZipsAreNotArchives() {
        assertFalse(ScriptArchive.isArchive(zip("word/document.xml" to "<w/>".toByteArray(), "notes.md" to "x".toByteArray())))
        assertFalse(ScriptArchive.isArchive(zip("mimetype" to "application/vnd.oasis.opendocument.text".toByteArray())))
        assertFalse(ScriptArchive.isArchive(zip("photo.jpg" to ByteArray(10))))
        assertFalse(ScriptArchive.isArchive("not a zip".toByteArray()))
    }

    @Test
    fun onlyTextFilesAreRead() {
        val bytes = zip(
            "folder/one.md" to "first".toByteArray(),
            "__MACOSX/folder/._one.md" to ByteArray(4),
            "picture.png" to ByteArray(100),
            "two.txt" to "second".toByteArray(),
        )
        assertEquals(listOf(Entry("one", "first"), Entry("two", "second")), ScriptArchive.read(bytes).entries)
    }

    @Test
    fun tooLongScriptIsDroppedAndCounted() {
        // 2 MB of spaces compresses to a few KB and is longer than any script the app takes.
        val bytes = zip("big.md" to ByteArray(2 * 1024 * 1024) { ' '.code.toByte() }, "ok.md" to "fine".toByteArray())
        val contents = ScriptArchive.read(bytes)
        assertEquals(listOf(Entry("ok", "fine")), contents.entries)
        assertEquals(1, contents.dropped)
    }

    @Test
    fun zipBombIsRefusedEvenInSkippedFiles() {
        // 40 MB of zeros in a file that is not a script still has to be inflated to be skipped.
        val bytes = zip("a.md" to "x".toByteArray(), "junk.bin" to ByteArray(40 * 1024 * 1024))
        val error = runCatching { ScriptArchive.read(bytes) }.exceptionOrNull()
        assertTrue("$error", error is ImportException && error.error == ImportError.ZipTooLarge)
    }
}
