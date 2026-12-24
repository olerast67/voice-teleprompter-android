package com.olerast.suflyor

import com.olerast.suflyor.doc.Paragraph
import com.olerast.suflyor.doc.ScriptDocument
import com.olerast.suflyor.script.ScriptLayout
import com.olerast.suflyor.script.ScriptModel
import com.olerast.suflyor.script.SpeechLang
import com.olerast.suflyor.script.Token
import com.olerast.suflyor.track.ScriptTracker
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import java.util.Random
import kotlin.math.abs

/** Words of the recognizer's output for one spoken token (its script text is [surface]); draws one number from the random. */
typealias Hearing = (rnd: Random, token: Token, surface: String) -> List<String>

/** Spoken-word counts for transitions that landed on track within the window, plus how many missed it. */
data class CatchUpStats(val words: List<Int>, val missed: Int) {
    val total: Int get() = words.size + missed
    val mean: Double get() = if (words.isEmpty()) Double.NaN else words.average()

    fun format(): String = when {
        total == 0 -> "-"
        words.isEmpty() -> "- ($missed/$total missed)"
        else -> String.format(Locale.US, "%.2f (%d/%d missed)", mean, missed, total)
    }
}

/**
 * Summary of the 200 simulated reading sessions in [TrackerSimulation.measure].
 * A position counts as on track when it is within one spoken word of the reader (`abs(position - expected) <= 1`).
 */
data class SessionMetrics(
    val offTrack: Int,
    val segments: Int,
    val skipCatchUp: CatchUpStats,
    val returnCatchUp: CatchUpStats,
    /** Spoken words across following segments of the same session after an off-track segment end until back on track. */
    val recovery: CatchUpStats,
    /** Off-track runs that began on a session's last segment, leaving no following words to measure recovery. */
    val offTrackAtSessionEnd: Int,
    /** Updates where the tracker was on track, moved, and landed more than one spoken word away. */
    val wrongJumps: Int,
) {
    fun formatOffTrack(): String {
        val pct = if (segments == 0) 0.0 else offTrack * 100.0 / segments
        return String.format(Locale.US, "%d/%d (%.2f%%)", offTrack, segments, pct)
    }

    fun formatRecovery(): String {
        val base = recovery.format()
        return if (offTrackAtSessionEnd == 0) base else "$base, $offTrackAtSessionEnd at end"
    }
}

/**
 * Simulated reading sessions, the same for every language: the seeds and the segment logic of the Russian
 * ScriptTrackerTest.randomSessionsStayOnTrack and wordsNeededToFindANeighbouringLine.
 */
class TrackerSimulation(val lang: SpeechLang, lines: List<String>, private val offTalk: List<String>) {
    val model: ScriptModel =
        ScriptLayout.build(ScriptDocument("t", "test", lines.map { Paragraph(it) }), phraseMode = true, lang = lang)

    private fun read(t: ScriptTracker, said: List<String>, history: MutableList<String>) {
        for (w in said) {
            history += lang.words(w)
            t.onHypothesis(history.takeLast(16))
        }
    }

    private enum class Move { CONTINUE, SKIP, RETURN, OFF_TALK }

