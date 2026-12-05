package com.olerast.suflyor.diag

import java.net.URLEncoder

/**
 * GitHub links for people who want to help. They open in the browser: the app itself has no internet permission,
 * and nothing is sent until the person presses Submit on GitHub.
 */
object ContributeLinks {
    const val REPO = "https://github.com/olerast67/voice-teleprompter-android"
    const val TRANSLATIONS = "$REPO/labels/translation"
    const val TASKS = "$REPO/issues/39"
    const val INTERNET_POLL = "$REPO/discussions/9"

    /**
     * A new issue from the Phone report form (.github/ISSUE_TEMPLATE/phone_report.yml) with the phone, Android and
     * app version filled in. GitHub fills form fields from query parameters named after the field ids.
     */
    fun phoneReport(manufacturer: String, model: String, android: String, appVersion: String): String {
        // Some makers put their name in Build.MODEL ("Xiaomi 14"), others don't ("SM-S721B" from samsung).
        val phone = if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model"
        val params = linkedMapOf(
            "template" to "phone_report.yml",
            "title" to "Phone report: $phone",
            "phone" to phone,
            "android" to android,
            "version" to appVersion,
        )
        return "$REPO/issues/new?" + params.entries.joinToString("&") { (k, v) -> "$k=${encode(v)}" }
    }

    private fun encode(s: String) = URLEncoder.encode(s, Charsets.UTF_8.name()).replace("+", "%20")
}
