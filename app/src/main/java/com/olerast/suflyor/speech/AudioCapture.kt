package com.olerast.suflyor.speech

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Process
import android.os.SystemClock
import com.olerast.suflyor.R
import com.olerast.suflyor.diag.DiagLog
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.log10
import kotlin.math.sqrt

/** Why the microphone could not be opened or stopped delivering audio. toString() is the English journal text. */
sealed interface CaptureError {
    data class RateUnsupported(val hz: Int) : CaptureError {
        override fun toString() = "The microphone doesn't support $hz Hz"
    }

    data class CreateFailed(val detail: String) : CaptureError {
        override fun toString() = "AudioRecord not created: $detail"
    }

    data object NotInitialized : CaptureError {
        override fun toString() = "AudioRecord not initialized (no microphone permission?)"
    }

    data class StartFailed(val detail: String) : CaptureError {
        override fun toString() = "Couldn't start recording: $detail"
    }

    data object MicBusy : CaptureError {
        override fun toString() = "Android wouldn't start recording: another app is using the microphone"
    }

    data class ReadFailed(val code: Int) : CaptureError {
        override fun toString() = "Microphone read error: $code"
    }

    /** An exception on the capture thread, from the recorder or from processing the audio. */
    data class Failed(val detail: String) : CaptureError {
        override fun toString() = "Audio processing stopped: $detail"
    }

    /** What the user sees (the window's diagnostics line). */
    fun message(context: Context): String = when (this) {
        is RateUnsupported -> context.getString(R.string.session_error_rate_unsupported, hz)
        is CreateFailed -> context.getString(R.string.session_error_recorder_create, detail)
        NotInitialized -> context.getString(R.string.session_error_recorder_init)
        is StartFailed -> context.getString(R.string.session_error_record_start, detail)
        MicBusy -> context.getString(R.string.session_error_mic_busy)
        is ReadFailed -> context.getString(R.string.session_error_mic_read, code)
        is Failed -> context.getString(R.string.session_error_audio_failed, detail)
    }
}

/**
 * Microphone capture on its own thread. Never uses CAMCORDER / VOICE_COMMUNICATION and never marks the capture
 * as privacy-sensitive: such a capture would take the microphone away from the camera app that is recording.
 */