    /**
     * 200 sessions of 6 segments each: keep reading, skip ahead, go back, or talk off script; after every 8-word
     * segment the tracker is checked against the reader's position, and catch-up and recovery distances are recorded
     * in spoken script words.
     */
    fun measure(hear: Hearing): SessionMetrics {
        val spoken = model.tokens.filter { it.spoken }
        val rnd = Random(42)
        var off = 0
        var checks = 0
        val len = 8
        val skipWords = mutableListOf<Int>()
        var skipMissed = 0
        val returnWords = mutableListOf<Int>()
        var returnMissed = 0
        val recoveryWordsList = mutableListOf<Int>()
        var recoveryMissed = 0
        var offAtSessionEnd = 0
        var wrongJumps = 0
        repeat(200) {
            val t = ScriptTracker(model.tokens, lang)
            val history = mutableListOf<String>()
            var truePos = 0
            var recovering = false
            var recoveryWords = 0
            repeat(6) {
                val r = rnd.nextInt(100)
                val prevPos = truePos
                val move = when {
                    r < 55 -> Move.CONTINUE
                    r < 72 -> {
                        truePos += 5 + rnd.nextInt(36)
                        Move.SKIP
                    }
                    r < 90 -> {
                        truePos -= 3 + rnd.nextInt(28)
                        Move.RETURN
                    }
                    else -> {
                        val before = t.position
                        val wasOnTrack = abs(before - truePos) <= 1
                        read(t, offTalk, history)
                        if (wasOnTrack && t.position != before && abs(t.position - truePos) > 1) wrongJumps++
                        Move.OFF_TALK
                    }
                }
                truePos = truePos.coerceIn(0, spoken.size - len)
                // Ignore jumps erased by clamping to the script bounds so no-op segments do not skew catch-up averages.
                val effectiveMove = when {
                    move == Move.SKIP && truePos <= prevPos -> Move.CONTINUE
                    move == Move.RETURN && truePos >= prevPos -> Move.CONTINUE
                    else -> move
                }
                // Draw noise for the whole segment upfront so RNG consumption matches the original flatMap loop.
                val heardPerToken = spoken.subList(truePos, truePos + len).map { tok ->
                    hear(rnd, tok, model.displayText.substring(tok.start, tok.end))
                }
                val needCatchUp = (effectiveMove == Move.SKIP || effectiveMove == Move.RETURN) && abs(t.position - truePos) > 1
                var caughtAt = -1
                for (k in 0 until len) {
                    val expected = truePos + k + 1
                    val before = t.position
                    val wasOnTrack = abs(before - (truePos + k)) <= 1
                    read(t, heardPerToken[k], history)
                    val onTrack = abs(t.position - expected) <= 1
                    if (wasOnTrack && t.position != before && !onTrack) wrongJumps++
                    if (needCatchUp && caughtAt < 0 && onTrack) caughtAt = k + 1
                    if (recovering) {
                        recoveryWords++
                        if (onTrack) {
                            recoveryWordsList += recoveryWords
                            recovering = false
                        }
                    }
                }
                if (needCatchUp) {
                    if (effectiveMove == Move.SKIP) {
                        if (caughtAt > 0) skipWords += caughtAt else skipMissed++
                    } else {
                        if (caughtAt > 0) returnWords += caughtAt else returnMissed++
                    }
                }
                truePos += len
                checks++
                if (abs(t.position - truePos) > 1) {
                    off++
                    if (!recovering) {
                        recovering = true
                        recoveryWords = 0
                    }
                }
            }
            if (recovering) {
                if (recoveryWords > 0) recoveryMissed++ else offAtSessionEnd++
            }
        }
        return SessionMetrics(
            offTrack = off,
            segments = checks,
            skipCatchUp = CatchUpStats(skipWords, skipMissed),
            returnCatchUp = CatchUpStats(returnWords, returnMissed),
            recovery = CatchUpStats(recoveryWordsList, recoveryMissed),
            offTrackAtSessionEnd = offAtSessionEnd,
            wrongJumps = wrongJumps,
        )
    }

    /**
     * 200 sessions of 6 segments each: keep reading, skip ahead, go back, or talk off script; after every 8-word
     * segment the tracker must be where the reader is. Returns (segments off track, segments).
     */
    fun offTrack(hear: Hearing): Pair<Int, Int> = measure(hear).let { it.offTrack to it.segments }

