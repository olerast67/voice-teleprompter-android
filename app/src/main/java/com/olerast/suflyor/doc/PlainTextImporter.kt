package com.olerast.suflyor.doc

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * Decodes text files of unknown encoding: BOMs, strict UTF-8, UTF-16 without BOM, then single-byte guesses: Windows-1252,
 * Windows-1250 (Polish) or Windows-1254 (Turkish) for Latin text, otherwise Windows-1251 or KOI8-R.
 */
object TextDecoding {
    private val CP1251: Charset = Charset.forName("windows-1251")
    private val KOI8R: Charset = Charset.forName("KOI8-R")
    private val CP1252: Charset = Charset.forName("windows-1252")
    private val CP1250: Charset = Charset.forName("windows-1250")
    private val CP1254: Charset = Charset.forName("windows-1254")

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
        if (looksLatin(bytes)) return decodeLatin(bytes)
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
     * A lone byte can mean either "è" or "и". In that case prefer Latin for ordinary prose ("Tom è felice"),
     * but keep Cyrillic between names ("iPhone и Android"). These cases cannot be distinguished with certainty.
     */
    private fun looksLatin(bytes: ByteArray): Boolean {
        var mixed = 0
        var highOnly = 0
        var oneLetter = 0
        var asciiOnly = 0
        var hasLowercaseWord = false
        var hasAscii = false
        var hasUppercase = false
        var highLetters = 0
        for (i in 0..bytes.size) {
            val b = if (i < bytes.size) bytes[i].toInt() and 0xFF else ' '.code
            when {
                // Quotes and dashes below 0xC0 must not turn «Reels» into a mixed word.
                // Include Ё/ё in Windows-1251 and KOI8-R.
                b >= 0xC0 || b == 0xA8 || b == 0xB8 || b == 0xA3 || b == 0xB3 -> highLetters++
                b in 'a'.code..'z'.code -> hasAscii = true
                b in 'A'.code..'Z'.code -> {
                    hasAscii = true
                    hasUppercase = true
                }
                else -> {
                    when {
                        highLetters > 0 && hasAscii -> mixed++
                        highLetters > 1 -> highOnly++
                        highLetters == 1 -> oneLetter++
                        hasAscii -> {
                            asciiOnly++
                            if (!hasUppercase) hasLowercaseWord = true
                        }
                    }
                    hasUppercase = false
                    hasAscii = false
                    highLetters = 0
                }
            }
        }
        if (mixed > 0 || highOnly > 0) return mixed > highOnly
        if (oneLetter == 0) return asciiOnly > 0
        return hasLowercaseWord && asciiOnly >= 2 * oneLetter
    }

    /**
     * Windows-1252 unless the text is clearly Polish or Turkish. The Polish "ł" and "ą" are "³" and "¹" in Windows-1252,
     * which can also occur in formulas. Turkish "ı", "ş", "ğ" and "İ" share bytes with Icelandic letters.
     * In particular Icelandic thorn normally starts a word, while Turkish ş also occurs inside words.
     */
    private fun decodeLatin(bytes: ByteArray): String {
        val polish = String(bytes, CP1250)
        val insideWords = (1 until polish.length - 1).count {
            polish[it] in "łą" && polish[it - 1].isLetter() && polish[it + 1].isLetter() &&
                (polish.getOrNull(it - 2)?.isLetter() == true || polish.getOrNull(it + 2)?.isLetter() == true)
        }
        if (insideWords > foreignLetters(polish, "ąćęłńóśźżĄĆĘŁŃÓŚŹŻ")) return polish

        val turkish = String(bytes, CP1254)
        val dotlessI = turkish.count { it == 'ı' }
        val softG = turkish.count { it == 'ğ' }
        val otherMarks = turkish.count { it in "şŞİĞ" }
        val internalS = turkish.indices.any { it > 0 && turkish[it] in "şŞ" && turkish[it - 1].isLetter() }
        // A lone word-initial thorn plus ý ("Þetta er nýtt") is not evidence of Turkish.
        val likelyTurkish = internalS || (softG > 0 && (dotlessI > 0 || "ğm" in turkish) &&
            turkish.none { it in "şŞ" }) || (dotlessI > 0 && 'İ' in turkish)
        if (likelyTurkish &&
            dotlessI + softG + otherMarks > 4 * foreignLetters(turkish, "çğıöşüâîûÇĞİÖŞÜÂÎÛ")
        ) return turkish

        return String(bytes, CP1252)
    }

    /** Non-ASCII letters that are not in [alphabet]. */
    private fun foreignLetters(s: String, alphabet: String): Int =
        s.count { it.code >= 0x80 && it.isLetter() && it !in alphabet }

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
