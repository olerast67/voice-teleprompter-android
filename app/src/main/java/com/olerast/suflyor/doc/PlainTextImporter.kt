package com.olerast.suflyor.doc

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * Decodes text files of unknown encoding: BOMs, strict UTF-8, UTF-16 without BOM, then single-byte guesses: Windows-1252
 * for Latin text, otherwise Windows-1251 or KOI8-R.
 */
object TextDecoding {
    private val CP1251: Charset = Charset.forName("windows-1251")
    private val KOI8R: Charset = Charset.forName("KOI8-R")
    private val CP1252: Charset = Charset.forName("windows-1252")

    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        utf16WithoutBom(bytes)?.let { return it }
        strictUtf8(bytes)?.let { return it }
        if (looksLatin(bytes)) return String(bytes, CP1252)
        val cp1251 = String(bytes, CP1251)
        val koi8 = String(bytes, KOI8R)
        return if (cyrillicScore(koi8) > cyrillicScore(cp1251)) koi8 else cp1251
    }

    /**
     * UTF-8 unless it clearly is not. A file cut in the middle of a character or with a few broken bytes is still
     * UTF-8 (the bad spots become "�"); single-byte Cyrillic text produces almost nothing but errors.
     */
    private fun strictUtf8(bytes: ByteArray): String? {
        try {
            return Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: CharacterCodingException) {
            // fall through to the tolerant check
        }
        val lenient = String(bytes, Charsets.UTF_8)
        val bad = lenient.count { it == '�' }
        val nonAscii = lenient.count { it.code >= 0x80 && it != '�' }
        return if (bad * 50 <= nonAscii && bad <= 16) lenient else null
    }

    /** In UTF-16 text (Latin or Cyrillic) every high byte is 0x00 or 0x04; single-byte encodings never look like that. */
    private fun utf16WithoutBom(bytes: ByteArray): String? {
        if (bytes.size < 4) return null
        val n = minOf(bytes.size, 4000) / 2 * 2
        var highEven = 0
        var highOdd = 0
        for (i in 0 until n) {
            val b = bytes[i].toInt()
            if (b == 0 || b == 4) {
                if (i % 2 == 0) highEven++ else highOdd++
            }
        }
        val half = n / 2
        return when {
            highOdd > half * 0.7 && highEven < half * 0.1 -> String(bytes, Charsets.UTF_16LE)
            highEven > half * 0.7 && highOdd < half * 0.1 -> String(bytes, Charsets.UTF_16BE)
            else -> null
        }
    }

    /**
     * In Cyrillic single-byte text, whole words are made of bytes 0x80-0xFF; in Latin text (German, French, Spanish...)
     * those bytes sit next to ASCII letters in the same word, as in "für" or "¿Qué". Counts the words with such bytes.
     * One-letter words ("è", "à", "é") and lone signs say little: Russian has "и" and "в" too. They only matter in a
     * text without longer words of either kind, which is Latin if most of its words are plain ASCII.
     */
    private fun looksLatin(bytes: ByteArray): Boolean {
        var mixed = 0
        var highOnly = 0
        var oneLetter = 0
        var asciiOnly = 0
        var hasHigh = false
        var hasAscii = false
        var highLetters = 0
        for (i in 0..bytes.size) {
            val b = if (i < bytes.size) bytes[i].toInt() and 0xFF else ' '.code
            when {
                b >= 0x80 -> {
                    hasHigh = true
                    if (b >= 0xC0) highLetters++
                }
                b in 'a'.code..'z'.code || b in 'A'.code..'Z'.code -> hasAscii = true
                else -> {
                    when {
                        hasHigh && hasAscii -> mixed++
                        highLetters > 1 -> highOnly++
                        highLetters == 1 -> oneLetter++
                        hasAscii -> asciiOnly++
                    }
                    hasHigh = false
                    hasAscii = false
                    highLetters = 0
                }
            }
        }
        return mixed > highOnly || (highOnly == 0 && asciiOnly > 2 * oneLetter)
    }

    /** Frequent lowercase Russian letters score up, uppercase letters inside words score down. */
    private fun cyrillicScore(s: String): Int {
        var score = 0
        var prevLetter = false
        for (ch in s) {
            if (ch in "оеаинтсрвлкмдпу") score += 2
            if (ch in 'А'..'Я' && prevLetter) score -= 3
            prevLetter = ch.isLetter()
        }
        return score
    }
}

object PlainTextImporter {
    fun parse(text: String, title: String, format: String = "TXT"): ScriptDocument {
        val src = text.replace("\r\n", "\n").replace('\r', '\n')
        val hasBlankLines = Regex("\n[ \t ]*\n").containsMatchIn(src.trim())
        val paragraphs = mutableListOf<Paragraph>()
        val pb = ParagraphBuilder()
        fun flush() {
            pb.build()?.let { paragraphs += it }
            pb.clear()
        }
        for (line in src.split('\n')) {
            if (line.isBlank()) {
                flush()
                continue
            }
            if (hasBlankLines) {
                // Blocks are separated by blank lines; single line breaks inside a block are soft wraps.
                pb.append(" ")
                pb.append(line)
            } else {
                // No blank lines at all: every line is its own paragraph (typical for notes apps).
                pb.append(line)
                flush()
            }
        }
        flush()
        return ScriptDocument(title, format, paragraphs)
    }
}
