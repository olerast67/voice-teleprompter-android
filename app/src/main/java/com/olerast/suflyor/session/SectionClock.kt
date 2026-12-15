package com.olerast.suflyor.session

internal class SectionClock {
    private val samples = ArrayDeque<Reading>()

    fun estimate(ms: Long, position: Int, end: Int, reading: Boolean): Int? {
        val previous = samples.lastOrNull()
        if (!reading || previous != null && (position < previous.position ||
                position - previous.position > 18 || ms - previous.ms > 4000)) samples.clear()
        if (!reading) return null
        if (samples.lastOrNull()?.position != position) samples.addLast(Reading(ms, position))
        while (samples.isNotEmpty() && samples.first().ms < ms - 25000) samples.removeFirst()
        val first = samples.firstOrNull() ?: return null
        val elapsed = samples.last().ms - first.ms
        val distance = position - first.position
        if (elapsed < 3000 || distance < 3) return null
        return kotlin.math.ceil((end - position).coerceAtLeast(0) * elapsed / (1000.0 * distance)).toInt()
    }
}
