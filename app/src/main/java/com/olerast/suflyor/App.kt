package com.olerast.suflyor

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import androidx.core.content.edit
import com.olerast.suflyor.data.ScriptRepository
import com.olerast.suflyor.diag.CrashLog
import com.olerast.suflyor.diag.DiagLog
import com.olerast.suflyor.doc.PdfTextExtractor
import com.olerast.suflyor.doc.ScriptDocument
import com.olerast.suflyor.inbox.TelegramInbox
import com.olerast.suflyor.overlay.MirrorMode
import com.olerast.suflyor.script.SpeechLang
import com.olerast.suflyor.session.SessionEngine
import com.olerast.suflyor.speech.MicChoice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class App : Application() {
    lateinit var settings: Settings
        private set
    lateinit var engine: SessionEngine
        private set
    lateinit var scripts: ScriptRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        CrashLog.install(this)
        settings = Settings(this)
        engine = SessionEngine(this)
        scripts = ScriptRepository(this, settings)
        engine.addListener(com.olerast.suflyor.session.TakeHistory::observe)
        com.olerast.suflyor.overlay.ShootWidget.observe(this)
        TelegramInbox.init()
        offerPdfImport()
        DiagLog.i("App started, Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}), ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
    }

    /** Android is short of memory: with no session running, the speech model (tens of MB) is the thing to give back. */
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND || level == TRIM_MEMORY_RUNNING_LOW || level == TRIM_MEMORY_RUNNING_CRITICAL) {
            engine.releaseIdleRecognizer("low memory")
        }
    }

    /** Lists the app as a PDF handler only on devices that can read PDF text (see the .PdfImport alias). */
    private fun offerPdfImport() {
        val alias = ComponentName(this, "$PACKAGE.PdfImport")
        val want = if (PdfTextExtractor.isSupported()) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        runCatching {
            if (packageManager.getComponentEnabledSetting(alias) != want) {
                packageManager.setComponentEnabledSetting(alias, want, PackageManager.DONT_KILL_APP)
            }
        }.onFailure { DiagLog.e("Couldn't set up PDF import", it) }
    }

    companion object {
        /** Code namespace; the debug build's application id has a ".debug" suffix, class names don't. */
        private const val PACKAGE = "com.olerast.suflyor"

        lateinit var instance: App
            private set
    }
}