class AudioCapture(
    private val source: Int,
    private val sampleRate: Int,
    private val listener: Listener,
    /** The microphone to record from; null leaves the choice to Android. */
    private val device: () -> AudioDeviceInfo? = { null },
) {
    interface Listener {
        /** Called on the capture thread with ~100 ms of mono audio in [-1, 1]; [source] as in [onCaptureError]. */
        fun onAudio(source: AudioCapture, samples: FloatArray, sampleRate: Int, rmsDb: Float, digitalSilence: Boolean)
        /** The microphone stopped for good; [source] tells an old capture's late report from the current one. */
        fun onCaptureError(source: AudioCapture, error: CaptureError)
    }

    @Volatile
    private var running = false
    @Volatile
    private var record: AudioRecord? = null
    private var thread: Thread? = null

    /** Counted down when this capture has let go of the microphone. */
    private val released = CountDownLatch(1)

    val audioSessionId: Int get() = record?.audioSessionId ?: 0

    /** Whether Android currently feeds this capture with silence because another app has priority (API 29+). */
    val isSilencedBySystem: Boolean?
        get() = runCatching { record?.activeRecordingConfiguration?.isClientSilenced }.getOrNull()

    /** @return null when recording has started, otherwise why it could not. */
    fun start(): CaptureError? {
        require(source != MediaRecorder.AudioSource.CAMCORDER && source != MediaRecorder.AudioSource.VOICE_COMMUNICATION)
        // Normally the previous capture let go long ago; right after a stop it may still be finishing its last chunk.
        awaitPreviousReleased(START_WAIT_MS)
        val (rec, error) = open()
        if (rec == null) {
            released.countDown()
            return error
        }
        record = rec
        running = true
        previous = released
        thread = Thread({ loop(rec) }, "audio-capture").also { it.start() }
        return null
    }

    /** The chosen microphone changed or was (un)plugged: the running recorder switches without a restart. */
    fun applyDevice() {
        synchronized(this) { runCatching { record?.setPreferredDevice(device()) } }
    }

    @SuppressLint("MissingPermission")
    private fun open(): Pair<AudioRecord?, CaptureError?> {
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) return null to CaptureError.RateUnsupported(sampleRate)
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()
        val builder = AudioRecord.Builder()
            .setAudioSource(source)
            .setAudioFormat(format)
            // Three seconds: a tinyasr model can think over one piece for half a second, longer on a slow phone.
            .setBufferSizeInBytes(maxOf(minBuf * 4, sampleRate * 2 * 3))
        if (Build.VERSION.SDK_INT >= 30) builder.setPrivacySensitive(false)
        val rec = try {
            builder.build()
        } catch (e: Exception) {
            return null to CaptureError.CreateFailed(e.message ?: e.javaClass.simpleName)
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            return null to CaptureError.NotInitialized
        }
        device()?.let { if (!rec.setPreferredDevice(it)) DiagLog.i("Android refused the chosen microphone") }
        try {
            rec.startRecording()
        } catch (e: IllegalStateException) {
            rec.release()
            return null to CaptureError.StartFailed(e.message ?: e.javaClass.simpleName)
        }
        if (rec.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            rec.release()
            return null to CaptureError.MicBusy
        }
        return rec to null
    }

    private fun loop(first: AudioRecord) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        try {
            CaptureGuard.run({ running }, { error, e ->
                DiagLog.e("Capture thread failed", e)
                listener.onCaptureError(this, error)
            }) { readLoop(first) }
        } finally {
            // The capture thread owns the recorder: [stop] only asks it to end, so the main thread never waits here.
            synchronized(this) {
                runCatching { record?.stop() }
                runCatching { record?.release() }
                record = null
            }
            released.countDown()
        }
    }

    private fun readLoop(first: AudioRecord) {
        var rec = first
        var reopens = 0
        val chunk = sampleRate / 10
        val shorts = ShortArray(chunk)
        while (running) {
            val n = rec.read(shorts, 0, chunk)
            if (n < 0) {
                if (!running) break
                // A dead AudioRecord (audio server restart, route change) can often be replaced by a new one. A
                // microphone that keeps failing is given up after a few reopens, not retried forever.
                val reopened = if (reopens < MAX_REOPENS_PER_SESSION) reopen(rec) else null
                if (reopened == null) {
                    // Stopped while reopening: that is not a failure worth reporting.
                    if (running) listener.onCaptureError(this, CaptureError.ReadFailed(n))
                    break
                }
                reopens++
                rec = reopened
                continue
            }
            if (n == 0) continue
            val samples = FloatArray(n)
            var sum = 0.0
            var nonZero = false
            for (i in 0 until n) {
                val s = shorts[i]
                if (s.toInt() != 0) nonZero = true
                val f = s / 32768f
                samples[i] = f
                sum += f * f
            }
            val rms = sqrt(sum / n)
            val db = if (rms > 1e-7) (20 * log10(rms)).toFloat() else -120f
            listener.onAudio(this, samples, sampleRate, db, !nonZero)
        }
    }

    /**
     * Releases the failed recorder and tries to open a new one, three times with growing pauses: an audio server
     * that restarts needs a second or two. @return the new recorder, or null when every try failed or [stop] came.
     */
    private fun reopen(old: AudioRecord): AudioRecord? {
        runCatching { old.stop() }
        runCatching { old.release() }
        for ((attempt, delay) in REOPEN_DELAYS_MS.withIndex()) {
            try {
                Thread.sleep(delay)
            } catch (_: InterruptedException) {
                return null
            }
            if (!running) return null
            val (rec, _) = open()
            if (rec == null) continue
            synchronized(this) {
                if (!running) {
                    rec.release()
                    return null
                }
                record = rec
            }
            DiagLog.i("Microphone read failed; reopened it on try ${attempt + 1}")
            return rec
        }
        return null
    }

    /**
     * Returns at once: the capture thread finishes the chunk it is on, releases the recorder and ends. stop() on the
     * recorder ends a read that waits for audio, and the interrupt ends a pause between reopen tries. The next
     * [start] waits for the release, so two captures never hold the microphone at the same time.
     */
    fun stop() {
        running = false
        synchronized(this) { runCatching { record?.stop() } }
        thread?.interrupt()
        thread = null
    }

    companion object {
        private val REOPEN_DELAYS_MS = longArrayOf(400L, 800L, 1600L)

        /** A last guard on the main thread: SessionEngine.start already waited off it. */
        private const val START_WAIT_MS = 300L

        /** The release of the last capture that opened the microphone. */
        @Volatile
        private var previous: CountDownLatch? = null

        /** @return true once the previous capture has released the microphone, false after [timeoutMs]. */
        fun awaitPreviousReleased(timeoutMs: Long): Boolean {
            val latch = previous ?: return true
            if (latch.count == 0L) return true
            val t0 = SystemClock.elapsedRealtime()
            val done = try {
                latch.await(timeoutMs, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                false
            }
            DiagLog.i("Waited ${SystemClock.elapsedRealtime() - t0} ms for the previous capture to release the mic" + if (done) "" else " (gave up)")
            return done
        }
        private const val MAX_REOPENS_PER_SESSION = 5

        fun sourceName(source: Int): String = when (source) {
            MediaRecorder.AudioSource.DEFAULT -> "DEFAULT"
            MediaRecorder.AudioSource.MIC -> "MIC"
            MediaRecorder.AudioSource.VOICE_UPLINK -> "VOICE_UPLINK"
            MediaRecorder.AudioSource.VOICE_DOWNLINK -> "VOICE_DOWNLINK"
            MediaRecorder.AudioSource.VOICE_CALL -> "VOICE_CALL"
            MediaRecorder.AudioSource.CAMCORDER -> "CAMCORDER"
            MediaRecorder.AudioSource.VOICE_RECOGNITION -> "VOICE_RECOGNITION"
            MediaRecorder.AudioSource.VOICE_COMMUNICATION -> "VOICE_COMMUNICATION"
            MediaRecorder.AudioSource.REMOTE_SUBMIX -> "REMOTE_SUBMIX"
            MediaRecorder.AudioSource.UNPROCESSED -> "UNPROCESSED"
            MediaRecorder.AudioSource.VOICE_PERFORMANCE -> "VOICE_PERFORMANCE"
            1997 -> "RADIO_TUNER"
            1998 -> "HOTWORD"
            1999 -> "ECHO_REFERENCE"
            else -> "source $source"
        }
    }
}
