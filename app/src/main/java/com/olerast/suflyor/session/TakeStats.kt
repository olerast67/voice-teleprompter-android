package com.olerast.suflyor.session

import kotlin.math.roundToInt

internal data class Reading(val ms: Long, val position: Int, val manual: Boolean = false)

internal data class TakeStats(
    val duration: Long, val wpm: Int, val skipped: Set<Int>, val repeated: Set<Int>,
    val sections: List<Long>,
)

internal fun analyzeTake(log: List<Reading>, lines: List<Int>, parts: List<Int>, units: Float): TakeStats {
    val skipped = mutableSetOf<Int>()
    val repeated = mutableSetOf<Int>()
    val times = MutableList(parts.size) { 0L }
    var words = 0
    for ((a, b) in log.zipWithNext()) {
        val part = parts.binarySearch(a.position).let { if (it < 0) -it - 2 else it }
        if (part >= 0) times[part] += b.ms - a.ms
        if (b.manual) continue
        val from = lines.binarySearch((a.position - 1).coerceAtLeast(0)).let { if (it < 0) -it - 2 else it }
        val to = lines.binarySearch((b.position - 1).coerceAtLeast(0)).let { if (it < 0) -it - 2 else it }
        if (b.position < a.position) {
            repeated.addAll(to.coerceAtLeast(0)..from)
        } else {
            var delta = b.position - a.position
            for (line in (from + 1) until to) {
                skipped += line
                delta -= lines[line + 1] - lines[line]
            }
            words += delta.coerceAtLeast(0)
        }
    }
    val duration = if (log.isEmpty()) 0L else log.last().ms - log.first().ms
    val wpm = if (duration <= 0) 0 else (words * 60000.0 / units / duration).roundToInt()
    return TakeStats(duration, wpm, skipped, repeated, times)
}
