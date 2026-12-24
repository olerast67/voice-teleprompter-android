package com.olerast.suflyor.speech

import com.olerast.suflyor.script.SpeechLang
import org.json.JSONArray
import java.io.File

/** The JNI layer over tinyasr's C API, built by tools/tinyasr/build.py. Loaded only when a tinyasr pack is used. */
internal object TinyAsrNative {
    init {
        System.loadLibrary("tinyasr_jni")
    }

    @JvmStatic external fun load(asrPath: String, vadPath: String, threads: Int): Long
    @JvmStatic external fun free(models: Long)
    @JvmStatic external fun newSession(models: Long, lang: String, beam: Int, lowCpu: Boolean): Long

    /** Events as UTF-8 JSON, see [TinyAsrEvents]. */
    @JvmStatic external fun push(session: Long, samples: FloatArray, count: Int): ByteArray?
    @JvmStatic external fun freeSession(session: Long)
}

/**
 * The second streaming recognizer: tinyasr, the library behind dictation in Telegram for Android, with Telegram's int4
 * models (GPL-3.0-or-later). It has about 75 languages in packs of 30-38 MB, most of which sherpa-onnx has no small
 * streaming model for. It costs several times the computing of the sherpa-onnx models, so it runs in its cheapest
 * mode: greedy search and rarer re-decodes of the open sentence.
 */
class TinyAsr private constructor(
    private var models: Long,
    override val lang: SpeechLang,
    override val description: String,
    override val hotwordsSetting: Boolean,
) : AsrEngine {
    private var session = TinyAsrNative.newSession(models, lang.code, BEAM, true)
    private val events = TinyAsrEvents()
    private var resampler: Resampler? = null
    private var lastText = ""

    /** Set by [reset] on any thread, applied by the next [accept] on the capture thread. */
    @Volatile
    private var resetPending = false

    @Synchronized
    override fun accept(samples: FloatArray, sampleRate: Int): AsrUpdate? {
        if (models == 0L) return null
        if (resetPending || session == 0L) {
            resetPending = false
            startOver()
        }
        val pcm = if (sampleRate == RATE) {
            samples
        } else {
            val r = resampler?.takeIf { it.from == sampleRate } ?: Resampler(sampleRate, RATE).also { resampler = it }
            r.process(samples)
        }
        val json = TinyAsrNative.push(session, pcm, pcm.size) ?: return null
        val update = events.apply(String(json, Charsets.UTF_8)) ?: return null
        if (!update.isFinal && update.text == lastText) return null
        lastText = if (update.isFinal) "" else update.text
        return update
    }

    private fun startOver() {
        if (session != 0L) TinyAsrNative.freeSession(session)
        session = 0L
        session = TinyAsrNative.newSession(models, lang.code, BEAM, true)
        events.clear()
        resampler = null
        lastText = ""
    }

    /** Not used yet: these models follow a script without hints, and hints would cost more computing. */
    override fun setBiasWords(words: List<String>) = Unit

    override fun reset() {
        resetPending = true
    }

    @Synchronized
    override fun release() {
        if (models == 0L) return
        if (session != 0L) TinyAsrNative.freeSession(session)
        session = 0L
        TinyAsrNative.free(models)
        models = 0L
    }

    companion object {
        /** The model type in a pack's manifest.json. */
        const val TYPE = "tinyasr"
        private const val RATE = 16000
        private const val BEAM = 1
        private const val THREADS = 2

        /** [dir] holds one .tzf model and silero_vad.onnx. Takes a second or two: call it off the main thread. */
        fun createFromFiles(dir: File, lang: SpeechLang, label: String, hotwords: Boolean): TinyAsr {
            val model = dir.listFiles { f -> f.name.endsWith(".tzf") }?.firstOrNull()
                ?: throw IllegalStateException("${dir.name}: no .tzf model")
            val models = TinyAsrNative.load(model.absolutePath, File(dir, "silero_vad.onnx").absolutePath, THREADS)
            return try {
                TinyAsr(models, lang, "tinyasr, $label, greedy", hotwords)
            } catch (e: RuntimeException) {
                TinyAsrNative.free(models)
                throw e
            }
        }
    }
}

/**
 * Turns tinyasr's events into [AsrUpdate]s. It prints an array per push: "commit" adds words that won't change,
 * "partial" replaces the words that still may ("open" and "tail"). An utterance ends when a commit leaves nothing open.
 */
internal class TinyAsrEvents {
    private val committed = ArrayDeque<String>()
    private var open: List<String> = emptyList()

    fun clear() {
        committed.clear()
        open = emptyList()
    }

    /** Null when the push changed no words. */
    fun apply(json: String): AsrUpdate? {
        val array = JSONArray(json)
        var changed = false
        var ended = false
        for (i in 0 until array.length()) {
            val event = array.getJSONObject(i)
            when (event.optString("type")) {
                "commit" -> {
                    committed += words(event.optJSONArray("words"))
                    open = emptyList()
                    changed = true
                    ended = true
                }
                "partial" -> {
                    open = words(event.optJSONArray("open")) + words(event.optJSONArray("tail"))
                    changed = true
                }
            }
        }
        if (!changed) return null
        // Somebody who talks without a pause: the tracker looks at the last words only, so the oldest can go.
        while (committed.size > MAX_COMMITTED) committed.removeFirst()
        val text = (committed + open).joinToString(" ")
        if (!ended || open.isNotEmpty()) return AsrUpdate(text, isFinal = false)
        clear()
        return if (text.isEmpty()) null else AsrUpdate(text, isFinal = true)
    }

    private fun words(array: JSONArray?): List<String> =
        if (array == null) emptyList() else (0 until array.length()).map { array.getJSONObject(it).optString("text").trim() }.filter { it.isNotEmpty() }

    private companion object {
        const val MAX_COMMITTED = 60
    }
}
