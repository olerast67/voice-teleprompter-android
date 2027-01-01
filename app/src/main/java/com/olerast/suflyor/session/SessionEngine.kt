package com.olerast.suflyor.session

import android.content.Context
import com.olerast.suflyor.App
import com.olerast.suflyor.R
import com.olerast.suflyor.overlay.PrompterAccessibilityService
import com.olerast.suflyor.script.ScriptModel
import com.olerast.suflyor.script.SpeechLang
import com.olerast.suflyor.script.biasWords
import com.olerast.suflyor.speech.AsrEngine
import com.olerast.suflyor.speech.AsrUpdate
import com.olerast.suflyor.speech.AudioCapture
import com.olerast.suflyor.speech.CaptureError
import com.olerast.suflyor.speech.MicRouter
import com.olerast.suflyor.track.ScriptTracker
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

/** What went wrong with listening. toString() is the English journal text. */
sealed interface SessionError {
    /** The recognizer didn't load: the session still runs, without voice following. */
    data class AsrLoadFailed(val detail: String) : SessionError {
        override fun toString() = "Recognizer didn't load: $detail"
    }

    /** The script's language needs a speech pack that isn't installed: no voice following until it is. */
    data class PackMissing(val lang: SpeechLang) : SessionError {
        override fun toString() = "Speech pack ${lang.code} is not installed"
    }

    data class Capture(val error: CaptureError) : SessionError {
        override fun toString() = error.toString()
    }

    /** What the user sees (the window's diagnostics line). */
    fun message(context: Context): String = when (this) {
        is AsrLoadFailed -> context.getString(R.string.session_error_asr_failed, detail)
        is PackMissing -> context.getString(R.string.session_error_pack_missing, lang.label)
        is Capture -> error.message(context)
    }
}

