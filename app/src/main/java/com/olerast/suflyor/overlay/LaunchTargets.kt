package com.olerast.suflyor.overlay

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.provider.MediaStore
import com.olerast.suflyor.R

/**
 * What a tap on the script screen opens right after the floating prompter appears: an app, the camera, or nothing
 * (the window over whatever is on screen). The window works over any app, so the user can add any launcher app.
 */
sealed class LaunchTarget {
    /** Stored in the recent list; stable across releases. */
    abstract val key: String

    data class App(val packageName: String) : LaunchTarget() {
        override val key get() = PREFIX_APP + packageName
    }

    data object Camera : LaunchTarget() {
        override val key get() = KEY_CAMERA
    }

    data object WindowOnly : LaunchTarget() {
        override val key get() = KEY_WINDOW
    }

    fun launchIntent(context: Context): Intent? {
        val intent = when (this) {
            is App -> context.packageManager.getLaunchIntentForPackage(packageName)
            Camera -> Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA)
            WindowOnly -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        } ?: return null
        return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    companion object {
        const val PREFIX_APP = "app:"
        const val KEY_CAMERA = "camera"
        const val KEY_WINDOW = "window"

        fun fromKey(key: String): LaunchTarget? = when {
            key == KEY_CAMERA -> Camera
            key == KEY_WINDOW -> WindowOnly
            key.startsWith(PREFIX_APP) && key.length > PREFIX_APP.length -> App(key.removePrefix(PREFIX_APP))
            else -> null
        }
    }
}

/** A row of the script screen or of the app list: what to show and what to open. */
data class LaunchEntry(val target: LaunchTarget, val label: String, val icon: Drawable?)

object LaunchTargets {
    /** Tiles in the row besides "Other". */
    const val ROW = 4

    const val INSTAGRAM = "com.instagram.android"

    /** Global, Asia and Chinese builds of TikTok. */
    val TIKTOK = listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.ss.android.ugc.aweme")

    /**
     * Most recent first, newest at the front; without a stored list, the apps people film with most, if installed.
     * [old] is the 0.21 single choice ("INSTAGRAM", "TIKTOK", "CAMERA", "NONE"), kept so an update starts from it.
     */
    fun recentKeys(stored: String?, old: String?, installed: (String) -> Boolean): List<String> {
        if (stored != null) return stored.split(',').filter { LaunchTarget.fromKey(it) != null && it != LaunchTarget.KEY_WINDOW }.distinct()
        val tiktok = TIKTOK.firstOrNull(installed)
        val defaults = listOfNotNull(
            INSTAGRAM.takeIf(installed)?.let { LaunchTarget.PREFIX_APP + it },
            tiktok?.let { LaunchTarget.PREFIX_APP + it },
            LaunchTarget.KEY_CAMERA,
        )
        val first = when (old) {
            "TIKTOK" -> tiktok?.let { LaunchTarget.PREFIX_APP + it }
            "CAMERA" -> LaunchTarget.KEY_CAMERA
            else -> null
        }
        return (listOfNotNull(first) + defaults).distinct()
    }

    /** [key] moves to the front; the list keeps a few more than the row shows, so removing an app doesn't empty it. */
    fun used(keys: List<String>, key: String): List<String> =
        if (key == LaunchTarget.KEY_WINDOW) keys else (listOf(key) + keys.filter { it != key }).take(ROW * 2)

    fun isInstalled(context: Context, pkg: String): Boolean =
        context.packageManager.getLaunchIntentForPackage(pkg) != null

    /** The row: recent targets that still open, at most [ROW]. */
    fun row(context: Context, keys: List<String>): List<LaunchEntry> =
        keys.mapNotNull(LaunchTarget::fromKey).mapNotNull { entry(context, it) }.take(ROW)

    fun entry(context: Context, target: LaunchTarget): LaunchEntry? {
        val pm = context.packageManager
        return when (target) {
            is LaunchTarget.App -> runCatching {
                val info = pm.getApplicationInfo(target.packageName, 0)
                if (pm.getLaunchIntentForPackage(target.packageName) == null) return null
                LaunchEntry(target, pm.getApplicationLabel(info).toString(), pm.getApplicationIcon(info))
            }.getOrNull()
            LaunchTarget.Camera -> {
                // The camera app's own icon when one app handles video; a chooser has no icon of its own.
                val info = pm.resolveActivity(Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA), PackageManager.MATCH_DEFAULT_ONLY)
                val icon = info?.activityInfo?.takeIf { it.packageName != "android" }?.loadIcon(pm)
                LaunchEntry(target, context.getString(R.string.camera_target_camera), icon)
            }
            LaunchTarget.WindowOnly -> LaunchEntry(target, context.getString(R.string.camera_target_window_only), null)
        }
    }

        /** Name for messages about [target]: its label, or the package name when the app has no label to show. */
    fun displayName(context: Context, target: LaunchTarget): String = displayName(entry(context, target)?.label, target)

    fun displayName(label: String?, target: LaunchTarget): String =
        label?.takeIf { it.isNotBlank() } ?: target.key.removePrefix(LaunchTarget.PREFIX_APP)

    /** Every app with a launcher icon except Suflyor, by name. Slow on phones with many apps: call off the main thread. */
    fun installedApps(context: Context): List<LaunchEntry> {
        val pm = context.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(main, 0)
            .map { it.activityInfo.packageName }
            .filter { it != context.packageName }
            .distinct()
            .mapNotNull { entry(context, LaunchTarget.App(it)) }
            .sortedBy { it.label.lowercase() }
    }
}
