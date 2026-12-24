package com.olerast.suflyor.speech

import android.content.Context
import com.olerast.suflyor.BuildConfig
import com.olerast.suflyor.diag.DiagLog
import com.olerast.suflyor.script.SpeechLang
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/**
 * One downloadable speech pack: a zip with a streaming model for one language, for sherpa-onnx or tinyasr (see [AsrEngines]).
 * @param sha256 of the zip file; the app installs only files whose hash is in [SpeechPacks.catalog].
 */
data class SpeechPack(
    val lang: SpeechLang,
    val version: Int,
    val fileName: String,
    val bytes: Long,
    val sha256: String,
    val model: String,
    val license: String,
    /** GitHub release that holds the file: published releases are immutable, so new packs go to a new one. */
    val releaseTag: String,
)

/** The model of a speech pack is missing: the session runs without voice following until it is installed. */
class SpeechPackMissing(val lang: SpeechLang) : IllegalStateException("speech pack ${lang.code} is not installed")

/**
 * Speech packs from GitHub Releases. The full build has no internet permission, so the browser downloads a pack and
 * the user picks the file (or opens it with Suflyor); the online build downloads it itself on a tap (net/Http.kt).
 * Either way the file is accepted only if its SHA-256 is in [catalog], which ships
 * inside the signed APK: a pack can't be swapped on the way, and any other file is refused before it is unpacked.
 * Installed packs live in filesDir/speech/<code>/ with the manifest.json of the zip.
 */
object SpeechPacks {
    private const val BASE_URL = "https://github.com/olerast67/voice-teleprompter-android/releases/download/"

    /** Every pack this version accepts; tools/speech-packs/build.py writes SpeechPackCatalog. */
    val catalog: List<SpeechPack> = SpeechPackCatalog.PACKS

    fun forLang(lang: SpeechLang): SpeechPack? = catalog.firstOrNull { it.lang == lang }

    fun downloadUrl(pack: SpeechPack): String = BASE_URL + pack.releaseTag + "/" + pack.fileName

    /** The model is inside this APK: Russian, English and Turkish in the offline build, nothing in the online one. */
    fun isBundled(lang: SpeechLang): Boolean = BuildConfig.BUNDLED_MODELS && lang.rules == null

    /** Voice following in [lang] needs a pack from [catalog]. */
    fun needsPack(lang: SpeechLang): Boolean = !isBundled(lang)

    /** The packs this build offers on the settings screen: in the online build, all ten languages. */
    val offered: List<SpeechPack>
        get() = catalog.filter { needsPack(it.lang) }.sortedBy { it.lang.ordinal }

    /** At least one language can follow the voice: always in the offline build; in the online one, once a pack is in. */
    fun hasAnyModel(context: Context): Boolean = BuildConfig.BUNDLED_MODELS || catalog.any { isInstalled(context, it.lang) }

    private fun root(context: Context) = File(context.filesDir, "speech")

    fun dir(context: Context, lang: SpeechLang) = installedDir(root(context), lang)

    /** A failed rollback can leave the only working copy in the backup folder. */
    internal fun installedDir(root: File, lang: SpeechLang): File {
        val target = File(root, lang.code)
        if (target.exists()) return target
        val old = File(root, "${lang.code}.old")
        return if (File(old, MANIFEST).isFile) old else target
    }

    fun isInstalled(context: Context, lang: SpeechLang): Boolean = File(dir(context, lang), MANIFEST).isFile

    /** Pack version on disk, or null. An older version than the catalog's still works; the screen offers the update. */
    fun installedVersion(context: Context, lang: SpeechLang): Int? = manifest(context, lang)?.optInt("version")

    /** The model's description from the pack ("Kroko PT community 64-L"), for the journal. */
    fun manifest(context: Context, lang: SpeechLang): JSONObject? =
        File(dir(context, lang), MANIFEST).takeIf { it.isFile }?.let { runCatching { JSONObject(it.readText()) }.getOrNull() }

    /** Disk space a pack takes, for the settings screen. */
    fun installedBytes(context: Context, lang: SpeechLang): Long =
        dir(context, lang).listFiles().orEmpty().sumOf { it.length() }

    sealed interface InstallResult {
        data class Installed(val pack: SpeechPack) : InstallResult

        /** The file is not one of the packs this version of the app knows (another file, a damaged download). */
        data object UnknownFile : InstallResult

