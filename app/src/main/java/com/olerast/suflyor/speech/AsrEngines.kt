package com.olerast.suflyor.speech

import android.content.Context
import com.olerast.suflyor.App
import com.olerast.suflyor.script.SpeechLang
import java.io.File

/** Picks the recognizer for a language: sherpa-onnx, or tinyasr when the installed speech pack holds its model. */
object AsrEngines {
    /** Loads the model (a second or two; call it off the main thread). [SpeechPackMissing] when its pack isn't installed. */
    fun create(context: Context, lang: SpeechLang, hotwords: Boolean = App.instance.settings.useHotwords): AsrEngine {
        if (!SpeechPacks.isBundled(lang)) {
            val model = SpeechPacks.manifest(context, lang)?.optJSONObject("model")
            if (model?.optString("type") == TinyAsr.TYPE) {
                return TinyAsr.createFromFiles(SpeechPacks.dir(context, lang), lang, model.optString("label"), hotwords)
            }
        }
        return SherpaAsr.create(context, lang, hotwords)
    }

    /** Model files in a folder of their own (the benchmark). */
    fun createFromFiles(dir: File, lang: SpeechLang, label: String, type: String, hotwords: Boolean): AsrEngine =
        if (type == TinyAsr.TYPE) {
            TinyAsr.createFromFiles(dir, lang, label, hotwords)
        } else {
            SherpaAsr.createFromFiles(dir, lang, label, type, hotwords)
        }
}
