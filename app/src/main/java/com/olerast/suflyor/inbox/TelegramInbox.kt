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

/**
 * Lite build only: scripts sent to @suflyorbot in Telegram come into the library. Nothing happens until the user taps
 * "Connect"; after that, the app asks the bot's server for new scripts while it is open (a long poll, so a script
 * shows up within a second or two) and never in the background.
 *
 * A taken script is confirmed to the server, which then deletes it. Files are imported by the same importers as a
 * file opened from another app.
 */
object TelegramInbox {
    var state by mutableStateOf<InboxState>(InboxState.Off)
        private set
    /** The last connection problem, shown under the state; cleared by the next success. */
    var problem by mutableStateOf<String?>(null)
        private set

    private const val PREFS = "telegram"
    private const val KEY_TOKEN = "token"
    private const val KEY_NAME = "telegram"
    private const val KEY_SEEN = "seen"
    private const val KNOWN_PREFIX = "o:"
    private const val POLL_SECONDS = 25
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

    fun init() {
        if (!BuildConfig.NETWORK) return
        val name = prefs.getString(KEY_NAME, null)
        state = if (token != null && name != null) InboxState.Linked(name) else InboxState.Off
    }

    /** The app came to the front: look for new scripts and keep looking while it stays there. */
    fun onForeground() {
        if (!BuildConfig.NETWORK) return
        foreground = true
        startLoop()
    }

    fun onBackground() {
        foreground = false
        openCall.getAndSet(null)?.disconnect()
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
                val (newToken, body) = when {
                    reply != null && reply.code == 200 -> saved to reply.body
                    else -> {
                        val created = Http.call(
                            "POST", "${InboxProtocol.BASE}/devices", MAX_JSON,
                            json = JSONObject().put("model", Build.MODEL).toString(),
                        )
                        if (created.code != 201) throw IOException(httpError(created))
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

    private fun forget() {
        prefs.edit { clear() }
        problem = null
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
            problem = e.message ?: e.javaClass.simpleName
            state = next
        }
    }

    private fun httpError(r: Http.Reply) = "HTTP ${r.code}"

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
                main.post { problem = e.message ?: e.javaClass.simpleName }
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
        if (r.code != 200) throw IOException(httpError(r))
        val info = InboxProtocol.device(String(r.body))
        if (info.linked) {
            val name = info.telegram ?: "Telegram"
            prefs.edit { putString(KEY_NAME, name) }
            DiagLog.i("Telegram: connected")
            main.post { state = InboxState.Linked(name) }
        }
    }

    private fun takeScripts(saved: String) {
        val r = get("/inbox?wait=$POLL_SECONDS", saved, POLL_SECONDS)
        when (r.code) {
            200 -> {}
            // disconnected from the bot (/devices or a block), or by the server after 90 days
            401, 403 -> {
                DiagLog.i("Telegram: the server no longer knows this phone")
                main.post { forget() }
                return
            }
            else -> throw IOException(httpError(r))
        }
        for (item in InboxProtocol.inbox(String(r.body))) {
            if (!foreground) return
            if (item.id !in seen()) take(saved, item)
            val ack = Http.call("POST", "${InboxProtocol.BASE}/items/${item.id}/ack", MAX_JSON, token = saved)
            if (ack.code != 204) throw IOException(httpError(ack))
        }
    }

    /** Downloads, imports and saves one script; a script that can't be imported is reported and still confirmed. */
    private fun take(saved: String, item: InboxProtocol.Item) {
        val r = get("/items/${item.id}", saved, max = MAX_ITEM)
        if (r.code != 200) throw IOException(httpError(r))
        val doc = runCatching { parse(item, r.body) }.getOrElse {
            val detail = if (it is ImportException) it.error.text(app) else (it.message ?: it.javaClass.simpleName)
            DiagLog.e("Telegram: script didn't import (${it.javaClass.simpleName})")
            toast(app.getString(R.string.telegram_import_failed, item.title, detail))
            remember(item.id)
            return
        }
        onMain { save(item, doc) }
        remember(item.id)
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

    private fun save(item: InboxProtocol.Item, doc: ScriptDocument) {
        val scripts = App.instance.scripts
        val known = InboxProtocol.Known.decode(prefs.getString(KNOWN_PREFIX + item.origin, null))
        val currentHash = known?.let { k -> scripts.documentOf(k.scriptId)?.let { InboxProtocol.hash(textOf(it)) } }
        var action = InboxProtocol.decide(known, item.revision, currentHash)
        // the script being read right now isn't changed under the reader: the new version comes next to it
        if (action is InboxProtocol.Action.Replace && action.scriptId == scripts.currentId &&
            App.instance.engine.state.mode != SessionEngine.Mode.IDLE
        ) action = InboxProtocol.Action.Add
        val id = when (action) {
            InboxProtocol.Action.Skip -> return
            InboxProtocol.Action.Add -> scripts.add(doc, select = false) ?: return
            is InboxProtocol.Action.Replace -> {
                val old = scripts.documentOf(action.scriptId)
                val updated = doc.copy(title = old?.title ?: doc.title, speechLang = old?.speechLang)
                if (!scripts.update(action.scriptId, updated)) return
                action.scriptId
            }
        }
        val written = scripts.documentOf(id) ?: doc
        prefs.edit {
            putString(KNOWN_PREFIX + item.origin, InboxProtocol.Known(id, item.revision, InboxProtocol.hash(textOf(written))).encode())
        }
        DiagLog.i("Telegram: script received (${item.kind}, revision ${item.revision})")
        toast(app.getString(R.string.telegram_received, doc.title))
    }

    private fun textOf(doc: ScriptDocument) = doc.paragraphs.joinToString("\n") { it.text }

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