        data class NoSpace(val needBytes: Long) : InstallResult

        data object CannotOpen : InstallResult
        data object BadContents : InstallResult
        data object ReadWriteFailed : InstallResult
        data object MoveFailed : InstallResult
    }

    private class MoveException(message: String) : IOException(message)

    /**
     * Takes ownership of [input]. Copies it to a temporary file while hashing it, checks the hash against [catalog], then unpacks it into
     * the language's folder. The old pack of that language is replaced only after the new one is complete.
     * Runs for a few seconds on a 150 MB pack: call it off the main thread.
     * @param onProgress bytes read so far.
     */
    fun install(context: Context, input: InputStream, onProgress: (Long) -> Unit = {}): InstallResult =
        installInto(root(context), input, catalog, onError = { DiagLog.e("Speech pack install failed", it) }, onProgress = onProgress)

    /** [install] without Android: the packs' folder and the accepted packs are given (tests use their own). */
    internal fun installInto(
        root: File,
        input: InputStream,
        catalog: List<SpeechPack>,
        onError: (Exception) -> Unit = {},
        rename: (File, File) -> Boolean = File::renameTo,
        onProgress: (Long) -> Unit = {},
    ): InstallResult {
        val incoming = File(root, "incoming.zip")
        var fresh: File? = null
        try {
            root.mkdirs()
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            incoming.outputStream().use { out ->
                val buf = ByteArray(1 shl 16)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    digest.update(buf, 0, n)
                    out.write(buf, 0, n)
                    total += n
                    if (total and 0xFFFFF < n) onProgress(total)
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            val pack = catalog.firstOrNull { it.sha256 == hash && it.bytes == total } ?: return InstallResult.UnknownFile
            // Unpacked files take about as much as the zip (onnx barely compresses).
            val need = pack.bytes + (64L shl 20)
            if (root.usableSpace < need) return InstallResult.NoSpace(need)
            fresh = File(root, "${pack.lang.code}.new")
            fresh.deleteRecursively()
            fresh.mkdirs()
            unzip(incoming, fresh)
            // A plain match, not org.json: this check also runs in JVM tests, where Android's JSON classes are stubs.
            val lang = MANIFEST_LANG.find(File(fresh, MANIFEST).readText())?.groupValues?.get(1)
            require(lang == pack.lang.code) { "the pack's manifest is for $lang" }
            val target = File(root, pack.lang.code)
            val old = File(root, "${pack.lang.code}.old")
            if (target.exists()) {
                old.deleteRecursively()
                if (!rename(target, old)) throw MoveException("can't move the old pack aside")
            }
            if (!rename(fresh, target)) {
                if (old.exists() && !rename(old, target)) throw MoveException("can't restore the old pack from backup")
                throw MoveException("can't move the new pack into place")
            }
            old.deleteRecursively()
            return InstallResult.Installed(pack)
        } catch (e: Exception) {
            onError(e)
            return when (e) {
                is MoveException -> InstallResult.MoveFailed
                is IllegalArgumentException, is ZipException -> InstallResult.BadContents
                else -> InstallResult.ReadWriteFailed
            }
        } finally {
            incoming.delete()
            fresh?.deleteRecursively()
            // Closing a stream cannot undo a completed install or change the reason it failed.
            try {
                input.close()
            } catch (e: Exception) {
                onError(e)
            }
        }
    }

    fun delete(context: Context, lang: SpeechLang): Boolean = dir(context, lang).deleteRecursively()

    /** Only flat file names from the expected set: a zip can't write outside the folder ("../") or drop other files. */
    private fun unzip(zip: File, into: File) {
        ZipInputStream(zip.inputStream().buffered()).use { zin ->
            while (true) {
                val entry = zin.nextEntry ?: break
                val name = entry.name
                if (entry.isDirectory) continue
                require(ALLOWED.matches(name)) { "unexpected file in the pack: $name" }
                File(into, name).outputStream().use { zin.copyTo(it) }
            }
        }
        require(File(into, MANIFEST).isFile) { "the pack has no $MANIFEST" }
    }

    const val MANIFEST = "manifest.json"
    private val MANIFEST_LANG = Regex("\"lang\"\\s*:\\s*\"([a-z]{2,3})\"")
    private val ALLOWED = Regex("[A-Za-z0-9_.-]{1,64}\\.(onnx|tzf|txt|json|md|vocab)")
}
