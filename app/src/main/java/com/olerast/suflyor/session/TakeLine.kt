package com.olerast.suflyor.session

import org.json.JSONObject

/** Bound the amount of text that any one Compose paragraph has to lay out. */
internal data class TakeLine(val text: String, val skipped: Boolean, val repeated: Boolean)

internal fun takeLines(take: JSONObject): List<TakeLine> {
    val text = take.getString("text")
    fun marked(name: String): Set<Int> {
        val marks = take.getJSONArray(name)
        return buildSet {
            for (i in 0 until marks.length()) {
                val offset = marks.getInt(i)
                if (offset in text.indices) add(text.lastIndexOf('\n', offset - 1) + 1)
            }
        }
    }
    val skipped = marked("skip")
    val repeated = marked("repeat")
    return buildList {
        var start = 0
        while (start < text.length) {
            val end = text.indexOf('\n', start).let { if (it < 0) text.length else it }
            var offset = start
            do {
                var limit = minOf(offset + 2048, end)
                if (limit < end && text[limit].isLowSurrogate()) limit--
                add(TakeLine(text.substring(offset, limit), start in skipped, start in repeated))
                offset = limit
            } while (offset < end)
            start = end + 1
        }
    }
}
