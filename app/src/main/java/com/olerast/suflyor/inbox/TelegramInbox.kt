package com.olerast.suflyor.inbox

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.core.net.toUri
import com.olerast.suflyor.App
import com.olerast.suflyor.BuildConfig
import com.olerast.suflyor.R
import com.olerast.suflyor.diag.DiagLog
import com.olerast.suflyor.doc.DocumentImporter
import com.olerast.suflyor.doc.ImportException
import com.olerast.suflyor.doc.PdfTextExtractor
import com.olerast.suflyor.doc.ScriptDocument
import com.olerast.suflyor.net.Http
import com.olerast.suflyor.session.SessionEngine
import com.olerast.suflyor.ui.text
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection

/** Where the Telegram page of Settings is. */
sealed interface InboxState {
    data object Off : InboxState
    data object Working : InboxState
    data class Linking(val link: InboxProtocol.Link, val until: Long) : InboxState
    data class Linked(val telegram: String) : InboxState
}

/** What went wrong last, shown under the state in words of the app's language. */
enum class InboxProblem { OFFLINE, SERVER, BUSY, UNLINKED }

/** An answer of the bot's server other than the expected one. */
class InboxHttpError(val code: Int) : IOException("HTTP $code")

/**
 * Online build only: scripts sent to @suflyorbot in Telegram come into the library. Nothing happens until the user taps
 * "Connect"; after that, the app asks the bot's server for new scripts while it is open (a long poll, so a script
 * shows up within a second or two). A periodic worker can also fetch once while the app is closed.
 *
 * A taken script is confirmed to the server, which then deletes it. Files are imported by the same importers as a
 * file opened from another app.
 */
object TelegramInbox {
    var state by mutableStateOf<InboxState>(InboxState.Off)
        private set
    /** The last connection problem, shown under the state; cleared by the next success. */
    var problem by mutableStateOf<InboxProblem?>(null)
        private set

    private const val PREFS = "telegram"
    private const val KEY_TOKEN = "token"
    private const val KEY_NAME = "telegram"
    private const val KEY_SEEN = "seen"
    private const val KNOWN_PREFIX = "o:"
    private const val POLL_SECONDS = 25
    /** An empty answer that came back sooner than this (the server is busy) is followed by a pause of this length. */
    private const val MIN_POLL_MS = 2_000L
    private const val MAX_JSON = 256L * 1024
    private val MAX_ITEM = DocumentImporter.MAX_BYTES.toLong() + 1024

    private val main = Handler(Looper.getMainLooper())
    private val commands = Executors.newSingleThreadExecutor()
    /** The application context, through App: a Context in a field of an object is what lint can't tell from a leak. */
    private val app: Context get() = App.instance

    @Volatile private var loop: Thread? = null
    @Volatile private var foreground = false
    private val openCall = AtomicReference<HttpsURLConnection?>(null)

    private val prefs get() = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val token get() = prefs.getString(KEY_TOKEN, null)

    internal var editingId: String? = null

    var background: Boolean
        get() = prefs.getBoolean("background", false)
        set(value) {
            prefs.edit { putBoolean("background", value) }
            InboxSchedule.update(value && state is InboxState.Linked)
        }

    fun checkBackground(names: MutableList<String>) {
        val saved = token ?: return
        if (!foreground && background && state is InboxState.Linked) takeScripts(saved, names)
    }

    fun init() {
        if (!BuildConfig.NETWORK) return
        val name = prefs.getString(KEY_NAME, null)
        state = if (token != null && name != null) InboxState.Linked(name) else InboxState.Off
        if (state is InboxState.Linked && background) InboxSchedule.update(true)
    }

    /** The app came to the front: look for new scripts and keep looking while it stays there. */
    fun onForeground() {
        if (!BuildConfig.NETWORK) return
        foreground = true
        // A token without a name: Android closed the app while the person was in Telegram pressing Start. The server
        // may have linked this phone meanwhile; asking it keeps the phone from being linked a second time.
        if (state == InboxState.Off && token != null && prefs.getString(KEY_NAME, null) == null) {
            commands.execute { runCatching { checkLink() } }
        }
        startLoop()
    }

    /** Asks the server whether this phone's token is linked; saves the name if so, forgets a token it doesn't know. */
    private fun checkLink(): Boolean {
        val saved = token ?: return false
        val r = Http.call("GET", "${InboxProtocol.BASE}/devices/me", MAX_JSON, token = saved)
        if (r.code == 401) {
            main.post { forget() }
            return false
        }
        if (r.code != 200) return false
        val info = InboxProtocol.device(String(r.body))
        if (!info.linked) return false
        linked(info.telegram)
        return true
    }