    /**
     * Reader is mid-line and starts a line up to two lines above or below; counts words until the tracker is there.
     * Returns the words needed per attempt, 99 when not found within 6 words.
     */
    fun neighbouringLine(): List<Int> {
        val words = model.tokens.filter { it.spoken }.map { it.norm }
        val anchors = model.tokens.filter { it.spoken }.map { it.anchor }
        val lineStarts = anchors.indices.filter { anchors[it] }
        val rnd = Random(7)
        val needed = mutableListOf<Int>()
        repeat(300) {
            val t = ScriptTracker(model.tokens, lang)
            val history = mutableListOf<String>()
            val from = 6 + rnd.nextInt(words.size - 20)
            for (w in words.take(from)) {
                history += w
                t.onHypothesis(history.takeLast(16))
            }
            val here = lineStarts.indexOfLast { it <= from }
            val targetLine = (here + listOf(-2, -1, 1, 2)[rnd.nextInt(4)]).coerceIn(0, lineStarts.size - 1)
            val target = lineStarts[targetLine]
            if (kotlin.math.abs(target - from) <= 3 || target + 6 > words.size) return@repeat
            var n = 0
            for (k in 0 until 6) {
                history += words[target + k]
                t.onHypothesis(history.takeLast(16))
                n = k + 1
                if (t.position == target + k + 1) break
            }
            needed += if (t.position == target + n) n else 99
        }
        return needed
    }

