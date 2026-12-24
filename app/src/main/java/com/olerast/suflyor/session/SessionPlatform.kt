package com.olerast.suflyor.session

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.olerast.suflyor.App
import com.olerast.suflyor.diag.DiagLog
import com.olerast.suflyor.script.SpeechLang
import com.olerast.suflyor.speech.AsrEngine
import com.olerast.suflyor.speech.AsrEngines
import com.olerast.suflyor.speech.MicRouter

/** Android services used by the session engine. */
internal interface SessionPlatform {
    val audioSource: Int
    val sampleRate: Int
    val useHotwords: Boolean
    val leadWords: Int
    val countdownSec: Int
    val autoScrollWpm: Int

    fun elapsedRealtime(): Long
    fun dispatch(action: () -> Unit)
    fun post(task: Runnable, delayMs: Long = 0)
    fun remove(task: Runnable)
    fun createRecognizer(lang: SpeechLang): AsrEngine
    fun createMonitor(sessionId: () -> Int, onUpdate: (List<RecordingMonitor.Rec>) -> Unit): RecordingMonitor
    fun createMicRouter(onChange: () -> Unit): MicRouter
    fun logInfo(message: String)
    fun logError(message: String, error: Throwable? = null)
}

internal class AndroidSessionPlatform(private val app: App) : SessionPlatform {
    private val main = Handler(Looper.getMainLooper())

    override val audioSource get() = app.settings.audioSource
    override val sampleRate get() = app.settings.sampleRate
    override val useHotwords get() = app.settings.useHotwords
    override val leadWords get() = app.settings.leadWords
    override val countdownSec get() = app.settings.countdownSec
    override val autoScrollWpm get() = app.settings.autoScrollWpm

    override fun elapsedRealtime() = SystemClock.elapsedRealtime()

    override fun dispatch(action: () -> Unit) {
        if (Looper.myLooper() == main.looper) action()
        else main.post { action() }
    }

    override fun post(task: Runnable, delayMs: Long) {
        main.postDelayed(task, delayMs)
    }

    override fun remove(task: Runnable) {
        main.removeCallbacks(task)
    }

    override fun createRecognizer(lang: SpeechLang) = AsrEngines.create(app, lang)

    override fun createMonitor(sessionId: () -> Int, onUpdate: (List<RecordingMonitor.Rec>) -> Unit) =
        RecordingMonitor(app, sessionId, onUpdate)

    override fun createMicRouter(onChange: () -> Unit) = MicRouter(app, { app.settings.mic }, onChange)

    override fun logInfo(message: String) = DiagLog.i(message)
    override fun logError(message: String, error: Throwable?) = DiagLog.e(message, error)
}