    private fun linked(telegram: String?) {
        val name = telegram ?: "Telegram"
        prefs.edit { putString(KEY_NAME, name) }
        DiagLog.i("Telegram: connected")
        main.post {
            problem = null
            state = InboxState.Linked(name)
            InboxSchedule.update(background)
            startLoop()
        }
    }

    fun onBackground() {
        foreground = false
        openCall.getAndSet(null)?.disconnect()
    }

    /** Sends each text to the linked chat, in order, and says once how it went. */
    fun send(texts: List<String>) {
        if (!BuildConfig.NETWORK || state !is InboxState.Linked || texts.isEmpty()) return
        val saved = token ?: return
        commands.execute {
            val result = runCatching {
                for (text in texts) {
                    if (saved != token) throw InboxHttpError(401)
                    val code = Http.call("POST", "${InboxProtocol.BASE}/send", MAX_JSON, token = saved,
                        json = JSONObject().put("text", text).toString()).code
                    if (code != 204) throw InboxHttpError(code)
                }
            }
            toast(app.getString(sendMessage(result.exceptionOrNull())))
        }
    }

    private fun sendMessage(error: Throwable?): Int = when {
        error == null -> R.string.chat_sent
        error is InboxHttpError && (error.code == 401 || error.code == 403) -> R.string.telegram_unlinked
        error is InboxHttpError && error.code == 429 -> R.string.telegram_busy
        error is InboxHttpError -> R.string.telegram_send_rejected
        else -> R.string.telegram_offline
    }

    /** Asks the server for a link and opens Telegram on it; the bot then links this phone on /start. */
    fun connect(context: Context) {
        if (!BuildConfig.NETWORK || state is InboxState.Working) return
        val current = state
        if (current is InboxState.Linking && current.until > System.currentTimeMillis()) {
            openTelegram(context, current.link)
            return
        }
        state = InboxState.Working
        commands.execute {
            runCatching {
                val saved = token
                val reply = if (saved != null) {
                    Http.call("POST", "${InboxProtocol.BASE}/devices/me/link", MAX_JSON, token = saved)
                } else null
                // already linked: the Start in Telegram went through while Android had closed the app
                if (reply?.code == 409 && checkLink()) return@execute
                val (newToken, body) = when {
                    reply != null && reply.code == 200 -> saved to reply.body
                    else -> {
                        val created = Http.call(
                            "POST", "${InboxProtocol.BASE}/devices", MAX_JSON,
                            json = JSONObject().put("model", Build.MODEL).toString(),
                        )
                        if (created.code != 201) throw InboxHttpError(created.code)
                        val text = String(created.body)
                        (InboxProtocol.token(text) ?: throw IOException("no token")) to created.body
                    }
                }
                val info = InboxProtocol.device(String(body))
                val link = info.link ?: throw IOException("no link")
                prefs.edit { putString(KEY_TOKEN, newToken); remove(KEY_NAME) }
                link
            }.onSuccess { link ->
                main.post {
                    problem = null
                    state = InboxState.Linking(link, System.currentTimeMillis() + link.expiresInSec * 1000L)
                    openTelegram(context, link)
                    startLoop()
                }
            }.onFailure { fail(it, InboxState.Off) }
        }
    }

    fun disconnect() {
        val saved = token ?: return
        state = InboxState.Working
        commands.execute {
            // The server forgets the phone; if it can't be reached now, the phone still forgets the server, and the
            // server drops a phone that hasn't called for 90 days.
            runCatching { Http.call("DELETE", "${InboxProtocol.BASE}/devices/me", MAX_JSON, token = saved) }
                .onFailure { DiagLog.e("Telegram: couldn't tell the server about the disconnect (${it.javaClass.simpleName})") }
            main.post { forget() }
        }
    }

    private fun forget(reason: InboxProblem? = null) {
        InboxSchedule.update(false)
        prefs.edit { clear() }
        problem = reason
        state = InboxState.Off
        openCall.getAndSet(null)?.disconnect()
    }