    companion object {
        val RU_SCRIPT = """
            Привет! Сегодня я расскажу, как выбрать первый дрон для съёмки путешествий и не переплатить.
            Главное правило простое: сначала решите, что именно вы хотите снимать, а уже потом смотрите на камеру.
            Если вы снимаете пейзажи, важнее стабилизация и время полёта. Если спорт, нужна скорость и хороший трекинг.
            [Показать три модели] Теперь сравним три модели, которые чаще всего покупают новички.
            Первая модель лёгкая и складная, её можно взять в ручную кладь и не регистрировать.
            Вторая модель тяжелее, зато камера у неё снимает в десять бит и лучше вытягивает закаты.
            Третья модель самая дорогая, но у неё есть датчики препятствий со всех сторон.
            Если вы только начинаете, берите первую модель и потратьте сэкономленное на запасные аккумуляторы.
            И напоследок: перед полётом всегда проверяйте правила съёмки в стране, куда едете.
        """.trimIndent().lines()

        /** The Russian script in English, with contractions (straight and curly), a hyphenated word and a stage direction. */
        val EN_SCRIPT = """
            Hi! Today I'll show you how to pick your first drone for travel videos without overpaying.
            The main rule is simple: first decide what exactly you want to film, and only then look at the camera.
            If you shoot landscapes, stabilization and flight time matter more. If it's sports, you need speed and good tracking.
            [Show three models] Now let’s compare three models that beginners buy most often.
            The first model is light and foldable, you can take it in your carry-on and you don’t have to register it.
            The second model is heavier, but its camera shoots ten-bit video and handles sunsets much better.
            The third model is the most expensive one, but it has obstacle sensors on every side.
            If you're just starting out, get the first model and spend the money you saved on spare batteries.
            And finally: before every flight, always check the drone rules in the country you're going to.
        """.trimIndent().lines()

        /** The same with numbers written in digits, which the recognizer says as words ([SPELL]). */
        val EN_SCRIPT_DIGITS = EN_SCRIPT.map {
            it.replace("ten-bit", "10-bit")
                .replace("The third model is the most expensive one,", "The third model came out in 2024 and costs 1,299 dollars,")
        }
        val SPELL = mapOf("10" to "TEN", "2024" to "TWENTY TWENTY FOUR", "1" to "ONE THOUSAND", "299" to "TWO HUNDRED NINETY NINE")

        val EN_OFF_TALK = listOf("SO", "WAIT", "A", "SECOND")

        /** What an English recognizer prints for a word: UPPER CASE with straight apostrophes. */
        fun asrForm(surface: String): String = surface.uppercase().replace('’', '\'')

        /** A wrong English ending: -S, -ED or -ING lost, or an -S added. */
        fun wrongForm(w: String): String = when {
            w.endsWith("S") && !w.endsWith("SS") -> w.dropLast(1)
            w.endsWith("ED") -> w.dropLast(2)
            w.endsWith("ING") -> w.dropLast(3)
            else -> w + "S"
        }

        /** English recognizer noise: 12% of words lost, 15% of words longer than 4 letters with a wrong ending. */
        val EN_NOISE: Hearing = { rnd, _, surface ->
            val x = rnd.nextInt(100)
            val w = asrForm(surface)
            when {
                x < 12 -> emptyList()
                x < 27 && surface.length > 4 -> listOf(wrongForm(w))
                else -> listOf(w)
            }
        }

        val AR_SCRIPT = """
            أهلاً بيكم يا جماعة! النهارده هنتكلم عن إزاي تختار أول درون لتصوير السفر والرحلات من غير ما تدفع فلوس كتير.
            القاعدة الأساسية بسيطة جداً: قرر الأول إنت عايز تصور إيه بالظبط، وبعدين بص على مواصفات الكاميرا.
            لو بتصور مناظر طبيعية، التثبيت ووقت الطيران أهم بكتير. إنما لو رياضة وحركة، يبقى محتاج سرعة وتتبع ممتاز.
            [اعرض التلات موديلات] دلوقتي تعالوا نقارن بين تلات موديلات بيشتريهم المبتدئين دايماً.
            الموديل الأول خفيف وبيطبق، تقدر تاخده معاك في شنطة الطيارة ومش محتاج تسجيل.
            الموديل التاني أتقل شوية، بس الكاميرا بتاعته بتصور عشرة بت وبتطلع ألوان الغروب أحلى بكتير.
            الموديل التالت هو أغلى واحد فيهم، لكن فيه حساسات ضد الصدمات من كل الاتجاهات.
            لو لسه بتبدأ، هات الموديل الأول ووفر باقي الفلوس عشان تشتري بطاريات إضافية.
            وفي الآخر: قبل ما تطير في أي بلد، راجع دايماً قوانين التصوير هناك عشان متعملش لنفسك مشكلة.
        """.trimIndent().lines()

        val HI_SCRIPT = """
            नमस्ते दोस्तों! आज मैं आपको बताऊंगा कि यात्रा की शूटिंग के लिए अपना पहला ड्रोन कैसे चुनें और ज़्यादा पैसे खर्च न करें।
            मुख्य नियम बहुत आसान है: पहले तय कीजिए कि आप क्या फिल्माना चाहते हैं, और उसके बाद ही कैमरे की तरफ देखिए।
            अगर आप पहाड़ और झीलें फिल्माते हैं, तो स्थिरता और उड़ान का समय ज़्यादा ज़रूरी है। अगर खेल, तो तेज़ रफ़्तार और अच्छी ट्रैकिंग चाहिए।
            [तीन मॉडल दिखाएं] अब तीन मॉडल की तुलना करते हैं, जिन्हें नए लोग सबसे अक्सर खरीदते हैं।
            पहला मॉडल हल्का है और मुड़ जाता है, इसे हाथ के सामान में ले जा सकते हैं और पंजीकरण की ज़रूरत नहीं पड़ती।
            दूसरा मॉडल भारी है, लेकिन उसका कैमरा दस बिट में रिकॉर्ड करता है और सूर्यास्त के रंग बेहतर संभालता है।
            तीसरा मॉडल सबसे महंगा है, मगर उसमें हर दिशा से रुकावट पहचानने वाले सेंसर लगे हैं।
            अगर आप अभी शुरुआत कर रहे हैं, तो पहला मॉडल लीजिए और बचे हुए पैसों से अतिरिक्त बैटरियां खरीदिए।
            और आखिर में: उड़ान भरने से पहले हमेशा उस देश के शूटिंग के नियम जांचिए, जहां आप जा रहे हैं।
        """.trimIndent().lines()
        val HI_OFF_TALK = listOf("एक", "मिनट", "रुकिए")

        // 12% of words lost, 15% of the longer ones with a wrong last sign.
        val HI_NOISE: Hearing = { rnd, token, _ ->
            val x = rnd.nextInt(100)
            val w = token.norm
            when {
                x < 12 -> emptyList()
                x < 27 && w.length > 4 -> listOf(w.dropLast(1) + "े")
                else -> listOf(w)
            }
        }

        val RU_OFF_TALK = listOf("так", "сейчас", "секунду")

        // Every word has a 12% chance to be lost and a 15% chance to get a wrong ending.
        val RU_NOISE: Hearing = { rnd, token, _ ->
            val x = rnd.nextInt(100)
            val w = token.norm
            when {
                x < 12 -> emptyList()
                x < 27 && w.length > 4 -> listOf(w.dropLast(1) + "ы")
                else -> listOf(w)
            }
        }

        val EN_CLEAN: Hearing = { rnd, _, surface ->
            rnd.nextInt(100)
            listOf(asrForm(surface))
        }

        private val EN_EXPAND = mapOf(
            "DON'T" to "DO NOT",
            "I'LL" to "I WILL",
            "IT'S" to "IT IS",
            "LET'S" to "LET US",
            "YOU'RE" to "YOU ARE",
        )
        private val EN_FUNCTION = listOf("THE", "A", "IN", "AND", "TO", "OF")

        // Function words swapped, contractions expanded, "THE"/"UH" inserted.
        val EN_HARSH_NOISE: Hearing = { rnd, token, surface ->
            var w = asrForm(surface)
            val x = rnd.nextInt(100)
            if (x < 10) {
                emptyList()
            } else {
                if (x < 22 && surface.length > 4) {
                    w = wrongForm(w)
                } else if (x < 27 && token.weight == 0.2f) {
                    w = EN_FUNCTION[rnd.nextInt(EN_FUNCTION.size)]
                }
                val out = EN_EXPAND[w]?.takeIf { rnd.nextInt(2) == 0 }?.split(" ")?.toMutableList() ?: mutableListOf(w)
                if (rnd.nextInt(100) < 4) out += listOf("THE", "UH")[rnd.nextInt(2)]
                out
            }
        }

        // Numbers are never lost to a wrong ending, but may be lost altogether.
        val EN_DIGITS_NOISE: Hearing = { rnd, _, surface ->
            val x = rnd.nextInt(100)
            val w = asrForm(surface)
            val spelled = SPELL[w]
            when {
                x < 12 -> emptyList()
                spelled != null -> spelled.split(" ")
                x < 27 && surface.length > 4 -> listOf(wrongForm(w))
                else -> listOf(w)
            }
        }

        val EN_DIGITS_CLEAN: Hearing = { rnd, _, surface ->
            rnd.nextInt(100)
            val w = asrForm(surface)
            SPELL[w]?.split(" ") ?: listOf(w)
        }

        val AR_OFF_TALK = listOf("ثانيه", "واحده", "معلش")

        // 12% chance a word is dropped, 15% chance a word > 4 letters gets an Arabic suffix/orthographic mutation.
        val AR_NOISE: Hearing = { rnd, token, _ ->
            val x = rnd.nextInt(100)
            val w = token.norm
            when {
                x < 12 -> emptyList()
                x < 27 && w.length > 4 -> listOf(w.dropLast(1) + "ه")
                else -> listOf(w)
            }
        }

        fun formatNeighbour(needed: List<Int>): String =
            CatchUpStats(needed.filter { it < 99 }, needed.count { it == 99 }).format()

        fun formatTable(rows: List<Triple<String, SessionMetrics, List<Int>>>): String = buildString {
            append(
                "| Suite | Off-track segments | Skip catch-up (words) | Return catch-up (words) " +
                    "| Recovery after off-track (words) | Wrong jumps | Neighbouring line (words) |\n",
            )
            append("|---|---|---|---|---|---:|---|\n")
            for ((name, m, neighbour) in rows) {
                append("| ")
                append(name).append(" | ")
                append(m.formatOffTrack()).append(" | ")
                append(m.skipCatchUp.format()).append(" | ")
                append(m.returnCatchUp.format()).append(" | ")
                append(m.formatRecovery()).append(" | ")
                append(m.wrongJumps).append(" | ")
                append(formatNeighbour(neighbour)).append(" |\n")
            }
        }
    }
}

