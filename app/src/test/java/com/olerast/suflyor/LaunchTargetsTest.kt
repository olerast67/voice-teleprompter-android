package com.olerast.suflyor

import com.olerast.suflyor.overlay.LaunchTarget
import com.olerast.suflyor.overlay.LaunchTargets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LaunchTargetsTest {
    private val ig = "app:com.instagram.android"
    private val tt = "app:com.zhiliaoapp.musically"

    @Test
    fun keysRoundTrip() {
        assertEquals(LaunchTarget.App("org.telegram.messenger"), LaunchTarget.fromKey("app:org.telegram.messenger"))
        assertEquals(LaunchTarget.Camera, LaunchTarget.fromKey(LaunchTarget.Camera.key))
        assertEquals(LaunchTarget.WindowOnly, LaunchTarget.fromKey(LaunchTarget.WindowOnly.key))
        assertNull(LaunchTarget.fromKey("app:"))
        assertNull(LaunchTarget.fromKey("INSTAGRAM"))
    }

    @Test
    fun displayNameShowsTheLabelOrThePackageWithoutThePrefix() {
        val instagram = LaunchTarget.App("com.instagram.android")
        assertEquals("Instagram", LaunchTargets.displayName("Instagram", instagram))
        assertEquals("com.instagram.android", LaunchTargets.displayName(null, instagram))
        assertEquals("com.instagram.android", LaunchTargets.displayName("", instagram))
    }

    @Test
    fun defaultsAreTheInstalledFilmingAppsThenTheCamera() {
        assertEquals(listOf(ig, tt, "camera"), LaunchTargets.recentKeys(null, null) { true })
        assertEquals(listOf("camera"), LaunchTargets.recentKeys(null, null) { false })
        assertEquals(listOf(ig, "camera"), LaunchTargets.recentKeys(null, null) { it == "com.instagram.android" })
    }

    @Test
    fun theChoiceFrom021ComesFirst() {
        assertEquals(listOf("camera", ig, tt), LaunchTargets.recentKeys(null, "CAMERA") { true })
        assertEquals(listOf(tt, ig, "camera"), LaunchTargets.recentKeys(null, "TIKTOK") { true })
        assertEquals(listOf(ig, tt, "camera"), LaunchTargets.recentKeys(null, "NONE") { true })
    }

    @Test
    fun storedListWins() {
        assertEquals(listOf("app:a.b", "camera"), LaunchTargets.recentKeys("app:a.b,camera,window,junk,app:a.b", "TIKTOK") { true })
        assertEquals(emptyList<String>(), LaunchTargets.recentKeys("", null) { true })
    }

    @Test
    fun aLaunchMovesTheAppToTheFront() {
        assertEquals(listOf("app:x", ig, "camera"), LaunchTargets.used(listOf(ig, "camera"), "app:x"))
        assertEquals(listOf("camera", ig), LaunchTargets.used(listOf(ig, "camera"), "camera"))
        // The window alone is a separate button, not a tile.
        assertEquals(listOf(ig), LaunchTargets.used(listOf(ig), "window"))
        val many = (1..20).map { "app:p$it" }
        assertEquals(LaunchTargets.ROW * 2, LaunchTargets.used(many, "app:new").size)
    }
}
