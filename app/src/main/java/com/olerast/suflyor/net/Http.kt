package com.olerast.suflyor.net

import com.olerast.suflyor.BuildConfig
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * The lite build's only way out: HTTPS GET requests to GitHub, made when the user taps "Download" next to a speech pack
 * or "Check for updates". Nothing runs in the background and nothing is sent but the request itself (no account, no
 * identifiers; the User-Agent names the app version, which GitHub's API asks for). The full build has no internet
 * permission, and [open] refuses there before Android would.
 *
 * What it guards against:
 * - another server: every request and every redirect goes only to [allowed] hosts, over HTTPS with Android's own
 *   certificate checks (no cleartext, no user-added CAs: res/xml/network_security_config.xml of the lite build);
 * - an endless or oversized answer: [open] stops reading after `maxBytes`, so a broken or hostile server can't fill
 *   the storage or the memory.
 * What the downloaded bytes are worth is decided by their callers: speech packs by the SHA-256 list inside the APK,
 * updates by the release's checksums and by the APK's signing certificate.
 */
object Http {
    /**
     * GitHub's site and API, and the two hosts its release downloads redirect to. Not the rest of
     * githubusercontent.com: raw.githubusercontent.com serves any repository's files, a copycat's included.
     */
    private val HOSTS = setOf("github.com", "api.github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com")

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