/** The same bounds for every language; subclasses supply the language, script and recognizer noise. */
abstract class TrackerStressTest {
    protected abstract val sim: TrackerSimulation
    protected abstract val noise: Hearing
    protected open val maxOffTrackPercent = 3
    protected open val maxNeighbourWords = 2.6

    private val label get() = "${sim.lang} ${javaClass.simpleName}"

    @Test
    fun randomSessionsStayOnTrack() {
        val m = sim.measure(noise)
        println(
            "$label random sessions: off track ${m.formatOffTrack()}, " +
                "skip ${m.skipCatchUp.format()}, return ${m.returnCatchUp.format()}, " +
                "recovery ${m.formatRecovery()}, wrong jumps ${m.wrongJumps}",
        )
        assertTrue("off track after ${m.offTrack} of ${m.segments} segments", m.offTrack <= m.segments * maxOffTrackPercent / 100)
    }

    @Test
    fun wordsNeededToFindANeighbouringLine() {
        val needed = sim.neighbouringLine()
        val avg = needed.filter { it < 99 }.average()
        val lost = needed.count { it == 99 }
        println(
            String.format(
                Locale.US,
                "%s neighbouring line: %.2f words on average, not found within 6 words: %d of %d",
                label,
                avg,
                lost,
                needed.size,
            ),
        )
        assertTrue("average $avg", avg <= maxNeighbourWords)
        assertTrue("lost $lost", lost <= needed.size / 20)
    }
}