class Settings(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var audioSource: Int
        get() = prefs.getInt("audioSource", MediaRecorder.AudioSource.VOICE_RECOGNITION)
        set(v) = prefs.edit { putInt("audioSource", v) }
    /** Compose state: the script screen and Settings both show and change it. */
    private val micState = androidx.compose.runtime.mutableStateOf(MicChoice.parse(prefs.getString("mic", null)))
    var mic: MicChoice
        get() = micState.value
        set(v) {
            micState.value = v
            prefs.edit { putString("mic", v.key) }
        }
    var sampleRate: Int
        get() = prefs.getInt("sampleRate", 48000)
        set(v) = prefs.edit { putInt("sampleRate", v) }
    var phraseMode: Boolean
        get() = prefs.getBoolean("phraseMode", true)
        set(v) = prefs.edit { putBoolean("phraseMode", v) }
    var maxWords: Int
        get() = prefs.getInt("maxWords", 7)
        set(v) = prefs.edit { putInt("maxWords", v) }
    var fontSp: Int
        get() = prefs.getInt("fontSp", 26)
        set(v) = prefs.edit { putInt("fontSp", v) }
    /** Line spacing of the prompter text in percent (100 to 160, step 10). */
    var lineSpacingPct: Int
        get() = prefs.getInt("lineSpacingPct", 112)
        set(v) = prefs.edit { putInt("lineSpacingPct", v) }
    var overlayLines: Int
        get() = prefs.getInt("overlayLines", 3)
        set(v) = prefs.edit { putInt("overlayLines", v) }

    /** Sideways the text fills the window's height; this is the window's width, % of the long side of the screen. */
    var overlaySideWidthPct: Int
        get() = prefs.getInt("overlaySideWidthPct", 46)
        set(v) = prefs.edit { putInt("overlaySideWidthPct", v) }
    var useHotwords: Boolean
        get() = prefs.getBoolean("useHotwords", true)
        set(v) = prefs.edit { putBoolean("useHotwords", v) }
    /** Compose state, not only a preference: the window, the script screen and Settings all show and change it. */
    private val wpmState = androidx.compose.runtime.mutableIntStateOf(prefs.getInt("autoScrollWpm", 130))
    var autoScrollWpm: Int
        get() = wpmState.intValue
        set(v) {
            wpmState.intValue = v
            prefs.edit { putInt("autoScrollWpm", v) }
        }
    var sectionTime: Boolean
        get() = prefs.getBoolean("sectionTime", false)
        set(v) = prefs.edit { putBoolean("sectionTime", v) }

    var showDiagnostics: Boolean
        get() = prefs.getBoolean("showDiagnostics2", false)
        set(v) = prefs.edit { putBoolean("showDiagnostics2", v) }

    /** While the reader is speaking, show the position this many words ahead of what was recognized (hides ASR latency). */
    var leadWords: Int
        get() = prefs.getInt("leadWords", 1)
        set(v) = prefs.edit { putInt("leadWords", v) }
    var wordHighlight: Boolean
        get() = prefs.getBoolean("wordHighlight", false)
        set(v) = prefs.edit { putBoolean("wordHighlight", v) }

    /** Background opacity of the floating window, percent. */
    var overlayAlpha: Int
        get() = prefs.getInt("overlayAlpha", 72)
        set(v) = prefs.edit { putInt("overlayAlpha", v) }
    var overlayY: Int
        get() = prefs.getInt("overlayY2", 0)
        set(v) = prefs.edit { putInt("overlayY2", v) }

    /** Horizontal text margins of the floating window, dp. Defaults match the previous constants. */
    var overlayPadStartDp: Int
        get() = prefs.getInt("overlayPadStartDp", 18)
        set(v) = prefs.edit { putInt("overlayPadStartDp", v) }
    var overlayPadEndDp: Int
        get() = prefs.getInt("overlayPadEndDp", 14)
        set(v) = prefs.edit { putInt("overlayPadEndDp", v) }

    /** Horizontal text margins of the full-screen rehearsal prompter, dp. Defaults match the previous constants. */
    var fullScreenPadStartDp: Int
        get() = prefs.getInt("fullScreenPadStartDp", 20)
        set(v) = prefs.edit { putInt("fullScreenPadStartDp", v) }
    var fullScreenPadEndDp: Int
        get() = prefs.getInt("fullScreenPadEndDp", 16)
        set(v) = prefs.edit { putInt("fullScreenPadEndDp", v) }

    var currentScriptId: String?
        get() = prefs.getString("currentScriptId", null)
        set(v) = prefs.edit { putString("currentScriptId", v) }

    /**
     * Apps the script screen offers to open under the floating prompter, most recent first: keys of
     * [com.olerast.suflyor.overlay.LaunchTarget]. Until the first launch, built from the 0.21 single choice.
     */
    var launchRecent: List<String>
        get() = com.olerast.suflyor.overlay.LaunchTargets.recentKeys(
            prefs.getString("launchRecent", null),
            prefs.getString("overlayTarget", null),
        ) { com.olerast.suflyor.overlay.LaunchTargets.isInstalled(appContext, it) }
        set(v) = prefs.edit {
            putString("launchRecent", v.joinToString(","))
            remove("overlayTarget")
            com.olerast.suflyor.overlay.ShootWidget.schedule()
        }

    /** Hardware keys (volume, Bluetooth remote, ring, keyboard) control the prompter during a session. */
    var keyControl: Boolean
        get() = prefs.getBoolean("keyControl", true)
        set(v) = prefs.edit { putBoolean("keyControl", v) }

    /** Off: volume keys go to the camera app (e.g. a selfie remote that starts recording with "volume up"). */
    var volumeKeys: Boolean
        get() = prefs.getBoolean("volumeKeys", true)
        set(v) = prefs.edit { putBoolean("volumeKeys", v) }

    private var cachedBindings: Map<Int, com.olerast.suflyor.overlay.KeyAction>? = null
    var keyBindings: Map<Int, com.olerast.suflyor.overlay.KeyAction>
        get() = cachedBindings ?: com.olerast.suflyor.overlay.KeyBindings.parse(prefs.getString("keyBindings", null))
            .also { cachedBindings = it }
        set(v) {
            cachedBindings = v
            prefs.edit { putString("keyBindings", com.olerast.suflyor.overlay.KeyBindings.format(v)) }
        }

    /** Language the reader speaks: "auto" (from the script's alphabet), or a [SpeechLang] code. */
    var speechLang: String
        get() = prefs.getString("speechLang", "auto") ?: "auto"
        set(v) = prefs.edit { putString("speechLang", v) }

    /** The script's own choice first, then the default from Settings, then the script's alphabet. */
    fun speechLangFor(doc: ScriptDocument): SpeechLang =
        SpeechLang.fromCode(doc.speechLang) ?: SpeechLang.fromCode(speechLang) ?: SpeechLang.detect(doc)

    /** The microphone permission was requested at least once (tells "never asked" from "denied for good"). */
    var micAsked: Boolean
        get() = prefs.getBoolean("micAsked", false)
        set(v) = prefs.edit { putBoolean("micAsked", v) }

    /** Seconds of 3-2-1 before timed scrolling starts or resumes; 0 = off. */
    var countdownSec: Int
        get() = prefs.getInt("countdownSec", 3)
        set(v) = prefs.edit { putInt("countdownSec", v) }

    /** Full-screen prompter: text size (it may be read from a distance, so it goes bigger than in the window). */
    /** Full-screen prompter with its controls hidden: the whole screen for the text, remote keys still work. */
    var fullScreenControlsHidden: Boolean
        get() = prefs.getBoolean("fullScreenControlsHidden", false)
        set(v) = prefs.edit { putBoolean("fullScreenControlsHidden", v) }

    var fullScreenFontSp: Int
        get() = prefs.getInt("fullScreenFontSp", 30)
        set(v) = prefs.edit { putInt("fullScreenFontSp", v) }

    // Keep the original keys so saved full-screen choices carry over to both prompters.
    private val mirrorState = MutableStateFlow(
        MirrorMode.fromAxes(prefs.getBoolean("mirror", false), prefs.getBoolean("mirrorVertical", false)),
    )
    val mirrorMode = mirrorState.asStateFlow()

    fun setMirrorMode(mode: MirrorMode) {
        prefs.edit {
            putBoolean("mirror", mode.x)
            putBoolean("mirrorVertical", mode.y)
        }
        mirrorState.value = mode
    }

    /** Turn the floating window with the phone for landscape recording. */
    var autoRotate: Boolean
        get() = prefs.getBoolean("autoRotate", true)
        set(v) = prefs.edit { putBoolean("autoRotate", v) }
}
