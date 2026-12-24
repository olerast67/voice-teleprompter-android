package com.olerast.suflyor.script

import java.text.Normalizer
import java.util.Locale

/**
 * Word rules for Hindi. Unlike [WordNorm], vowel signs stay: in Devanagari they are combining marks, and "की", "के",
 * "को" differ only in them. The same word is often written in several ways ("हिंदी"/"हिन्दी", "गए"/"गये", with or
 * without the nukta dot), which [fold] evens out. English words are common in Hindi scripts, and the model prints
 * them in either alphabet, so Latin is not foreign here, it only proves less.
 */
object HindiNorm : PackRules {
    /** Letters, digits and signs, with the invisible joiners some keyboards put inside a word. */
    override val wordRegex: Regex = Regex("[\\p{L}\\p{N}\\p{M}\u200C\u200D]+")

    private fun set(words: String) = words.trim().split(Regex("\\s+")).map(::normalizeWord).toSet()

    private val stop: Set<String> = set(
        """
        का की के को से में पर ने तो ही भी और या कि है हैं था थी थे हो हूं हूँ यह ये वह वे इस उस इन उन एक जो सो न नहीं
        मैं हम तुम आप मेरा मेरी मेरे हमारा आपका आपकी आपके अपना अपनी अपने उसका उसकी उसके इसका इसकी इसके क्या कर
        कुछ अब जब तब तक साथ लिए गया गई गए रहा रही रहे
        the a an and or of to in on is it
        """,
    )

    override val fillers: Set<String> = set("अं अम्म उम्म हम्म आं uh um hmm")

    /** "मतलब", "तो", "अच्छा" fill pauses, but are words of a script too. */
    override val softFillers: Set<String> = set("मतलब अच्छा यानी तो हां हाँ ना")

    override val conjunctions: Set<String> = set("और या लेकिन मगर पर कि क्योंकि इसलिए अगर तो जब जो जहां जैसे ताकि फिर")

    private val numberWords: Set<String> = set(
        """
        शून्य एक दो तीन चार पांच पाँच छह छः सात आठ नौ दस ग्यारह बारह तेरह चौदह पंद्रह सोलह सत्रह अठारह उन्नीस बीस
        पच्चीस तीस चालीस पचास साठ सत्तर अस्सी नब्बे सौ हजार हज़ार लाख करोड़ प्रतिशत
        """,
    )

    private val abbreviations: Set<String> = setOf("डॉ", "श्री", "प्रो", "कु", "dr", "mr", "mrs", "vs", "etc")

    override fun normalizeWord(raw: String): String {
        val s = Normalizer.normalize(raw, Normalizer.Form.NFC).lowercase(Locale.ROOT)
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when {
                ch in '\u0966'..'\u096F' -> sb.append('0' + (ch - '\u0966'))
                ch.isLetterOrDigit() || isMark(ch) -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /** Devanagari vowel signs, virama, anusvara, visarga; the nukta is kept too and dropped in [fold]. */
    private fun isMark(ch: Char): Boolean = ch in '\u0900'..'\u0903' || ch in '\u093A'..'\u094F' || ch in '\u0955'..'\u0957'

    override fun words(text: String): List<String> =
        wordRegex.findAll(text).map { normalizeWord(it.value) }.filter { it.isNotEmpty() }.toList()

    override fun isForeign(raw: String): Boolean {
        var letters = false
        for (ch in raw) {
            if (!ch.isLetter()) continue
            letters = true
            val script = Character.UnicodeScript.of(ch.code)
            if (script == Character.UnicodeScript.DEVANAGARI || script == Character.UnicodeScript.LATIN) return false
        }
        return letters
    }

    override fun weight(norm: String, foreign: Boolean): Float = when {
        foreign || norm.isEmpty() || norm[0].isDigit() -> 0f
        norm in stop -> 0.2f
        // The model may print "camera" as "कैमरा": such a word can't be compared, so missing it costs less.
        norm[0] in 'a'..'z' -> 0.5f
        letters(norm) <= 1 -> 0.3f
        letters(norm) == 2 -> 0.7f
        else -> 1f
    }

    private fun letters(word: String): Int = word.count { it.isLetter() }

    /** One spelling for words written in several ways, letter for letter as they sound close. */
    internal fun fold(word: String): String {
        // NFD parts "ज़" into "ज" and the nukta.
        val s = Normalizer.normalize(word, Normalizer.Form.NFD)
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            when {
                ch == '\u093C' -> Unit
                // A nasal consonant joined to the next one is also written as a dot: "हिन्दी" -> "हिंदी".
                ch in "ङञणनम" && i + 2 < s.length && s[i + 1] == VIRAMA && s[i + 2] !in "यरलवहनम" -> {
                    sb.append(ANUSVARA)
                    i++
                }
                ch == '\u0901' -> sb.append(ANUSVARA)
                ch == '\u0940' -> sb.append('\u093F')
                ch == '\u0942' -> sb.append('\u0941')
                ch == '\u0949' -> sb.append('\u093E')
                ch == 'ई' -> sb.append('इ')
                ch == 'ऊ' -> sb.append('उ')
                ch == 'ष' -> sb.append('श')
                // "गये", "गयी" and "गए", "गई".
                ch == 'य' && i > 0 && i + 1 < s.length && s[i + 1] == '\u0947' -> {
                    sb.append('ए')
                    i++
                }
                ch == 'य' && i > 0 && i + 1 < s.length && s[i + 1] == '\u0940' -> {
                    sb.append('इ')
                    i++
                }
                else -> sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    override fun similarity(a: String, b: String): Float {
        if (a == b) return 1f
        if (a.isEmpty() || b.isEmpty()) return 0f
        val fa = fold(a)
        val fb = fold(b)
        if (fa == fb) return 0.95f
        val minLen = minOf(fa.length, fb.length)
        val maxLen = maxOf(fa.length, fb.length)
        if (maxLen <= 2) return 0f
        // Forms of one word differ in the last sign: "लड़का"/"लड़के", "करता"/"करती".
        val shared = fa.commonPrefixWith(fb).length
        if (minLen >= 4 && shared >= 3 && shared >= maxLen - 1) return 0.85f
        return 1f - TextNorm.levenshtein(fa, fb).toFloat() / maxLen
    }

    /** Four letters or signs keep the root and drop most endings. */
    override fun stem(word: String): String = fold(word).let { if (it.length > 4) it.substring(0, 4) else it }

    override fun canBePrefix(partial: String): Boolean = partial !in stop

    override fun prepareHypothesis(hyp: List<String>, vocab: Set<String>, scriptHasDigits: Boolean): List<String> {
        val out = ArrayList<String>(hyp.size)
        var i = 0
        while (i < hyp.size) {
            // "उन पर" heard for the script's "उनपर".
            if (hyp[i] !in vocab && i + 1 < hyp.size) {
                val joined = hyp[i] + hyp[i + 1]
                if (joined.length >= 4 && joined in vocab) {
                    out += joined
                    i += 2
                    continue
                }
            }
            val h = hyp[i++]
            if (scriptHasDigits && (h.firstOrNull()?.isDigit() == true || (h in numberWords && h !in vocab))) continue
            out += h
        }
        return out
    }

    override fun isAbbreviation(word: String): Boolean =
        word.trim { !it.isLetterOrDigit() && !isMark(it) }.lowercase(Locale.ROOT) in abbreviations

    private const val VIRAMA = '\u094D'
    private const val ANUSVARA = '\u0902'
}