class RussianStressTest : TrackerStressTest() {
    override val sim = TrackerSimulation(SpeechLang.RU, TrackerSimulation.RU_SCRIPT, TrackerSimulation.RU_OFF_TALK)
    override val noise = TrackerSimulation.RU_NOISE
}

class EnglishStressTest : TrackerStressTest() {
    override val sim = TrackerSimulation(SpeechLang.EN, TrackerSimulation.EN_SCRIPT, TrackerSimulation.EN_OFF_TALK)
    override val noise = TrackerSimulation.EN_NOISE
    override val maxNeighbourWords = 2.8

    @Test
    fun cleanSessionsStayOnTrack() {
        val m = sim.measure(TrackerSimulation.EN_CLEAN)
        println(
            "EN clean random sessions: off track ${m.formatOffTrack()}, " +
                "skip ${m.skipCatchUp.format()}, return ${m.returnCatchUp.format()}, " +
                "recovery ${m.formatRecovery()}, wrong jumps ${m.wrongJumps}",
        )
        assertTrue("off track after ${m.offTrack} of ${m.segments} segments", m.offTrack == 0)
    }

    @Test
    fun harshNoiseReport() {
        // Mostly reported: about 5.5% of segments end off track in every tracker variant tried, and most of that is
        // lag after jumps (the jump policy, not the language). The bound only catches a collapse.
        val m = sim.measure(TrackerSimulation.EN_HARSH_NOISE)
        println(
            "EN harsh noise: off track ${m.formatOffTrack()}, " +
                "skip ${m.skipCatchUp.format()}, return ${m.returnCatchUp.format()}, " +
                "recovery ${m.formatRecovery()}, wrong jumps ${m.wrongJumps}",
        )
        assertTrue("off track after ${m.offTrack} of ${m.segments} segments", m.offTrack <= m.segments / 10)
    }
}