    private fun openTelegram(context: Context, link: InboxProtocol.Link) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, link.url.toUri())) }
            .onFailure { Toast.makeText(context, link.url, Toast.LENGTH_LONG).show() }
    }

    private fun fail(e: Throwable, next: InboxState) {
        DiagLog.e("Telegram: ${e.javaClass.simpleName}: ${e.message}")
        main.post {
            problem = problemOf(e)
            state = next
        }
    }

    private fun problemOf(e: Throwable): InboxProblem = when {
        e is UnknownHostException || e is ConnectException || e is NoRouteToHostException -> InboxProblem.OFFLINE
        e is InboxHttpError && e.code == 429 -> InboxProblem.BUSY
        else -> InboxProblem.SERVER
    }

    // ---- the loop: waits for the link, then for scripts ----------------------------------------------------------

    private fun startLoop() {
        if (loop?.isAlive == true || !foreground || token == null) return
        loop = Thread({ runLoop() }, "telegram-inbox").apply { isDaemon = true; start() }
    }

    private fun runLoop() {
        var backoff = 2_000L
        while (foreground) {
            val saved = token ?: return
            val s = state
            try {
                when {
                    s is InboxState.Linking -> waitForLink(saved, s)
                    s is InboxState.Linked -> takeScripts(saved)
                    else -> return
                }
                backoff = 2_000L
                if (problem != null) main.post { problem = null }
            } catch (e: Exception) {
                // IOException from the network, JSONException from a broken answer: wait and try again
                if (!foreground || e is InterruptedException) return
                DiagLog.e("Telegram: ${e.javaClass.simpleName}: ${e.message}")
                val p = problemOf(e)
                main.post { problem = p }
                Thread.sleep(backoff)
                backoff = (backoff * 2).coerceAtMost(60_000L)
            }
        }
    }

    private fun get(path: String, saved: String, wait: Int = 0, max: Long = MAX_JSON): Http.Reply = Http.call(
        "GET", "${InboxProtocol.BASE}$path", max, token = saved,
        readTimeoutMs = (wait + 20) * 1000, onOpen = { openCall.set(it) },
    ).also { openCall.set(null) }

    private fun waitForLink(saved: String, s: InboxState.Linking) {
        if (s.until < System.currentTimeMillis()) {
            main.post { if (state == s) state = InboxState.Off }
            return
        }
        val r = get("/devices/me?wait=$POLL_SECONDS", saved, POLL_SECONDS)
        if (r.code == 401) { main.post { forget() }; return }
        if (r.code != 200) throw InboxHttpError(r.code)
        val info = InboxProtocol.device(String(r.body))
        if (info.linked) linked(info.telegram)
    }

    @Synchronized
    private fun takeScripts(saved: String, names: MutableList<String>? = null) {
        if (names != null && (foreground || !background || saved != token)) return
        val started = System.currentTimeMillis()
        val wait = if (names == null) POLL_SECONDS else 0
        val r = get("/inbox?wait=$wait&commands=1", saved, wait)
        when (r.code) {
            200 -> {}
            // disconnected in the bot (/devices or a block), or by the server after 90 days
            401, 403 -> {
                DiagLog.i("Telegram: the server no longer knows this phone")
                main.post { forget(InboxProblem.UNLINKED) }
                return
            }
            else -> throw InboxHttpError(r.code)
        }
        val items = InboxProtocol.inbox(String(r.body))
        if (items.isEmpty()) {
            val early = MIN_POLL_MS - (System.currentTimeMillis() - started)
            if (early > 0) Thread.sleep(early)
        }
        for (item in items) {
            if (saved != token || (if (names == null) !foreground else !background || foreground)) return
            val failure = if (item.kind == "delete") {
                var busy = false
                onMain {
                    if (token != saved) return@onMain
                    val key = KNOWN_PREFIX + item.origin
                    val known = InboxProtocol.Known.decode(prefs.getString(key, null)) ?: return@onMain
                    val scripts = App.instance.scripts
                    val doc = scripts.documentOf(known.scriptId) ?: return@onMain
                    if (!InboxProtocol.canRemove(known, item.revision, doc)) return@onMain
                    busy = editingId == known.scriptId ||
                        (scripts.currentId == known.scriptId && App.instance.engine.state.mode != SessionEngine.Mode.IDLE)
                    if (!busy) {
                        scripts.delete(known.scriptId)
                        prefs.edit { remove(key); remove("snapshot:" + item.origin) }
                    }
                }
                if (busy) {
                    Thread.sleep(MIN_POLL_MS)
                    continue
                }
                null
            } else if (item.id !in seen()) take(saved, item, names) else null
            // a file that didn't open is confirmed too, so that it doesn't come back; the bot says why under it
            val ack = Http.call(
                "POST", "${InboxProtocol.BASE}/items/${item.id}/ack", MAX_JSON, token = saved,
                json = failure?.let { JSONObject().put("ok", false).put("error", it).toString() },
            )
            if (ack.code != 204) throw InboxHttpError(ack.code)
        }
    }

    /**
     * Downloads, imports and saves one script. Null when it went in; otherwise why it couldn't be imported, in the
     * words of the server's API (the error is also shown here).
     */
    private fun take(saved: String, item: InboxProtocol.Item, names: MutableList<String>?): String? {
        val r = get("/items/${item.id}", saved, max = MAX_ITEM)
        if (r.code != 200) throw InboxHttpError(r.code)
        val doc = runCatching { parse(item, r.body) }.getOrElse {
            val detail = if (it is ImportException) it.error.text(app) else (it.message ?: it.javaClass.simpleName)
            // ImportError reads in plain English; another exception's class name is shortened by R8 in release builds
            val why = if (it is ImportException) it.error.toString() else it.javaClass.name
            DiagLog.e("Telegram: script didn't import (${item.kind}, ${item.filename?.substringAfterLast('.') ?: "text"}: $why)")
            toast(app.getString(R.string.telegram_import_failed, item.title, detail))
            remember(item.id)
            return InboxProtocol.failure(it)
        }
        var stored = false
        onMain { if (saved == token) stored = save(item, doc, names) }
        if (!stored || saved != token) throw IOException("Inbox write interrupted")
        remember(item.id)
        return null
    }

    private fun parse(item: InboxProtocol.Item, body: ByteArray): ScriptDocument {
        val untitled = app.getString(R.string.common_untitled)
        val title = item.title.ifBlank { untitled }
        return if (item.isText) {
            DocumentImporter.checkSize(DocumentImporter.fromPlainText(String(body, Charsets.UTF_8), title))
                .copy(format = ScriptDocument.FORMAT_TELEGRAM)
        } else {
            DocumentImporter.import(body, item.filename, null, untitled) { b, t -> PdfTextExtractor.extract(app, b, t) }
                .copy(title = title)
        }
    }

    private fun save(item: InboxProtocol.Item, doc: ScriptDocument, names: MutableList<String>?): Boolean {
        val scripts = App.instance.scripts
        val known = InboxProtocol.Known.decode(prefs.getString(KNOWN_PREFIX + item.origin, null))
        var action = InboxProtocol.decide(known, item.revision, known?.let { scripts.documentOf(it.scriptId) })
        // the script being read right now isn't changed under the reader: the new version comes next to it
        if (action is InboxProtocol.Action.Replace && (action.scriptId == editingId ||
            (action.scriptId == scripts.currentId && App.instance.engine.state.mode != SessionEngine.Mode.IDLE))
        ) action = InboxProtocol.Action.Add
        val id = when (action) {
            InboxProtocol.Action.Skip -> return true
            InboxProtocol.Action.Add -> scripts.add(doc, select = false) ?: return false
            is InboxProtocol.Action.Replace -> {
                val old = scripts.documentOf(action.scriptId)
                val updated = doc.copy(title = old?.title ?: doc.title, speechLang = old?.speechLang)
                if (!scripts.update(action.scriptId, updated)) return false
                action.scriptId
            }
        }
        val written = scripts.documentOf(id) ?: doc
        prefs.edit {
            putString(KNOWN_PREFIX + item.origin, InboxProtocol.Known(id, item.revision, InboxProtocol.fingerprint(written)).encode())
            remove("snapshot:" + item.origin)
        }
        DiagLog.i("Telegram: script received (${item.kind}, revision ${item.revision})")
        if (names == null) toast(app.getString(R.string.telegram_received, doc.title)) else names.add(doc.title)
        return true
    }

    /** Ids taken but maybe not confirmed (the confirmation failed): not imported twice. */
    private fun seen(): List<String> = prefs.getString(KEY_SEEN, "").orEmpty().split(',').filter { it.isNotEmpty() }

    private fun remember(id: String) {
        val ids = (seen() + id).takeLast(100)
        prefs.edit { putString(KEY_SEEN, ids.joinToString(",")) }
    }

    private fun toast(text: String) = main.post { Toast.makeText(app, text, Toast.LENGTH_LONG).show() }

    private fun onMain(block: () -> Unit) {
        val done = CountDownLatch(1)
        main.post { try { block() } finally { done.countDown() } }
        done.await()
    }
}
