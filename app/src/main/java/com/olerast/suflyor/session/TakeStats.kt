package com.olerast.suflyor.session

import kotlin.math.roundToInt

internal data class Reading(
    val ms: Long,
    val position: Int,
    val manual: Boolean = false,
    val matchStart: Int = -1,
    val paused: Boolean = false,
)

internal data class TakeStats(
    val duration: Long, val wpm: Int, val skipped: Set<Int>, val repeated: Set<Int>,
    val sections: List<Long>,
)

private fun List<Int>.at(position: Int) = binarySearch(position).let { if (it < 0) -it - 2 else it }

internal fun analyzeTake(log: List<Reading>, lines: List<Int>, parts: List<Int>, units: Float): TakeStats {
    val skipped = mutableSetOf<Int>()
    val repeated = mutableSetOf<Int>()
    val times = MutableList(parts.size) { 0L }
    var words = 0
    var active = 0L
    for (i in 1 until log.size) {
        val a = log[i - 1]
        val b = log[i]
        val dt = (b.ms - a.ms).coerceAtLeast(0)
        val part = parts.at(a.position)
        if (a.paused) continue
        val forward = b.position > a.position && !b.manual
        if (!forward && part >= 0) times[part] += dt
        if (b.manual) continue
        if (b.position < a.position) {
            // Positions are next-word indices. A rewind to a line boundary excludes the preceding line.
            val start = lines.at(b.position).coerceAtLeast(0)
            repeated.addAll(start..lines.at(a.position - 1))
            continue
        }
        if (!forward) continue
        var skipStart = a.position
        var skipEnd = a.position
        // A large delta alone can be a delayed ASR update. Require a match beyond a complete line.
        if (b.matchStart in (a.position + 1) until b.position) {
            val first = lines.at(a.position - 1) + 1
            val last = lines.at(b.matchStart)
            if (first < last) {
                skipped.addAll(first until last)
                skipStart = lines[first]
                skipEnd = lines[last]
            }
        }
        val delta = b.position - a.position - (skipEnd - skipStart)
        // Distribute elapsed time only over the words in the batch that were actually read.
        if (part >= 0) {
            var assigned = 0L
            for (j in part..parts.at(b.position - 1)) {
                val end = minOf(parts.getOrNull(j + 1) ?: b.position, b.position)
                val omitted = end.coerceIn(skipStart, skipEnd) - skipStart
                val until = dt * (end - a.position - omitted) / delta
                times[j] += until - assigned
                assigned = until
            }
        }
        words += delta
        // Estimate long unmarked silences from the preceding pace, retaining slow multi-word batches.
        active += if (dt > 4000 && words > delta && active > 0)
            minOf(dt, active * delta / (words - delta)) else dt
    }
    val duration = if (log.isEmpty()) 0L else log.last().ms - log.first().ms
    val wpm = if (active <= 0) 0 else (words * 60000.0 / units / active).roundToInt()
    return TakeStats(duration, wpm, skipped, repeated, times)
}
