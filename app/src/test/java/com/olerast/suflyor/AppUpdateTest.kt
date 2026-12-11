package com.olerast.suflyor

import com.olerast.suflyor.net.Http
import com.olerast.suflyor.update.AppUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URL

class AppUpdateTest {
    private val downloads = "https://github.com/olerast67/voice-teleprompter-android/releases/download"

    private fun release(tag: String, vararg assets: String, draft: Boolean = false, base: String = downloads, size: Long = 30118425) = """
        {"tag_name":"$tag","draft":$draft,"assets":[${assets.joinToString(",") { """{"name":"$it","size":$size,"browser_download_url":"$base/$tag/$it"}""" }}]}
    """.trimIndent()

    @Test
    fun versionsCompareByNumberNotText() {
        assertTrue(AppUpdate.compare("0.10", "0.9") > 0)
        assertTrue(AppUpdate.compare("0.20", "0.20.1") < 0)
        assertEquals(0, AppUpdate.compare("1.0", "1"))
        assertEquals("0.20", AppUpdate.currentVersion("0.20-lite"))
    }

    @Test
    fun picksTheNewestLiteReleaseAndIgnoresFullOnes() {
        val json = "[" + listOf(
            release("v0.22", "Suflyor-0.22.apk", "SHA256SUMS.txt"),
            release("lite-v0.21", "Suflyor-0.21-lite.apk", "SHA256SUMS.txt"),
            release("lite-v0.20", "Suflyor-0.20-lite.apk", "SHA256SUMS.txt"),
            release("speech-packs-3", "suflyor-speech-he-1.zip"),
        ).joinToString(",") + "]"
        val r = AppUpdate.newerLite(json, "0.20")!!
        assertEquals("0.21", r.version)
        assertEquals("Suflyor-0.21-lite.apk", r.apkName)
        assertEquals(30118425L, r.apkBytes)
        assertTrue(r.sumsUrl.endsWith("lite-v0.21/SHA256SUMS.txt"))
    }

    @Test
    fun nothingWhenUpToDateOrTheUploadIsIncomplete() {
        assertNull(AppUpdate.newerLite("[" + release("lite-v0.20", "Suflyor-0.20-lite.apk", "SHA256SUMS.txt") + "]", "0.20"))
        // The workflow uploads the APK and the checksums together; until both are there, there is nothing to offer.
        assertNull(AppUpdate.newerLite("[" + release("lite-v0.21", "Suflyor-0.21-lite.apk") + "]", "0.20"))
        assertNull(AppUpdate.newerLite("[" + release("lite-v0.21", "Suflyor-0.21-lite.apk", "SHA256SUMS.txt", draft = true) + "]", "0.20"))
    }

    @Test
    fun filesOutsideThisRepositoryOrOddTagsAreIgnored() {
        // A copycat's files, even if the list pointed to them.
        assertNull(AppUpdate.newerLite("[" + release("lite-v0.21", "Suflyor-0.21-lite.apk", "SHA256SUMS.txt", base = "https://github.com/copycat/voice-teleprompter-android/releases/download") + "]", "0.20"))
        assertNull(AppUpdate.newerLite("[" + release("lite-v0.21", "Suflyor-0.21-lite.apk", "SHA256SUMS.txt", base = "https://raw.githubusercontent.com/x/y/main") + "]", "0.20"))
        assertNull(AppUpdate.newerLite("[" + release("lite-v0.21/../x", "Suflyor-0.21/../x-lite.apk", "SHA256SUMS.txt") + "]", "0.20"))
        assertNull(AppUpdate.newerLite("[" + release("lite-v0.21", "Suflyor-0.21-lite.apk", "SHA256SUMS.txt", size = 900L shl 20) + "]", "0.20"))
    }

    @Test
    fun bodiesStopAtTheirLimit() {
        val ok = Http.Limited(ByteArray(10).inputStream(), 10).readBytes()
        assertEquals(10, ok.size)
        val failed = runCatching { Http.Limited(ByteArray(11).inputStream(), 10).readBytes() }
        assertTrue(failed.exceptionOrNull() is java.io.IOException)
    }

    @Test
    fun checksumLineIsFoundByExactName() {
        val hash = "a".repeat(64)
        val sums = "${"b".repeat(64)}  Suflyor-0.21.apk\n${hash.uppercase()} *Suflyor-0.21-lite.apk\n"
        assertEquals(hash, AppUpdate.sha256For(sums, "Suflyor-0.21-lite.apk"))
        assertNull(AppUpdate.sha256For(sums, "Suflyor-0.22-lite.apk"))
        assertNull(AppUpdate.sha256For("short  Suflyor-0.21-lite.apk", "Suflyor-0.21-lite.apk"))
    }

    @Test
    fun onlyGithubOverHttps() {
        assertTrue(Http.allowed(URL("https://api.github.com/repos/x/releases")))
        assertTrue(Http.allowed(URL("https://github.com/olerast67/voice-teleprompter-android/releases/download/v1/a.zip")))
        assertTrue(Http.allowed(URL("https://release-assets.githubusercontent.com/x")))
        assertTrue(Http.allowed(URL("https://objects.githubusercontent.com/x")))
        assertFalse(Http.allowed(URL("https://raw.githubusercontent.com/copycat/repo/main/3.6.zip")))
        assertFalse(Http.allowed(URL("https://github.com:8443/x")))
        assertFalse(Http.allowed(URL("https://user@github.com/x")))
        assertFalse(Http.allowed(URL("http://github.com/x")))
        assertFalse(Http.allowed(URL("https://github.com.evil.example/x")))
        assertFalse(Http.allowed(URL("https://evilgithubusercontent.com/x")))
        assertFalse(Http.allowed(URL("https://example.com/x")))
    }
}
