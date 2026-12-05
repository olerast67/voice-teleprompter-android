package com.olerast.suflyor.speech

import com.olerast.suflyor.script.SpeechLang

/** Streaming speech recognizer: feed audio, get the current utterance text; [AsrUpdate.isFinal] ends the utterance. */
interface AsrEngine {
    val description: String

    /** Language of the model: its text is normalized with [SpeechLang.words], and a script in another one needs another engine. */
    val lang: SpeechLang

    /** The "boost script words" setting the engine was created with; a change of the setting needs a new engine. */
    val hotwordsSetting: Boolean

    /** Called on the audio thread. Returns an update only when the recognized text changed or an utterance ended. */
    fun accept(samples: FloatArray, sampleRate: Int): AsrUpdate?

    /** Words of the current script to bias recognition towards (may be ignored by the engine). */
    fun setBiasWords(words: List<String>)

    /** Forgets the audio heard so far. Safe on any thread and returns at once; the next [accept] starts clean. */
    fun reset()

    /** Frees the model. Safe to call twice; afterwards [accept] returns null and the other calls do nothing. */
    fun release()
}

data class AsrUpdate(val text: String, val isFinal: Boolean)
