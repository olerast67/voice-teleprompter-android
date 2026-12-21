package com.olerast.suflyor.data

/**
 * The scripts offered as shortcuts when the app icon is long-pressed: the ones opened last. The launcher keeps the
 * shortcuts and their order, so no list of our own is stored that could drift from what the launcher shows.
 */
internal object RecentScripts {
    /** Launchers show four or five entries in the menu, and a creator films the same few scripts again and again. */
    const val MAX = 3

    /** [ranked]: the shortcuts now, most recent first. @return the ones to keep, with [opened] first. */
    fun opened(ranked: List<String>, opened: String): List<String> =
        (listOf(opened) + ranked.filter { it != opened }).take(MAX)
}
