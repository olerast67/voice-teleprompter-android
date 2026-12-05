package com.olerast.suflyor.speech

/**
 * The capture thread's safety net. An exception there (from AudioRecord, or from the listener, which goes on into
 * the session engine and the recognizer) would be uncaught on a background thread and Android would end the whole
 * process in the middle of a take. Instead it ends the loop and is reported once, like a microphone that stopped.
 */
internal object CaptureGuard {
    /** Runs [loop]; an exception is reported through [report] unless the capture was already being stopped. */
    fun run(isRunning: () -> Boolean, report: (CaptureError, Exception) -> Unit, loop: () -> Unit) {
        try {
            loop()
        } catch (e: Exception) {
            if (isRunning()) report(CaptureError.Failed(describe(e)), e)
        }
    }

    /** The class and message only: the stack trace goes to the journal, not to the window's one line. */
    fun describe(e: Throwable): String = e.message?.let { "${e.javaClass.simpleName}: $it" } ?: e.javaClass.simpleName
}