/** Microphone -> recognizer -> tracker pipeline plus diagnostics. One session at a time, in-app or over other apps. */
class SessionEngine internal constructor(
    private val platform: SessionPlatform,
    recognizer: AsrEngine? = null,
) : AudioCapture.Listener {
    constructor(app: App) : this(AndroidSessionPlatform(app))

    enum class Mode { IDLE, IN_APP, OVERLAY }

    /**
     * VOICE follows the recognized words; AUTO scrolls at a fixed speed; SOUND scrolls at that speed only while
     * somebody is talking (for scripts in a language without a speech model, or a noisy place).
     */
    enum class Scroll(val icon: Int) {
        VOICE(R.drawable.ic_mic),
        AUTO(R.drawable.ic_speed),
        SOUND(R.drawable.ic_sound);

        /** The mode button steps through the modes in this order. */
        fun next(): Scroll = entries[(ordinal + 1) % entries.size]
    }

    data class State(
        val mode: Mode = Mode.IDLE,
        val starting: Boolean = false,
        val listening: Boolean = false,
        val paused: Boolean = false,
        val scroll: Scroll = Scroll.VOICE,
        /** True while voice mode falls back to timed scrolling because the microphone gives only silence. */
        val autoFallback: Boolean = false,
        /** The microphone stopped for good this session: the timer moves the text; the chosen mode stays as it was. */
        val micFailed: Boolean = false,
        val levelDb: Float = -120f,
        val silencedBySystem: Boolean? = null,
        val digitalSilence: Boolean = false,
        val partial: String = "",
        val lastFinal: String = "",
        val nextToken: Int = 0,
        val manualMove: Boolean = false,
        val actualToken: Int = 0,
        val matchStart: Int = -1,
        val position: Int = 0,
        val total: Int = 0,
        val recordings: List<RecordingMonitor.Rec> = emptyList(),
        val foregroundApp: String? = null,
        val error: SessionError? = null,
        /** Seconds left in the 3-2-1 before timed scrolling starts; 0 when there is none. */
        val countdown: Int = 0,
        /** The session runs but the recognizer for a new script language is still loading: nothing is heard yet. */
        val loadingModel: Boolean = false,
    )

    private val listeners = CopyOnWriteArrayList<(State) -> Unit>()

    @Volatile
    var state = State()
        private set

    private val lock = Any()
    private var model: ScriptModel = ScriptModel.EMPTY
    private var tracker = ScriptTracker(emptyList())

    /** Language of [model], readable from the audio thread without the lock. */
    @Volatile
    private var lang = SpeechLang.RU

    @Volatile
    private var asr: AsrEngine? = recognizer
    private val asrLoadLock = Any()
    @Volatile
    private var capture: AudioCapture? = null

    /** Bumped on every manual move / new script: recognizer results from before it are stale and dropped. */
    @Volatile
    private var epoch = 0

    /** Identifies the current start(); a model load finishing for an older start does nothing. */
    private var sessionToken = 0
    private var monitor: RecordingMonitor? = null
    private var micRouter: MicRouter? = null

    private val finalWords = ArrayDeque<String>()
    private var partialWords: List<String> = emptyList()

    /** What the reader sees: the tracker position plus a small lead while speaking; never moves back by itself. */
    private var displayPos = 0
    private var lastSpeechAt = 0L

    // Capture-thread statistics for the periodic journal line.
    private var statFrames = 0
    private var statZeroFrames = 0
    private var statDbSum = 0.0
    private var statDbMax = -120f
    private var statWords = 0
    private var lastSilencedCheck = 0L
    private var zeroSince = 0L

    /** Audio thread: the recognizer got the last chunk (it is skipped while paused, timed or on digital silence). */
    private var feeding = false

    /** Sound mode: slowly adapting background level and when a louder chunk (a voice) was last heard. */
    private var noiseFloorDb = Float.NaN

    @Volatile
    private var lastVoiceAt = 0L

    private var autoCarry = 0.0
    private var lastTick = 0L
    private var lastStatLog = 0L
    private var lastRecordings: List<String> = emptyList()

    fun addListener(l: (State) -> Unit) {
        listeners += l
        l(state)
    }

    fun removeListener(l: (State) -> Unit) {
        listeners -= l
    }

    private fun update(fromEpoch: Int? = null, f: State.() -> State) = platform.dispatch {
        // A manual move can also happen after recognition, while its state update is queued.
        if (fromEpoch != null && fromEpoch != epoch) return@dispatch
        state = state.f()
        listeners.forEach { it(state) }
    }

    // ---- script -------------------------------------------------------------------------------------------------

    fun setScript(m: ScriptModel) {
        var stale: AsrEngine? = null
        synchronized(lock) {
            // Reset first, then bump the epoch: a result decoded before the reset carries the old epoch and is dropped.
            asr?.reset()
            epoch++
            model = m
            lang = m.lang
            tracker = ScriptTracker(m.tokens, m.lang)
            finalWords.clear()
            partialWords = emptyList()
            displayPos = 0
            // A script in the other language needs the other model; the audio thread sees no recognizer meanwhile.
            asr?.takeIf { it.lang != m.lang }?.let {
                stale = it
                asr = null
            }
        }
        val old = stale
        // Also load when a running session has no recognizer at all (an earlier load failed).
        if (old != null || (asr == null && state.mode != Mode.IDLE && !state.starting)) {
            swapRecognizer(old)
        } else {
            asr?.setBiasWords(m.biasWords())
        }
        update { copy(nextToken = tracker.nextTokenIndex(), actualToken = tracker.nextTokenIndex(),
            position = 0, total = tracker.size, partial = "", lastFinal = "", manualMove = false, matchStart = -1) }
    }

    /** Frees the model of the old language first (they are large), then loads the new one if a session needs it. */
    private fun swapRecognizer(old: AsrEngine?) {
        val running = state.mode != Mode.IDLE
        if (running) update { copy(loadingModel = true) }
        Thread({
            if (old != null) {
                old.release()
                platform.logInfo("Recognizer released: ${old.lang.code}")
            }
            if (state.mode != Mode.IDLE) {
                val error = ensureAsr()
                update {
                    // A successful load clears an earlier load failure; a new failure replaces it.
                    val kept = if (this.error is SessionError.AsrLoadFailed || this.error is SessionError.PackMissing) null else this.error
                    copy(loadingModel = false, error = error ?: kept)
                }
            } else if (running) {
                update { copy(loadingModel = false) }
            }
        }, "asr-swap").start()
    }

    fun jumpToToken(tokenIndex: Int) = moveTracker { it.jumpToToken(tokenIndex) }

    fun restart() {
        moveTracker { it.reset(0) }
        if (state.scroll == Scroll.AUTO) startCountdown()
    }

    private var countdownEndsAt = 0L

    /** 3-2-1 before timed scrolling (voice following needs none: it starts when the reader does). */
    private fun startCountdown() {
        val n = platform.countdownSec
        if (n <= 0 || !state.listening) return
        countdownEndsAt = platform.elapsedRealtime() + n * 1000L
        update { copy(countdown = n) }
    }

    /**
     * Moves by display lines. Only lines with spoken words count (headings and [notes] are skipped).
     * Back goes to the start of the current line first, then to the previous line; forward past the last line stays.
     */
    fun stepLine(delta: Int) {
        val target: Int
        synchronized(lock) {
            val tokens = model.tokens
            val text = model.displayText
            val firsts = ArrayList<Int>()
            var lastLineStart = -1
            for ((i, t) in tokens.withIndex()) {
                if (!t.spoken) continue
                val lineStart = text.lastIndexOf('\n', t.start - 1) + 1
                if (lineStart != lastLineStart) {
                    firsts += i
                    lastLineStart = lineStart
                }
            }
            if (firsts.isEmpty()) return
            val cur = tracker.nextTokenIndex()
            val line = firsts.indexOfLast { it <= cur }
            target = when {
                delta < 0 && line < 0 -> firsts[0]
                delta < 0 && firsts[line] < cur -> firsts[line]
                delta < 0 -> firsts[(line + delta).coerceAtLeast(0)]
                line + delta >= firsts.size -> return
                else -> firsts[(line + delta).coerceAtLeast(0)]
            }
            if (target == cur) return
        }
        moveTracker { it.jumpToToken(target) }
    }

    /** Forward: the next section's start. Back: the start of this section (another take), then of the one before it. */
    fun stepSection(delta: Int) {
        val target = synchronized(lock) {
            val sections = model.sections
            if (sections.isEmpty()) return
            val cur = tracker.nextTokenIndex()
            val at = model.sectionAt(cur)
            when {
                delta > 0 -> sections.getOrNull(at + 1) ?: return
                cur > sections[at].first -> sections[at]
                else -> sections[(at - 1).coerceAtLeast(0)]
            }.first
        }
        jumpToSection(target)
    }

    /** [first] is the section's first word; timed scrolling counts down again, like after a restart. */
    fun jumpToSection(first: Int) {
        jumpToToken(first)
        if (state.scroll == Scroll.AUTO) startCountdown()
    }

    private fun moveTracker(action: (ScriptTracker) -> Unit) {
        val pos: Int
        val next: Int
        synchronized(lock) {
            asr?.reset()
            epoch++
            action(tracker)
            finalWords.clear()
            partialWords = emptyList()
            pos = tracker.position
            displayPos = pos
            next = tracker.nextTokenIndex()
        }
        autoCarry = 0.0
        update { copy(position = pos, nextToken = next, actualToken = next, manualMove = true, matchStart = -1) }
    }

    // ---- session ------------------------------------------------------------------------------------------------

    fun start(mode: Mode) {
        if (state.mode != Mode.IDLE) stop()
        platform.remove(unloadIdle)
        update { copy(mode = mode, starting = true, error = null, paused = false, autoFallback = false, micFailed = false) }
        val token = ++sessionToken
        Thread({
            val asrError = ensureAsr()
            // A take started right after a stop: let the old capture release the mic here, off the main thread.
            AudioCapture.awaitPreviousReleased(1500)
            platform.dispatch { if (token == sessionToken && state.mode == mode && state.starting) continueStart(mode, asrError) }
        }, "asr-load").start()
    }

    /**
     * Loads the recognizer for the current script's language; concurrent callers wait for the same load instead of
     * failing. If the script switches language during a load, the loaded model is dropped and the right one loaded.
     */
    private fun ensureAsr(): SessionError? = synchronized(asrLoadLock) { loadAsrLocked() }

    private fun loadAsrLocked(): SessionError? {
        while (true) {
            val want = synchronized(lock) { model.lang }
            asr?.let { current ->
                if (current.lang == want && current.hotwordsSetting == platform.useHotwords) return null
                synchronized(lock) { if (asr === current) asr = null }
                current.release()
            }
            try {
                val t0 = platform.elapsedRealtime()
                val engine = platform.createRecognizer(want)
                // Hints come from the script that is current now: another script may have been opened during the load.
                val installed = synchronized(lock) {
                    (model.lang == want).also {
                        if (it) {
                            engine.setBiasWords(model.biasWords())
                            asr = engine
                        }
                    }
                }
                if (!installed) {
                    engine.release()
                    continue
                }
                val ms = platform.elapsedRealtime() - t0
                platform.logInfo("Recognizer loaded in $ms ms: ${engine.description}")
                return null
            } catch (missing: com.olerast.suflyor.speech.SpeechPackMissing) {
                platform.logInfo("No speech pack for ${missing.lang.code}: voice following is off")
                return SessionError.PackMissing(missing.lang)
            } catch (t: Throwable) {
                platform.logError("Couldn't load the recognizer", t)
                return SessionError.AsrLoadFailed(t.message ?: t.javaClass.simpleName)
            }
        }
    }

    private fun continueStart(mode: Mode, asrError: SessionError?) {
        val source = platform.audioSource
        val sampleRate = platform.sampleRate
        resetStats()
        val router = platform.createMicRouter { capture?.applyDevice() }.also { it.start() }
        micRouter = router
        val cap = AudioCapture(source, sampleRate, this, router::device)
        // Current before it starts: its first chunk arrives about 100 ms later, possibly before start() returns here.
        capture = cap
        val err = cap.start()
        if (err != null) {
            capture = null
            micRouter?.stop()
            micRouter = null
            platform.logError(err.toString())
            update { copy(mode = Mode.IDLE, starting = false, listening = false, error = SessionError.Capture(err)) }
            // The model may have loaded before the microphone refused: free it later like after a normal stop.
            platform.remove(unloadIdle)
            platform.post(unloadIdle, UNLOAD_AFTER_MS)
            return
        }
        monitor = platform.createMonitor({ cap.audioSessionId }, ::onRecordings).also { it.start() }
        val a11y = PrompterAccessibilityService.instance != null
        platform.logInfo(
            "Start: ${if (mode == Mode.OVERLAY) "over other apps" else "in app"}, " +
                "source ${AudioCapture.sourceName(source)}, $sampleRate Hz, " +
                "accessibility ${if (a11y) "ON" else "off"}, " +
                "recognizer: ${asr?.description ?: "none"}",
        )
        update { copy(starting = false, listening = true, error = asrError) }
        lastTick = platform.elapsedRealtime()
        platform.remove(ticker)
        platform.post(ticker)
    }

    fun stop() {
        platform.remove(ticker)
        capture?.stop()
        capture = null
        micRouter?.stop()
        micRouter = null
        monitor?.stop()
        monitor = null
        if (state.mode != Mode.IDLE) platform.logInfo("Session stopped")
        lastRecordings = emptyList()
        // The model stays loaded for a quick next take, then frees its memory: the process lives on with the
        // accessibility service, so it would otherwise hold tens of megabytes forever.
        platform.remove(unloadIdle)
        platform.post(unloadIdle, UNLOAD_AFTER_MS)
        update {
            copy(
                mode = Mode.IDLE, starting = false, listening = false, partial = "", levelDb = -120f,
                silencedBySystem = null, digitalSilence = false, autoFallback = false, micFailed = false, recordings = emptyList(),
                countdown = 0, loadingModel = false, foregroundApp = null,
            )
        }
        countdownEndsAt = 0L
    }

    private val unloadIdle = Runnable { releaseIdleRecognizer("idle") }

    /** Frees the model when no session runs (after a while idle, or when Android is short of memory). */
    fun releaseIdleRecognizer(why: String) {
        if (state.mode != Mode.IDLE || asr == null) return
        Thread({
            synchronized(asrLoadLock) {
                if (state.mode != Mode.IDLE) return@Thread
                val old = synchronized(lock) { asr.also { asr = null } } ?: return@Thread
                old.release()
                platform.logInfo("Recognizer released ($why): ${old.lang.code}")
            }
        }, "asr-release").start()
    }

    /** The "boost script words" setting changed: the model has to be created again to apply it. */
    fun onRecognizerSettingChanged() {
        if (state.mode == Mode.IDLE) {
            releaseIdleRecognizer("setting changed")
            return
        }
        val old = synchronized(lock) { asr.also { asr = null } }
        swapRecognizer(old)
    }

    /** Another microphone was chosen: a running session switches to it at once. */
    fun onMicChanged() {
        micRouter?.update()
    }

    fun togglePause() {
        val paused = !state.paused
        update { copy(paused = paused) }
        platform.logInfo(if (paused) "Paused" else "Resumed")
        if (!paused && state.scroll == Scroll.AUTO) startCountdown()
    }

    fun setScroll(scroll: Scroll) {
        autoCarry = 0.0
        update { copy(scroll = scroll) }
        platform.logInfo(
            when (scroll) {
                Scroll.AUTO -> "Scroll: auto, ${platform.autoScrollWpm} wpm"
                Scroll.SOUND -> "Scroll: while talking, ${platform.autoScrollWpm} wpm"
                Scroll.VOICE -> "Scroll: voice"
            },
        )
        if (scroll == Scroll.AUTO) startCountdown() else {
            countdownEndsAt = 0L
            update { copy(countdown = 0) }
        }
    }

    fun setForegroundApp(pkg: String) {
        if (pkg == state.foregroundApp) return
        if (state.mode != Mode.IDLE) platform.logInfo("On screen: $pkg")
        update { copy(foregroundApp = pkg) }
    }

    // ---- audio thread -------------------------------------------------------------------------------------------

    override fun onAudio(source: AudioCapture, samples: FloatArray, sampleRate: Int, rmsDb: Float, digitalSilence: Boolean) {
        // A late chunk from a stopped capture must not change the state of the session that replaced it.
        if (source !== capture) return
        val now = platform.elapsedRealtime()
        statFrames++
        if (digitalSilence) statZeroFrames++
        statDbSum += rmsDb
        if (rmsDb > statDbMax) statDbMax = rmsDb
        zeroSince = if (digitalSilence) (if (zeroSince == 0L) now else zeroSince) else 0L

        var silenced: Boolean? = state.silencedBySystem
        if (now - lastSilencedCheck > 500) {
            lastSilencedCheck = now
            val s = capture?.isSilencedBySystem
            if (s != null && s != silenced) {
                platform.logInfo(if (s) "Android silenced our mic (another app has priority)" else "Mic hears again")
            }
            silenced = s
        }

        // A talking voice stands out from the room: louder than the background by a margin. The background starts at
        // the first chunk heard, falls a few dB per chunk and rises slowly, so one very quiet chunk doesn't make the
        // room itself count as a voice for seconds.
        if (!digitalSilence) {
            if (noiseFloorDb.isNaN()) noiseFloorDb = rmsDb
            if (rmsDb > noiseFloorDb + VOICE_MARGIN_DB && rmsDb > VOICE_MIN_DB) lastVoiceAt = now
            noiseFloorDb = if (rmsDb < noiseFloorDb) {
                maxOf(rmsDb, noiseFloorDb - FLOOR_FALL_DB)
            } else {
                noiseFloorDb + (rmsDb - noiseFloorDb) * 0.01f
            }
        }

        val longZero = zeroSince != 0L && now - zeroSince > ZERO_FEED_MS
        feedRecognizer(samples, sampleRate, longZero)
        // Voice and sound both depend on hearing: when Android feeds silence, the timer keeps the text moving.
        val needsMic = state.scroll == Scroll.VOICE || state.scroll == Scroll.SOUND
        val fallback = needsMic && (silenced == true || (zeroSince != 0L && now - zeroSince > 2000))
        update { copy(levelDb = rmsDb, digitalSilence = digitalSilence, silencedBySystem = silenced, autoFallback = fallback) }
        // The capture thread owns the statistics window, so it also reports and resets it.
        if (now - lastStatLog >= 5000) {
            lastStatLog = now
            logStats()
        }
    }

    /** Called on the audio thread. Short silent gaps still let the recognizer finish an utterance. */
    internal fun feedRecognizer(samples: FloatArray, sampleRate: Int, longSilence: Boolean) {
        val st = state
        val engine = asr?.takeIf { st.scroll == Scroll.VOICE && !st.paused && !longSilence }
        if (engine != null && !feeding) {
            // Audio from before the pause must not complete a word now.
            runCatching { engine.reset() }
        }
        feeding = engine != null
        if (engine != null) {
            val e = epoch
            val upd = try {
                engine.accept(samples, sampleRate)
            } catch (t: Throwable) {
                platform.logError("Recognition error", t)
                null
            }
            if (upd != null) onAsr(upd, e)
        }
    }

    private fun onAsr(upd: AsrUpdate, fromEpoch: Int) {
        // A result in the old language after a script change is dropped by the epoch check below.
        val words = lang.words(upd.text)
        var moved: ScriptTracker.Update? = null
        val pos: Int
        val next: Int
        val now = platform.elapsedRealtime()
        synchronized(lock) {
            // A manual move or a new script happened while this audio was being recognized: it would undo the move.
            if (fromEpoch != epoch) return
            if (!upd.isFinal) lastSpeechAt = now
            if (upd.isFinal) {
                words.forEach { finalWords.addLast(it) }
                while (finalWords.size > lang.history) finalWords.removeFirst()
                partialWords = emptyList()
            } else {
                partialWords = words
            }
            val before = tracker.position
            if (!state.paused && state.scroll == Scroll.VOICE) {
                moved = tracker.onHypothesis(finalWords.toList() + partialWords)
            }
            pos = tracker.position
            if (pos < before) displayPos = pos
            // The lead hides recognition latency while following the voice; it has no meaning when paused or timed.
            val voice = !state.paused && state.scroll == Scroll.VOICE
            val maxLead = if (voice) platform.leadWords else 0
            val lead = if (voice && now - lastSpeechAt < SPEAKING_MS) maxLead else 0
            displayPos = maxOf(displayPos, minOf(pos + lead, tracker.size)).coerceAtMost(pos + maxLead)
            next = tracker.tokenIndexAt(displayPos)
        }
        moved?.let { u ->
            if (u.moved && u.reason != "follow") {
                platform.logInfo("Tracker: ${u.reason} → word ${u.position}/${tracker.size} (matched ${u.matches}, score ${"%.1f".format(Locale.ROOT, u.score)})")
            }
        }
        if (upd.isFinal && upd.text.isNotBlank()) {
            statWords += words.size
            platform.logInfo("Heard: ${upd.text}")
        }
        update(fromEpoch) {
            copy(
                partial = if (upd.isFinal) "" else upd.text,
                manualMove = false,
                actualToken = moved?.nextToken ?: actualToken,
                matchStart = moved?.takeIf { it.moved }?.matchStart ?: -1,
                lastFinal = if (upd.isFinal && upd.text.isNotBlank()) upd.text else lastFinal,
                position = pos,
                nextToken = next,
            )
        }
    }

    /** The microphone stopped for good (AudioCapture already tried to reopen it): keep the text moving on a timer. */
    override fun onCaptureError(source: AudioCapture, error: CaptureError) {
        // A capture from an earlier session may report late, after a new one has started.
        if (source !== capture) return
        platform.logError("$error; the text moves on the timer")
        update { copy(error = SessionError.Capture(error), micFailed = true, levelDb = -120f) }
    }

    // ---- main thread --------------------------------------------------------------------------------------------

    private fun onRecordings(recs: List<RecordingMonitor.Rec>) {
        val described = recs.map { it.describe() }.sorted()
        if (described != lastRecordings) {
            lastRecordings = described
            platform.logInfo("Audio capture on device: " + if (described.isEmpty()) "none" else described.joinToString(" | "))
        }
        val ours = recs.firstOrNull { it.ours }
        update { copy(recordings = recs, silencedBySystem = ours?.silenced ?: silencedBySystem) }
    }

    private val ticker = object : Runnable {
        override fun run() {
            val now = platform.elapsedRealtime()
            val dt = (now - lastTick) / 1000.0
            lastTick = now
            val st = state
            if (countdownEndsAt > 0L) {
                val left = ((countdownEndsAt - now + 999) / 1000).toInt()
                if (left <= 0) {
                    countdownEndsAt = 0L
                    autoCarry = 0.0
                    update { copy(countdown = 0) }
                } else if (left != st.countdown) {
                    update { copy(countdown = left) }
                }
            }
            val talking = now - lastVoiceAt < SOUND_HOLD_MS
            val timed = st.scroll == Scroll.AUTO || st.autoFallback || st.micFailed || (st.scroll == Scroll.SOUND && talking)
            if (st.listening && !st.paused && countdownEndsAt == 0L && timed) {
                // The speed is in words; Chinese and Korean scripts move by characters.
                autoCarry += platform.autoScrollWpm / 60.0 * dt * lang.unitsPerWord
                if (autoCarry >= 1.0) {
                    val steps = autoCarry.toInt()
                    autoCarry -= steps
                    advance(steps)
                }
            }
            platform.post(this, 100)
        }
    }

    /** Timed scrolling moves the text on by [steps] words. */
    internal fun advance(steps: Int) {
        val pos: Int
        val next: Int
        synchronized(lock) {
            tracker.reset(tracker.position + steps)
            // Heard before the timer took over: once the voice leads again, they would pull the text back to where it was.
            finalWords.clear()
            partialWords = emptyList()
            pos = tracker.position
            displayPos = pos
            next = tracker.nextTokenIndex()
        }
        update { copy(position = pos, nextToken = next, actualToken = next, manualMove = false, matchStart = -1) }
    }

    private fun resetStats() {
        statFrames = 0
        statZeroFrames = 0
        statDbSum = 0.0
        statDbMax = -120f
        statWords = 0
        zeroSince = 0L
        feeding = false
        noiseFloorDb = Float.NaN
        lastVoiceAt = 0L
        lastStatLog = platform.elapsedRealtime()
    }

    private companion object {
        /** A partial result within this time means the reader is still talking. */
        const val SPEAKING_MS = 900L

        /** Sound mode: text keeps moving this long after the last loud chunk, so short gaps between words don't stop it. */
        const val SOUND_HOLD_MS = 600L
        const val VOICE_MARGIN_DB = 10f
        const val VOICE_MIN_DB = -50f
        const val FLOOR_FALL_DB = 3f

        /** Zero audio shorter than this still goes to the recognizer (a noise gate, a short mute). */
        const val ZERO_FEED_MS = 1000L

        const val UNLOAD_AFTER_MS = 150_000L
    }

    private fun logStats() {
        if (statFrames == 0) return
        val avg = statDbSum / statFrames
        val zeroPct = statZeroFrames * 100 / statFrames
        platform.logInfo(
            "Mic, last 5 s: avg %.0f dB, peak %.0f dB, zero frames %d%%, words %d, position %d/%d%s".format(
                Locale.ROOT, avg, statDbMax, zeroPct, statWords, state.position, state.total,
                // No app name here: it is logged once when it changes ("On screen:"), and crash reports leave it out.
                "",
            ),
        )
        statFrames = 0
        statZeroFrames = 0
        statDbSum = 0.0
        statDbMax = -120f
        statWords = 0
    }
}
