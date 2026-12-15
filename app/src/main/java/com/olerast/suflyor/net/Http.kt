package com.olerast.suflyor.net

import com.olerast.suflyor.BuildConfig
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * The online build's only way out, over HTTPS:
 * - GET requests to GitHub, made when the user taps "Download" next to a speech pack or "Check for updates" (no
 *   account, no identifiers; the User-Agent names the app version, which GitHub's API asks for);
 * - calls to the Telegram bot's server ([INBOX_HOST]) after the user tapped "Connect" on the Telegram settings page,
 *   and only while the app is open. They carry the token the server gave this phone, nothing else identifies it.
 * The full build has no internet permission, and [open] and [call] refuse there before Android would.
 *
 * What it guards against:
 * - another server: every request and every redirect goes only to [allowed] hosts, over HTTPS with Android's own
 *   certificate checks (no cleartext, no user-added CAs: res/xml/network_security_config.xml of the online build);
 * - an endless or oversized answer: reading stops after `maxBytes`, so a broken or hostile server can't fill
 *   the storage or the memory.
 * What the downloaded bytes are worth is decided by their callers: speech packs by the SHA-256 list inside the APK,
 * updates by the release's checksums and by the APK's signing certificate, scripts from Telegram by the same
 * importers as any file the user opens.
 */
object Http {
    /** The server of @suflyorbot (server/ in this repository). */
    const val INBOX_HOST = "suflyor.olerast.com"
    /**
     * GitHub's site and API, and the two hosts its release downloads redirect to. Not the rest of
     * githubusercontent.com: raw.githubusercontent.com serves any repository's files, a copycat's included.
     */
    private val HOSTS = setOf(
        "github.com", "api.github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com", INBOX_HOST,
    )

    internal fun allowed(url: URL): Boolean =
        url.protocol == "https" && url.host.lowercase() in HOSTS && (url.port == -1 || url.port == 443) && url.userInfo == null

    /** A response body and its length in bytes (-1 when the server doesn't say). Close [stream] when done. */
    class Body(val stream: InputStream, val length: Long)

    /**
     * Opens [url] and follows up to five redirects, each one checked against [allowed]; a redirect anywhere else is
     * refused. The body ends with an IOException past [maxBytes], and a declared length above it is refused at once.
     * @throws IOException on a refused host, a network error or an HTTP status other than 200.
     */
    fun open(url: String, maxBytes: Long, accept: String? = null): Body {
        if (!BuildConfig.NETWORK) throw IOException("this build has no network access")
        var target = URL(url)
        repeat(6) {
            if (!allowed(target)) throw IOException("refused to connect to ${target.host}")
            val c = target.openConnection() as HttpsURLConnection
            c.instanceFollowRedirects = false
            c.useCaches = false
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", "Suflyor/${BuildConfig.VERSION_NAME}")
            if (accept != null) c.setRequestProperty("Accept", accept)
            val code = c.responseCode
            if (code in 300..399) {
                val location = c.getHeaderField("Location") ?: throw IOException("HTTP $code without a location")
                c.disconnect()
                target = URL(target, location)
                return@repeat
            }
            if (code != 200) {
                c.disconnect()
                throw IOException("HTTP $code")
            }
            val length = c.contentLengthLong
            if (length > maxBytes) {
                c.disconnect()
                throw IOException("the file is larger than expected")
            }
            return Body(Limited(c.inputStream, maxBytes), length)
        }
        throw IOException("too many redirects")
    }

    /** A status code and a body read up to its limit. */
    class Reply(val code: Int, val body: ByteArray)

    /**
     * One API call to an [allowed] host. Redirects are not followed: the bot's API never sends them. The connection is
     * handed to [onOpen] before the call blocks, so a caller can cut a long poll short with `disconnect()`.
     * @throws IOException on a refused host, a network error or a body longer than [maxBytes].
     */
    fun call(
        method: String,
        url: String,
        maxBytes: Long,
        token: String? = null,
        json: String? = null,
        readTimeoutMs: Int = 30_000,
        onOpen: (HttpsURLConnection) -> Unit = {},
    ): Reply {
        if (!BuildConfig.NETWORK) throw IOException("this build has no network access")
        val target = URL(url)
        if (!allowed(target)) throw IOException("refused to connect to ${target.host}")
        val c = target.openConnection() as HttpsURLConnection
        try {
            c.instanceFollowRedirects = false
            c.useCaches = false
            c.connectTimeout = 15_000
            c.readTimeout = readTimeoutMs
            c.requestMethod = method
            c.setRequestProperty("User-Agent", "Suflyor/${BuildConfig.VERSION_NAME}")
            c.setRequestProperty("Accept", "application/json")
            if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            onOpen(c)
            if (json != null) {
                val bytes = json.toByteArray()
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.setFixedLengthStreamingMode(bytes.size)
                c.outputStream.use { it.write(bytes) }
            }
            val code = c.responseCode
            val length = c.contentLengthLong
            if (length > maxBytes) throw IOException("the answer is larger than expected")
            val stream = (if (code >= 400) c.errorStream else c.inputStream) ?: return Reply(code, ByteArray(0))
            val body = Limited(stream, maxBytes).use { it.readBytes() }
            return Reply(code, body)
        } finally {
            c.disconnect()
        }
    }

    fun readText(url: String, maxBytes: Long, accept: String? = null): String =
        open(url, maxBytes, accept).stream.use { it.readBytes().decodeToString() }

    /** Fails once more than [max] bytes come through. */
    internal class Limited(input: InputStream, private val max: Long) : FilterInputStream(input) {
        private var count = 0L

        private fun counted(n: Int): Int {
            if (n > 0) {
                count += n
                if (count > max) throw IOException("the file is larger than expected")
            }
            return n
        }

        override fun read(): Int {
            val b = super.read()
            if (b >= 0) counted(1)
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int = counted(super.read(b, off, len))

        override fun skip(n: Long): Long = throw IOException("skip is not supported")
    }
}
