package com.olerast.suflyor.inbox

import com.olerast.suflyor.doc.ImportError
import com.olerast.suflyor.doc.ImportException
import org.json.JSONObject
import java.security.MessageDigest
import com.olerast.suflyor.doc.ScriptDocument

/** What the bot's server says (see server/README.md), parsed without Android, so it is unit-tested. */
object InboxProtocol {
    const val BASE = "https://suflyor.olerast.com/v1"

    /** The link a phone gets to connect: a t.me deep link and the 6-character code for /link. */
    data class Link(val url: String, val short: String, val expiresInSec: Int)

    data class DeviceInfo(val linked: Boolean, val telegram: String?, val link: Link?)

    data class Item(
        val id: String,
        val origin: String,
        val revision: Int,
        val kind: String,
        val title: String,
        val filename: String?,
        val size: Long,
    ) {
        val isText get() = kind == "text"
    }

    private val ID = Regex("[A-Za-z0-9_-]{8,64}")
    private val SHORT = Regex("[A-Z0-9]{6}")
    private const val BOT_LINK = "https://t.me/"

    /** The reason sent with the confirmation of a file that didn't import; the bot shows it under the file. */
    fun failure(e: Throwable): String = when ((e as? ImportException)?.error) {
        is ImportError.TextTooLong, ImportError.PastedTextTooLong, ImportError.TextFileTooBig -> "too_long"
        ImportError.NoText, ImportError.PdfNoTextLayer, ImportError.EmptyFile -> "no_text"
        ImportError.PdfUnsupported -> "pdf_unsupported"
        ImportError.PdfPassword, ImportError.EncryptedOffice -> "password"
        ImportError.LegacyDoc, ImportError.NotText, ImportError.UnknownZip, ImportError.NotRtf, ImportError.NotDocx,
        ImportError.NotOdt -> "unsupported"
        else -> "other"
    }

    fun device(json: String): DeviceInfo {
        val o = JSONObject(json)
        val link = o.optJSONObject("link")?.let { l ->
            val url = l.optString("url")
            val short = l.optString("short")
            // Only a Telegram link opens from here: this URL goes to startActivity.
            if (url.startsWith(BOT_LINK) && SHORT.matches(short)) Link(url, short, l.optInt("expires_in")) else null
        }
        return DeviceInfo(o.optBoolean("linked"), o.optString("telegram").takeIf { it.isNotBlank() }?.take(64), link)
    }

    fun token(json: String): String? = JSONObject(json).optString("token").takeIf { it.length in 20..100 }

    fun inbox(json: String): List<Item> {
        val arr = JSONObject(json).optJSONArray("items") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val id = o.optString("id")
            val origin = o.optString("origin")
            val kind = o.optString("kind")
            if (!ID.matches(id) || !ID.matches(origin) || kind !in setOf("text", "file", "delete")) return@mapNotNull null
            if (kind == "delete" && o.optInt("revision", 0) <= 0) return@mapNotNull null
            Item(
                id = id,
                origin = origin,
                revision = o.optInt("revision", 1),
                kind = kind,
                title = o.optString("title").trim().take(200),
                filename = o.optString("filename").takeIf { it.isNotBlank() && !o.isNull("filename") }
                    ?.substringAfterLast('/')?.substringAfterLast('\\')?.take(120),
                size = o.optLong("size"),
            )
        }
    }

    /** A script this phone already took from the bot: which library entry it became and what its text was then. */
    data class Known(val scriptId: String, val revision: Int, val textHash: String) {
        fun encode() = "$scriptId|$revision|$textHash"

        companion object {
            fun decode(s: String?): Known? {
                val p = s?.split('|') ?: return null
                return if (p.size == 3) p[1].toIntOrNull()?.let { Known(p[0], it, p[2]) } else null
            }
        }
    }

    sealed interface Action {
        data object Add : Action
        data class Replace(val scriptId: String) : Action
        data object Skip : Action
    }

    /**
     * A new revision of a script edited in the bot chat replaces the copy on the phone, unless that copy was edited
     * here since: then the new text comes as a separate script and nothing written on the phone is lost.
     * @param currentHash hash of the library entry's text now, or null when it was deleted.
     */
    /** [current] is the library's copy of the script, null when it was deleted on the phone. */
    fun decide(known: Known?, revision: Int, current: ScriptDocument?): Action = when {
        known == null -> Action.Add
        revision <= known.revision -> Action.Skip
        current == null -> Action.Add
        unchanged(known, current) -> Action.Replace(known.scriptId)
        else -> Action.Add
    }

    /**
     * Scripts taken by 0.25 remember a hash of their text only. Such a copy is still replaced when its text is
     * untouched, as it was then, so an edited Telegram message doesn't leave a second copy after the update; removal
     * needs the full fingerprint (see [canRemove]).
     */
    private fun unchanged(known: Known, current: ScriptDocument) =
        if (known.textHash.startsWith("v2:")) known.textHash == fingerprint(current)
        else known.textHash == hash(current.paragraphs.joinToString("\n") { it.text })

    // Length-prefixed fields keep arbitrary script text distinct from structure. Old text-only
    // signatures deliberately never authorize a destructive operation.
    fun fingerprint(doc: ScriptDocument): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fun field(value: String) {
            val bytes = value.toByteArray()
            digest.update(("${bytes.size}:").toByteArray())
            digest.update(bytes)
        }
        field(doc.title)
        field(doc.format)
        field(doc.speechLang.orEmpty())
        for (paragraph in doc.paragraphs) {
            field(paragraph.kind.name)
            field(paragraph.text)
            field(paragraph.emphasis.joinToString(",") { "${it.first}:${it.last}" })
        }
        return "v2:" + digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun canRemove(known: Known, revision: Int, doc: ScriptDocument) =
        known.revision == revision && known.textHash == fingerprint(doc)

    fun hash(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
}
