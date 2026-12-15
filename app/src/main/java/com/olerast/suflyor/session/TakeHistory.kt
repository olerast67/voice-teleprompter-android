package com.olerast.suflyor.session

import android.os.SystemClock
import androidx.core.content.edit
import androidx.compose.runtime.*
import com.olerast.suflyor.App
import com.olerast.suflyor.script.ScriptModel
import org.json.JSONArray
import org.json.JSONObject

internal object TakeHistory {
    private val prefs by lazy { App.instance.getSharedPreferences("takes", 0) }
    private var model: ScriptModel? = null
    private var id: String? = null
    private val log = mutableListOf<Reading>()
    var opened by mutableStateOf<String?>(null)
    var pending by mutableStateOf<String?>(null)
    private val available = mutableStateMapOf<String, Boolean>()

    fun hasHistory(key: String) = available[key] ?: prefs.contains(key)

    fun history(key: String) = JSONArray(prefs.getString(key, "[]") ?: "[]")

    fun delete(key: String) {
        prefs.edit { remove(key) }
        if (id == key) log.clear()
        if (opened == key) opened = null
        if (pending == key) pending = null
        available.remove(key)
    }

    fun observe(s: SessionEngine.State) {
        val scripts = App.instance.scripts
        val recording = s.mode == SessionEngine.Mode.OVERLAY && s.scroll == SessionEngine.Scroll.VOICE &&
            s.recordings.any { it.isTake }
        val now = SystemClock.elapsedRealtime()
        if (!recording || model !== scripts.model) {
            if (log.size > 1 && id != null && model != null) save(id!!, model!!, now)
            log.clear()
            model = scripts.model
            id = scripts.currentId
        }
        if (recording && log.lastOrNull()?.position != s.position) {
            log += Reading(now, s.position, s.manualMove || s.autoFallback || s.paused)
        }
    }

    private fun save(key: String, script: ScriptModel, now: Long) {
        if (log.drop(1).all { it.manual }) return
        log += Reading(now, log.last().position)
        val spoken = script.tokens.filter { it.spoken }
        val starts = mutableListOf<Int>()
        var last = -1
        for ((i, token) in spoken.withIndex()) {
            if (last < 0 || script.displayText.substring(last, token.start).contains('\n')) starts += i
            last = token.start
        }
        val parts = script.sections.map { part ->
            spoken.binarySearchBy(script.tokens[part.first].start) { it.start }.let { if (it < 0) -it - 1 else it }
        }
        val stats = analyzeTake(log, starts, parts, script.lang.unitsPerWord)
        val data = JSONObject().put("seconds", stats.duration / 1000).put("wpm", stats.wpm)
            .put("parts", JSONArray(stats.sections)).put("text", script.displayText)
            .put("skip", JSONArray(stats.skipped.map { spoken[starts[it]].start }))
            .put("repeat", JSONArray(stats.repeated.map { spoken[starts[it]].start }))
        val old = history(key)
        val all = JSONArray().put(data)
        repeat(minOf(old.length(), 4)) { all.put(old.get(it)) }
        prefs.edit { putString(key, all.toString()) }
        available[key] = true
        pending = key
    }
}
