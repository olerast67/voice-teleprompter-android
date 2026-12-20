package com.olerast.suflyor

import android.Manifest
import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.format.Formatter
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.net.toUri
import com.olerast.suflyor.data.RecentScripts
import com.olerast.suflyor.diag.DiagLog
import com.olerast.suflyor.doc.DocumentImporter
import com.olerast.suflyor.doc.ImportError
import com.olerast.suflyor.doc.ImportException
import com.olerast.suflyor.doc.MarkdownImporter
import com.olerast.suflyor.doc.PdfTextExtractor
import com.olerast.suflyor.inbox.TelegramInbox
import com.olerast.suflyor.doc.ScriptArchive
import com.olerast.suflyor.doc.ScriptDocument
import com.olerast.suflyor.net.Http
import com.olerast.suflyor.overlay.KeyBindings
import com.olerast.suflyor.overlay.LaunchTarget
import com.olerast.suflyor.overlay.LaunchTargets
import com.olerast.suflyor.overlay.OverlayHost
import com.olerast.suflyor.overlay.PrompterAccessibilityService
import com.olerast.suflyor.script.SpeechLang
import com.olerast.suflyor.session.SessionEngine
import com.olerast.suflyor.speech.SpeechPack
import com.olerast.suflyor.speech.SpeechPacks
import com.olerast.suflyor.ui.EditorScreen
import com.olerast.suflyor.ui.JournalScreen
import com.olerast.suflyor.ui.KeyLearning
import com.olerast.suflyor.ui.LibraryScreen
import com.olerast.suflyor.ui.Readiness
import com.olerast.suflyor.ui.RehearsalScreen
import com.olerast.suflyor.ui.ScriptScreen
import com.olerast.suflyor.ui.SettingsPage
import com.olerast.suflyor.ui.SettingsScreen
import com.olerast.suflyor.ui.SpeechPackUi
import com.olerast.suflyor.ui.SuflyorTheme
import com.olerast.suflyor.ui.text
import com.olerast.suflyor.ui.toEditableText
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val app get() = App.instance

    private sealed interface Screen {
        data object Library : Screen
        data class Script(val id: String) : Screen
        data class Editor(val id: String?) : Screen
        data object Rehearsal : Screen
        /** The list of settings pages, or one page. */
        data class Settings(val page: SettingsPage? = null) : Screen
        data object Journal : Screen
    }

    private val backStack = mutableStateListOf<Screen>(Screen.Library)
    private var readiness by mutableStateOf<Readiness?>(null)

    /** Debug builds, screenshots only: the setup cards are hidden, as on a phone where everything is set up. */
    private var screenshotReady = false

    private fun checkReadiness(): Readiness = Readiness.check(this).let {
        if (BuildConfig.DEBUG && screenshotReady) {
            it.copy(mic = true, notifications = true, a11yEnabled = true, a11yRunning = true, speechModel = true)
        } else {
            it
        }
    }
    private var afterMicGranted: (() -> Unit)? = null

    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(::importUri) }

    private val pickSpeechPack = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(::installSpeechPack) }

    private val saveArchive = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let(::writeArchive)
    }

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val r = Readiness.check(this)
        readiness = r
        // A second refusal (the rationale was offered before, not any more) is "don't ask again". A first dialog
        // closed with Back also leaves no rationale, but the dialog simply shows again next time: left alone.
        val refusedForGood = micRationaleBefore && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
        if (r.mic) {
            afterMicGranted?.invoke()
        } else if (result.containsKey(Manifest.permission.RECORD_AUDIO) && refusedForGood) {
            openMicSettings()
        }
        afterMicGranted = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The UI is always dark: light system-bar icons regardless of the system theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        savedInstanceState?.getStringArrayList(KEY_BACK_STACK)?.let { saved ->
            val restored = saved.mapNotNull(::decodeScreen)
            if (restored.isNotEmpty()) {
                backStack.clear()
                backStack.addAll(restored)
            }
        }
        readiness = checkReadiness()
        setContent {
            SuflyorTheme {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                    Root()
                    com.olerast.suflyor.ui.UndoBar(androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
                }
            }
        }
        if (savedInstanceState == null) {
            handleIncoming(intent)
            openScreenForScreenshot(intent)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(KEY_BACK_STACK, ArrayList(backStack.map(::encodeScreen)))
    }

    override fun onStart() {
        super.onStart()
        TelegramInbox.onForeground()
        // Rehearsal stops when the app goes to the background (onStop); resume listening when it comes back.
        if (backStack.lastOrNull() == Screen.Rehearsal && app.engine.state.mode == SessionEngine.Mode.IDLE &&
            Readiness.check(this).mic
        ) {
            app.engine.start(SessionEngine.Mode.IN_APP)
        }
    }

    private fun encodeScreen(s: Screen): String = when (s) {
        Screen.Library -> "library"
        is Screen.Script -> "script:${s.id}"
        is Screen.Editor -> "editor:${s.id.orEmpty()}"
        Screen.Rehearsal -> "rehearsal"
        is Screen.Settings -> "settings:${s.page?.key.orEmpty()}"
        Screen.Journal -> "journal"
    }

    private fun decodeScreen(s: String): Screen? = when {
        s == "library" -> Screen.Library
        s.startsWith("script:") -> Screen.Script(s.removePrefix("script:"))
        s.startsWith("editor:") -> Screen.Editor(s.removePrefix("editor:").ifEmpty { null })
        s == "rehearsal" -> Screen.Rehearsal
        s == "settings" -> Screen.Settings()
        s.startsWith("settings:") -> Screen.Settings(SettingsPage.from(s.removePrefix("settings:")))
        s == "journal" -> Screen.Journal
        else -> null
    }

    private val a11yListener: () -> Unit = { readiness = checkReadiness() }

    override fun onResume() {
        super.onResume()
        com.olerast.suflyor.overlay.ShootWidget.schedule()
        readiness = checkReadiness()
        PrompterAccessibilityService.stateListeners += a11yListener
    }

    override fun onPause() {
        super.onPause()
        PrompterAccessibilityService.stateListeners -= a11yListener
    }

    override fun onStop() {
        super.onStop()
        com.olerast.suflyor.ui.Trash.commit()
        TelegramInbox.onBackground()
        if (app.engine.state.mode == SessionEngine.Mode.IN_APP) app.engine.stop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncoming(intent)
        openScreenForScreenshot(intent)
    }

    /**
     * Debug builds only: tools/capture-screenshots.ps1 opens a screen directly. Tapping through the UI with
     * uiautomator doesn't work, because every uiautomator dump rebinds the accessibility service and the layout jumps.
     */
    private fun openScreenForScreenshot(intent: Intent?) {
        if (!BuildConfig.DEBUG) return
        if (intent?.getBooleanExtra(EXTRA_SCREENSHOT_READY, false) == true) {
            screenshotReady = true
            readiness = checkReadiness()
        }
        val which = intent?.getStringExtra(EXTRA_SCREENSHOT_SCREEN) ?: return
        val id = app.scripts.currentId ?: app.scripts.items.firstOrNull()?.id ?: return
        backStack.clear()
        backStack.add(Screen.Library)
        when (which) {
            "script" -> openScript(id)
            "editor" -> {
                openScript(id)
                backStack.add(Screen.Editor(id))
            }
            "settings" -> backStack.add(Screen.Settings())
            "rehearsal" -> {
                openScript(id)
                backStack.add(Screen.Rehearsal)
            }
            else -> SettingsPage.from(which.removePrefix("settings:"))?.let {
                backStack.add(Screen.Settings())
                backStack.add(Screen.Settings(it))
            }
        }
    }

    /** While a remote button is being assigned in Settings, the next key press goes there. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (KeyLearning.action != null && event.keyCode != KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) KeyLearning.offer(event.keyCode)
            return true
        }
        // The full-screen prompter takes remote keys itself: the accessibility service filters keys only over other apps.
        if (backStack.lastOrNull() == Screen.Rehearsal && app.settings.keyControl) {
            val s = app.settings
            val action = s.keyBindings[event.keyCode]
            if (action != null && (s.volumeKeys || !KeyBindings.isVolume(event.keyCode))) {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) action.perform(app.engine)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    // ---- navigation ---------------------------------------------------------------------------------------------

    private fun push(s: Screen) {
        backStack.add(s)
    }

    private fun pop() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    private fun openScript(id: String) {
        app.scripts.select(id)
        backStack.clear()
        backStack.add(Screen.Library)
        backStack.add(Screen.Script(id))
    }

    @Composable
    private fun Root() {
        com.olerast.suflyor.ui.TakeCard()
        // Installing or removing the last speech pack changes lite readiness without an activity resume.
        LaunchedEffect(SpeechPackUi.version) { readiness = checkReadiness() }
        val r = readiness ?: Readiness.check(this)
        val screen = backStack.last()
        val current = app.scripts.currentId
        if (screen is Screen.Script && screen.id != current) {
            // A camera queue, clipboard launch or inbox removal can change the selection outside this activity.
            LaunchedEffect(current) {
                backStack.clear()
                backStack.add(Screen.Library)
                if (current != null) backStack.add(Screen.Script(current))
            }
            return
        }
        BackHandler(enabled = backStack.size > 1) { pop() }
        // Every way into a script's screen counts as opening it, coming back from its editor too (a new title).
        if (screen is Screen.Script) LaunchedEffect(screen) { pushShortcut(screen.id) }
        key(screen) {
            when (screen) {
                Screen.Library -> LibraryScreen(
                    readiness = r,
                    requestMic = ::requestRuntimePermissions,
                    download = ::downloadSpeechPack,
                    onOpen = { id ->
                        app.scripts.select(id)
                        push(Screen.Script(id))
                    },
                    onSettings = { push(Screen.Settings()) },
                    onFixReadiness = { push(Screen.Settings(SettingsPage.READINESS)) },
                    onPickFile = { pickFile.launch(MIME_TYPES) },
                    onPaste = ::importClipboard,
                    onWrite = { push(Screen.Editor(null)) },
                    onBackup = { saveArchive.launch(archiveName()) },
                    onRestore = ::pickArchive,
                )
                is Screen.Script -> ScriptScreen(
                    readiness = r,
                    onBack = ::pop,
                    onEdit = { push(Screen.Editor(screen.id)) },
                    onRehearse = { withMic { push(Screen.Rehearsal) } },
                    onStartOverlay = { target -> withMic { startOverlay(target) } },
                    onFixReadiness = { push(Screen.Settings(SettingsPage.READINESS)) },
                    onShare = { shareScript(screen.id) },
                    onDuplicate = {
                        app.scripts.duplicate(screen.id) { getString(R.string.script_copy_title, it) }?.let(::openScript)
                    },
                    onDelete = {
                        com.olerast.suflyor.ui.Trash.delete(listOf(screen.id))
                        pop()
                    },
                )
                is Screen.Editor -> {
                    androidx.compose.runtime.DisposableEffect(screen.id) {
                        TelegramInbox.editingId = screen.id
                        onDispose { TelegramInbox.editingId = null }
                    }
                    val doc = screen.id?.let { app.scripts.documentOf(it) }
                    EditorScreen(
                        isNew = screen.id == null,
                        initialTitle = doc?.title.orEmpty(),
                        initialText = doc?.toEditableText().orEmpty(),
                        speechLang = doc?.speechLang,
                        onCancel = ::pop,
                        onSave = { title, text -> saveEditor(screen.id, doc, title, text) },
                    )
                }
                Screen.Rehearsal -> RehearsalScreen(onBack = ::pop)
                is Screen.Settings -> SettingsScreen(
                    page = screen.page,
                    readiness = r,
                    onBack = ::pop,
                    onOpen = { push(Screen.Settings(it)) },
                    onRequestPermissions = ::requestRuntimePermissions,
                    onJournal = { push(Screen.Journal) },
                    onBackup = { saveArchive.launch(archiveName()) },
                    onRestore = ::pickArchive,
                    onInstallSpeechPack = { pickSpeechPack.launch(arrayOf("application/zip", "application/octet-stream")) },
                    onDownloadSpeechPack = ::downloadSpeechPack,
                )
                Screen.Journal -> JournalScreen(onBack = ::pop)
            }
        }
    }

    // ---- actions ------------------------------------------------------------------------------------------------

    private var micRationaleBefore = false

    private fun requestRuntimePermissions() {
        val mic = Manifest.permission.RECORD_AUDIO
        micRationaleBefore = shouldShowRequestPermissionRationale(mic)
        // Asked before, not granted, no rationale: denied for good, the system would answer without a dialog.
        if (!Readiness.check(this).mic && app.settings.micAsked && !micRationaleBefore) {
            afterMicGranted = null
            openMicSettings()
            return
        }
        app.settings.micAsked = true
        val perms = mutableListOf(mic)
        if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
        permissions.launch(perms.toTypedArray())
    }

    /** Only app settings can bring the microphone back once it is denied for good. */
    private fun openMicSettings() {
        toast(getString(R.string.main_mic_blocked))
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()))
    }

    private fun withMic(action: () -> Unit) {
        if (Readiness.check(this).mic) {
            action()
        } else {
            afterMicGranted = action
            requestRuntimePermissions()
        }
    }

    private fun startOverlay(target: LaunchTarget) {
        if (app.engine.state.mode == SessionEngine.Mode.IN_APP) app.engine.stop()
        val problem = OverlayHost.startSession(this)
        if (problem != null) {
            toast(getString(problem.message))
            push(Screen.Settings(SettingsPage.READINESS))
            return
        }
        val launch = target.launchIntent(this) ?: return
        runCatching { startActivity(launch) }.onFailure { toast(getString(R.string.main_open_app_failed, LaunchTargets.entry(this, target)?.label.orEmpty())) }
    }

    /**
     * A long press on the app icon offers the scripts opened last (RecentScripts). The launcher keeps their order: the
     * one opened now goes in at rank 0, and the oldest beyond the limit are taken out.
     */
    private fun pushShortcut(id: String) {
        val title = app.scripts.documentOf(id)?.title?.takeIf { it.isNotBlank() } ?: getString(R.string.common_untitled)
        runCatching {
            val ranked = ShortcutManagerCompat.getDynamicShortcuts(this).sortedBy { it.rank }.map { it.id }
            // Android shortens a long title to fit; the long label is used where the menu has room for it.
            val shortcut = ShortcutInfoCompat.Builder(this, id)
                .setShortLabel(title)
                .setLongLabel(title)
                .setIcon(IconCompat.createWithResource(this, R.mipmap.ic_launcher))
                .setIntent(Intent(ACTION_SCRIPT, null, this, MainActivity::class.java).putExtra(EXTRA_SCRIPT_ID, id))
                .setRank(0)
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(this, shortcut)
            ShortcutManagerCompat.removeDynamicShortcuts(this, ranked - RecentScripts.opened(ranked, id).toSet())
        }.onFailure { DiagLog.e("Couldn't update the app icon shortcuts", it) }
    }

    /**
     * A tap on a script's app icon shortcut does what a tap on the first app of its screen would: the prompter over
     * the app used last. Until the setup is done only the script opens, so its setup card shows what is missing. A
     * shortcut pinned to the home screen outlives a deleted script: then the library opens.
     */
    private fun openFromShortcut(id: String?) {
        if (id == null || app.scripts.documentOf(id) == null) {
            backStack.clear()
            backStack.add(Screen.Library)
            return
        }
        openScript(id)
        // The same checks as the setup card on the script screen.
        val lang = app.settings.speechLangFor(app.scripts.document)
        if (!checkReadiness().overlayVoice || SpeechPacks.needsPack(lang) && !SpeechPacks.isInstalled(this, lang)) return
        LaunchTargets.row(this, app.settings.launchRecent).firstOrNull()?.let { startOverlay(it.target) }
    }

    private fun saveEditor(id: String?, old: ScriptDocument?, title: String, text: String) {
        val format = old?.format ?: ScriptDocument.FORMAT_TEXT
        val doc = try {
            DocumentImporter.checkSize(
                MarkdownImporter.parse(text, title).copy(title = title, format = format, speechLang = old?.speechLang),
            )
        } catch (e: ImportException) {
            toast(e.error.text(this))
            return
        }
        if (doc.isEmpty) {
            toast(getString(R.string.main_no_words))
            return
        }
        if (id == null) {
            app.scripts.add(doc)?.let(::openScript)
        } else {
            // On a failed write the editor stays open with the text, so the edits aren't lost.
            if (app.scripts.update(id, doc)) pop()
        }
    }

    private fun handleIncoming(intent: Intent?) {
        intent ?: return
        if (intent.action == "com.olerast.suflyor.INBOX" || intent.action == "com.olerast.suflyor.SETUP") {
            if (backStack.lastOrNull() is Screen.Editor) return
            backStack.clear()
            backStack.add(Screen.Library)
            app.scripts.chooseQueue = false
            return
        }
        if (intent.action == "com.olerast.suflyor.QUEUE") {
            if (backStack.lastOrNull() is Screen.Editor) return
            backStack.clear()
            backStack.add(Screen.Library)
            app.scripts.chooseQueue = true
            return
        }
        // Relaunching the task from Recents replays the original share: do not import it a second time.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        if (intent.action == ACTION_SCRIPT) {
            if (backStack.lastOrNull() is Screen.Editor) return
            openFromShortcut(intent.getStringExtra(EXTRA_SCRIPT_ID))
            return
        }
        runCatching {
            when (intent.action) {
                Intent.ACTION_VIEW -> intent.data?.let(::importUri)
                Intent.ACTION_SEND -> {
                    val stream = if (Build.VERSION.SDK_INT >= 33) {
                        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                    }
                    val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                    when {
                        stream != null -> importUri(stream)
                        !text.isNullOrBlank() -> importText(
                            text,
                            intent.getStringExtra(Intent.EXTRA_SUBJECT) ?: getString(R.string.import_title_shared),
                        )
                        else -> toast(getString(R.string.import_nothing))
                    }
                }
            }
        }.onFailure { DiagLog.e("Couldn't accept data from another app", it) }
    }

    private fun importText(text: String, title: String) {
        importInBackground({ Imported.One(DocumentImporter.checkSize(DocumentImporter.fromPlainText(text, title))) })
    }

    /** One script from a document, or many from a backup archive. */
    private sealed interface Imported {
        data class One(val doc: ScriptDocument) : Imported
        /** A restored backup: the scripts are already written (in the background); the list only needs a refresh. */
        data class Many(val saved: Int, val skipped: Int, val duplicates: Int, val failed: Int) : Imported
    }

    private fun onImported(result: Imported) = when (result) {
        is Imported.One -> addScript(result.doc)
        is Imported.Many -> {
            app.scripts.refresh()
            DiagLog.i("Backup restored: ${result.saved} scripts, ${result.skipped} skipped, " +
                "${result.duplicates} duplicates, ${result.failed} write failures")
            toast(buildString {
                append(getString(R.string.backup_restored, result.saved))
                if (result.duplicates > 0) append(" ").append(getString(R.string.backup_duplicates, result.duplicates))
                if (result.skipped > 0) append(" ").append(getString(R.string.backup_skipped, result.skipped))
                if (result.failed > 0) append(" ").append(getString(R.string.backup_write_failed, result.failed))
            })
            backStack.clear()
            backStack.add(Screen.Library)
        }
    }

    /** Parsing can take a moment on a long text: never on the main thread. */
    private fun importInBackground(parse: () -> Imported) {
        Thread {
            val result = runCatching(parse)
            runOnUiThread {
                result.onSuccess(::onImported).onFailure {
                    if (it is ImportException) {
                        DiagLog.e("Import failed: ${it.error}")
                        toast(it.error.text(this))
                    } else {
                        DiagLog.e("Import failed: couldn't read the file", it)
                        val detail = it.message
                        toast(
                            if (detail != null) getString(R.string.import_error_read_failed, detail)
                            else getString(R.string.import_error_generic),
                        )
                    }
                }
            }
        }.start()
    }

    private fun addScript(doc: ScriptDocument) {
        val id = app.scripts.add(doc) ?: return
        openScript(id)
        DiagLog.i("Script: “${doc.title}” (${doc.format}), ${doc.paragraphs.size} paragraphs, ${app.scripts.model.spokenTokens} words")
    }

    private fun importUri(uri: Uri) {
        // Only documents handed over by other apps. A file:// or android.resource:// URI from an intent would make
        // this app read with its own permissions — including its private files.
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) {
            toast(ImportError.CannotOpen.text(this))
            return
        }
        // A speech pack opened from the browser's downloads: installed, not imported as a script.
        if (queryName(uri)?.let { it.startsWith("suflyor-speech-") && it.endsWith(".zip") } == true) {
            installSpeechPack(uri)
            return
        }
        toast(getString(R.string.import_opening))
        val untitled = getString(R.string.common_untitled)
        importInBackground {
            val name = queryName(uri)
            val mime = contentResolver.getType(uri)
            val bytes = contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > DocumentImporter.MAX_BYTES) throw ImportException(ImportError.FileTooBig(DocumentImporter.MAX_MB))
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            } ?: throw ImportException(ImportError.CannotOpen)
            if (ScriptArchive.isArchive(bytes)) {
                // A backup: every script inside that parses and fits; the rest is counted, not fatal. Writing up to
                // hundreds of files happens here, off the main thread.
                val contents = ScriptArchive.read(bytes)
                val docs = contents.entries.mapNotNull { e ->
                    runCatching {
                        DocumentImporter.checkSize(
                            MarkdownImporter.parse(e.text, e.title.ifBlank { untitled })
                                .copy(speechLang = e.speechLang?.takeIf { SpeechLang.fromCode(it) != null }),
                        )
                    }.getOrNull()?.takeIf { !it.isEmpty }
                }
                if (docs.isEmpty()) throw ImportException(ImportError.NoText)
                val restored = app.scripts.writeAll(docs)
                Imported.Many(
                    saved = restored.saved,
                    skipped = contents.entries.size - docs.size + contents.dropped,
                    duplicates = restored.duplicates,
                    failed = restored.failed,
                )
            } else {
                Imported.One(DocumentImporter.import(bytes, name, mime, untitled) { b, t -> PdfTextExtractor.extract(this, b, t) })
            }
        }
    }

    /**
     * Copies a downloaded speech pack into the app (see SpeechPacks.install): the file is checked against the
     * catalog in the APK before anything is unpacked. A pack of the current script's language is loaded at once.
     */
    private fun installSpeechPack(uri: Uri) {
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) {
            toast(ImportError.CannotOpen.text(this))
            return
        }
        installSpeechPackFrom({ read -> getString(R.string.settings_pack_installing, Formatter.formatShortFileSize(this, read)) }) {
            contentResolver.openInputStream(uri)
        }
    }

    /**
     * Online build only: the pack comes straight from GitHub Releases into the same check as a picked file, so the hash
     * in the APK's catalog still decides what gets installed.
     */
    private fun downloadSpeechPack(pack: SpeechPack) {
        if (!BuildConfig.NETWORK) return
        DiagLog.i("Speech pack ${pack.lang.code}: downloading")
        val total = Formatter.formatShortFileSize(this, pack.bytes)
        installSpeechPackFrom({ read -> getString(R.string.settings_pack_downloading, Formatter.formatShortFileSize(this, read), total) }) {
            // Never more than the catalog's size: a longer answer is cut off, and its hash wouldn't match anyway.
            Http.open(SpeechPacks.downloadUrl(pack), maxBytes = pack.bytes).stream
        }
    }

    /** Runs [open] and the install off the main thread; [progress] turns the bytes read into the button's text. */
    private fun installSpeechPackFrom(progress: (Long) -> String, open: () -> InputStream?) {
        if (SpeechPackUi.busy) return
        SpeechPackUi.installing = progress(0)
        Thread {
            val input = runCatching { open() ?: error("can't open the file") }
                .onFailure { DiagLog.e("Cannot open speech pack", it) }.getOrNull()
            val result = if (input == null) SpeechPacks.InstallResult.CannotOpen else {
                SpeechPacks.install(this, input) { read ->
                    runOnUiThread { SpeechPackUi.installing = progress(read) }
                }
            }
            runOnUiThread {
                SpeechPackUi.installing = null
                SpeechPackUi.version++
                com.olerast.suflyor.overlay.ShootWidget.schedule()
                when (result) {
                    is SpeechPacks.InstallResult.Installed -> {
                        DiagLog.i("Speech pack installed: ${result.pack.lang.code} v${result.pack.version}")
                        toast(getString(R.string.pack_installed, result.pack.lang.label))
                        app.engine.onRecognizerSettingChanged()
                    }
                    SpeechPacks.InstallResult.UnknownFile -> {
                        DiagLog.i("Speech pack refused: not in the catalog")
                        toast(getString(R.string.pack_unknown_file))
                    }
                    is SpeechPacks.InstallResult.NoSpace -> toast(getString(R.string.pack_no_space, Formatter.formatShortFileSize(this, result.needBytes)))
                    SpeechPacks.InstallResult.CannotOpen -> toast(getString(R.string.pack_cannot_open))
                    SpeechPacks.InstallResult.BadContents -> toast(getString(R.string.pack_bad_contents))
                    SpeechPacks.InstallResult.ReadWriteFailed -> toast(getString(R.string.pack_read_write_failed))
                    SpeechPacks.InstallResult.MoveFailed -> toast(getString(R.string.pack_move_failed))
                }
            }
        }.start()
    }

    private fun pickArchive() = pickFile.launch(arrayOf("application/zip", "application/octet-stream"))

    private fun archiveName() = "suflyor-scripts-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".zip"

    private fun writeArchive(uri: Uri) {
        // Read on the main thread, where scripts are saved: a save in the middle of the read can't be lost.
        val scripts = app.scripts.allDocuments().map { ScriptArchive.Entry(it.title, it.toEditableText(), it.speechLang) }
        Thread {
            val result = runCatching {
                // "wt": some providers don't truncate on "w", and an older, longer zip would leave a broken tail.
                contentResolver.openOutputStream(uri, "wt")?.use { ScriptArchive.write(scripts, it) } ?: error("no output stream")
                scripts.size
            }
            runOnUiThread {
                result.onSuccess {
                    DiagLog.i("Backup saved: $it scripts")
                    toast(getString(R.string.backup_saved, it))
                }.onFailure {
                    DiagLog.e("Backup failed", it)
                    toast(getString(R.string.backup_failed, it.message ?: it.javaClass.simpleName))
                }
            }
        }.start()
    }

    private fun shareScript(id: String) {
        val doc = app.scripts.documentOf(id) ?: return
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, doc.title)
            .putExtra(Intent.EXTRA_TEXT, doc.toEditableText())
        startActivity(Intent.createChooser(send, getString(R.string.script_share_title)))
    }

    private fun queryName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment

    private fun importClipboard() {
        val cm = getSystemService(ClipboardManager::class.java)
        val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
        if (text.isNullOrBlank()) {
            toast(getString(R.string.import_clipboard_empty))
            return
        }
        importText(text, getString(R.string.import_title_clipboard))
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    companion object {
        private const val KEY_BACK_STACK = "backStack"
        private const val EXTRA_SCREENSHOT_SCREEN = "screenshot_screen"
        private const val EXTRA_SCREENSHOT_READY = "screenshot_ready"
        private const val ACTION_SCRIPT = "com.olerast.suflyor.SCRIPT"
        private const val EXTRA_SCRIPT_ID = "script_id"

        /** PDF is offered in the picker only where the platform can extract its text. */
        private val MIME_TYPES: Array<String>
            get() = listOfNotNull(
                "text/*",
                "application/x-subrip", "text/vtt",
                "application/pdf".takeIf { PdfTextExtractor.isSupported() },
                "application/rtf", "application/msword",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.oasis.opendocument.text", "application/zip", "application/octet-stream",
            ).toTypedArray()
    }
}