/** English script with numbers in digits; the recognizer says them as number words. */
class EnglishDigitsStressTest : TrackerStressTest() {
    override val sim = TrackerSimulation(SpeechLang.EN, TrackerSimulation.EN_SCRIPT_DIGITS, TrackerSimulation.EN_OFF_TALK)
    override val maxNeighbourWords = 2.8
    override val noise = TrackerSimulation.EN_DIGITS_NOISE

    @Test
    fun cleanSessionsStayOnTrack() {
        val m = sim.measure(TrackerSimulation.EN_DIGITS_CLEAN)
        println(
            "EN digits clean random sessions: off track ${m.formatOffTrack()}, " +
                "skip ${m.skipCatchUp.format()}, return ${m.returnCatchUp.format()}, " +
                "recovery ${m.formatRecovery()}, wrong jumps ${m.wrongJumps}",
        )
        assertTrue("off track after ${m.offTrack} of ${m.segments} segments", m.offTrack <= m.segments / 100)
    }
}

class EgyptianArabicStressTest : TrackerStressTest() {
    override val sim = TrackerSimulation(SpeechLang.AR, TrackerSimulation.AR_SCRIPT, TrackerSimulation.AR_OFF_TALK)
    override val maxNeighbourWords = 2.8
    override val noise = TrackerSimulation.AR_NOISE
}

class HindiStressTest : TrackerStressTest() {
    override val sim = TrackerSimulation(SpeechLang.HI, TrackerSimulation.HI_SCRIPT, TrackerSimulation.HI_OFF_TALK)
    override val maxNeighbourWords = 2.8
    override val noise = TrackerSimulation.HI_NOISE
}

/** Prints one combined Markdown table for every stress suite and saves it to app/build/reports/tracker-metrics.md. */
class TrackerMetricsReportTest {
    @Test
    fun writesMetricsTable() {
        val ru = TrackerSimulation(SpeechLang.RU, TrackerSimulation.RU_SCRIPT, TrackerSimulation.RU_OFF_TALK)
        val en = TrackerSimulation(SpeechLang.EN, TrackerSimulation.EN_SCRIPT, TrackerSimulation.EN_OFF_TALK)
        val enDigits = TrackerSimulation(SpeechLang.EN, TrackerSimulation.EN_SCRIPT_DIGITS, TrackerSimulation.EN_OFF_TALK)
        val ar = TrackerSimulation(SpeechLang.AR, TrackerSimulation.AR_SCRIPT, TrackerSimulation.AR_OFF_TALK)
        val enNeighbour = en.neighbouringLine()
        val enDigitsNeighbour = enDigits.neighbouringLine()
        val rows = listOf(
            Triple("RU (noise)", ru.measure(TrackerSimulation.RU_NOISE), ru.neighbouringLine()),
            Triple("EN (noise)", en.measure(TrackerSimulation.EN_NOISE), enNeighbour),
            Triple("EN (clean)", en.measure(TrackerSimulation.EN_CLEAN), enNeighbour),
            Triple("EN (harsh noise)", en.measure(TrackerSimulation.EN_HARSH_NOISE), enNeighbour),
            Triple("EN digits (noise)", enDigits.measure(TrackerSimulation.EN_DIGITS_NOISE), enDigitsNeighbour),
            Triple("EN digits (clean)", enDigits.measure(TrackerSimulation.EN_DIGITS_CLEAN), enDigitsNeighbour),
            Triple("AR Egyptian (noise)", ar.measure(TrackerSimulation.AR_NOISE), ar.neighbouringLine()),
        )
        val table = TrackerSimulation.formatTable(rows)
        println(table)
        val out = File("build/reports/tracker-metrics.md")
        out.absoluteFile.parentFile?.mkdirs()
        out.writeText("# Tracker simulation metrics\n\n$table", Charsets.UTF_8)
    }
}
