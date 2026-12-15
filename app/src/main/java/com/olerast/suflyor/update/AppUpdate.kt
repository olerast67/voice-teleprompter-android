package com.olerast.suflyor.update

import org.json.JSONArray

/** A published release newer than the running app: what "Check for updates" offers. */
data class AppRelease(
    val version: String,
    val apkName: String,
    val apkUrl: String,
    val apkBytes: Long,
    /** SHA256SUMS.txt of the same release; the APK is installed only if its hash matches the line for [apkName]. */
    val sumsUrl: String,
)

/**
 * Parsing for the online build's update check. Since 0.25 each version is one GitHub release "vX" with two APKs,
 * Suflyor-X-online.apk and Suflyor-X-offline.apk, and one SHA256SUMS.txt. The online app updates only to the online
 * APK, so it keeps its size and its features; the offline one has no network and is updated by hand.
 * (Up to 0.24 the small build was "lite" in pre-releases "lite-vX"; 0.25 was published there once more, so that the
 * update check of 0.24 finds it.)
 */
object AppUpdate {
    const val RELEASES_API = "https://api.github.com/repos/olerast67/voice-teleprompter-android/releases?per_page=30"
    private const val DOWNLOADS = "https://github.com/olerast67/voice-teleprompter-android/releases/download/"
    private const val TAG_PREFIX = "v"
    private val VERSION = Regex("[0-9]{1,4}(\\.[0-9]{1,4}){0,3}")

    /** The online APK is about 30 MB; anything far bigger is not one of ours. */
    const val MAX_APK_BYTES = 200L shl 20

    /** "0.25" for the running "0.25-online" (or "0.20-lite" of older versions). */
    fun currentVersion(versionName: String): String = versionName.substringBefore('-')

    /** Numeric, part by part: 0.9 < 0.10 < 0.10.1. Parts that aren't numbers count as 0. */
    fun compare(a: String, b: String): Int {
        val pa = a.split('.').map { it.toIntOrNull() ?: 0 }
        val pb = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val d = pa.getOrElse(i) { 0 }.compareTo(pb.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    /**
     * The newest release in GitHub's release list ([json] is the API's array), or null when none is newer than
     * [current]. Drafts and pre-releases are skipped, and so is a release whose APK or checksums file isn't uploaded yet.
     */
    fun newer(json: String, current: String): AppRelease? {
        val releases = JSONArray(json)
        var best: AppRelease? = null
        for (i in 0 until releases.length()) {
            val r = releases.getJSONObject(i)
            if (r.optBoolean("draft") || r.optBoolean("prerelease")) continue
            val tag = r.optString("tag_name")
            if (!tag.startsWith(TAG_PREFIX)) continue
            val version = tag.removePrefix(TAG_PREFIX)
            // Only plain version numbers: the tag ends up in file names and on the screen.
            if (!VERSION.matches(version) || compare(version, current) <= 0) continue
            if (best != null && compare(version, best.version) <= 0) continue
            val assets = r.optJSONArray("assets") ?: continue
            var apk: AppRelease? = null
            var sums: String? = null
            for (j in 0 until assets.length()) {
                val a = assets.getJSONObject(j)
                val name = a.optString("name")
                val url = a.optString("browser_download_url")
                // Files of this release of this repository only, whatever else the answer says.
                if (url != DOWNLOADS + tag + "/" + name) continue
                when {
                    name == "SHA256SUMS.txt" -> sums = url
                    name == "Suflyor-$version-online.apk" && a.optLong("size") in 1..MAX_APK_BYTES ->
                        apk = AppRelease(version, name, url, a.optLong("size"), "")
                }
            }
            if (apk != null && sums != null) best = apk.copy(sumsUrl = sums)
        }
        return best
    }

    /** The hash for [fileName] in a sha256sum listing ("<hash>  <name>" or "<hash> *<name>"), lowercase, or null. */
    fun sha256For(sums: String, fileName: String): String? = sums.lineSequence()
        .map { it.trim().split(Regex("\\s+"), limit = 2) }
        .firstOrNull { it.size == 2 && it[1].removePrefix("*") == fileName && it[0].matches(SHA256) }
        ?.get(0)?.lowercase()

    private val SHA256 = Regex("[0-9a-fA-F]{64}")
}
