package com.olerast.suflyor.session

import android.os.SystemClock
import androidx.core.content.edit
import androidx.compose.runtime.*
import com.olerast.suflyor.App
import com.olerast.suflyor.overlay.OverlayHost
import com.olerast.suflyor.script.ScriptModel
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

internal object TakeHistory {
    private val worker = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + worker)
    private val store by lazy { TakeStore(File(App.instance.filesDir, "takes")) }
    private val legacy by lazy { App.instance.getSharedPreferences("takes", 0) }
    private var model: ScriptModel? = null
    private var id: String? = null
    private var log = mutableListOf<Reading>()
    var opened by mutableStateOf<String?>(null)
    var pending by mutableStateOf<String?>(null)
    var revision by mutableIntStateOf(0)
        private set
    private val saving = mutableMapOf<String, Any>()

    suspend fun hasHistory(key: String) = withContext(worker) { store.exists(key) || legacy.contains(key) }

    suspend fun history(key: String) = withContext(worker) {
        runCatching { load(key) }.getOrElse { JSONArray() }
    }

    private fun load(key: String): JSONArray {
        if (store.exists(key)) return store.read(key)
        val previous = legacy.getString(key, null) ?: return JSONArray()
        val takes = JSONArray(previous)
        store.write(key, takes)
        legacy.edit { remove(key) }
        return takes
    }

    fun delete(key: String) {
        saving.remove(key)
        if (id == key) log.clear()
        if (opened == key) opened = null
        if (pending == key) pending = null
        scope.launch {
            legacy.edit { remove(key) }
            runCatching { store.delete(key) }.onFailure { android.util.Log.w("TakeHistory", "History deletion failed") }
            withContext(Dispatchers.Main) { revision++ }
        }
    }

    fun observe(s: SessionEngine.State) {
        val scripts = App.instance.scripts
        val recording = s.scroll == SessionEngine.Scroll.VOICE && OverlayHost.recording(s)
        val now = SystemClock.elapsedRealtime()
        if (!recording || model !== scripts.model || id != scripts.currentId) {
            val key = id
            val previous = model
            if (log.size > 1 && key != null && previous != null) {
                val events = log
                events += Reading(now, events.last().position)
                val ticket = Any()
                saving[key] = ticket
                scope.launch {
                    val result = runCatching { save(key, previous, events) }
                    if (result.isFailure) android.util.Log.w("TakeHistory", "History write failed")
                    withContext(Dispatchers.Main) {
                        if (saving[key] === ticket) {
                            saving.remove(key)
                            if (result.getOrDefault(false)) {
                                revision++
                                pending = key
                            }
                        }
                    }
                }
            }
            if (log.isNotEmpty()) log = mutableListOf()
            model = scripts.model
            id = scripts.currentId
        }
        if (!recording) return
        val paused = s.paused || s.autoFallback || s.micFailed || !s.listening
        val last = log.lastOrNull()
        if (last == null || last.position != s.position || last.paused != paused) {
            log += Reading(now, s.position, s.manualMove || paused, s.matchStart, paused)
        }
    }

    private fun save(key: String, script: ScriptModel, log: List<Reading>): Boolean {
        if ((1 until log.lastIndex).none { !log[it].manual && log[it].position != log[it - 1].position }) return false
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
        val old = load(key)
        val all = JSONArray().put(data)
        repeat(minOf(old.length(), 4)) { all.put(old.get(it)) }
        store.write(key, all)
        return true
    }
}
