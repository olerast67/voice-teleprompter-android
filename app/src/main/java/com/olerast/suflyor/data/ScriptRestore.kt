package com.olerast.suflyor.data

import com.olerast.suflyor.doc.ScriptDocument

/** Archive restore compares the title and ordered paragraph text, not source format or speech settings. */
internal object ScriptRestore {
    data class Result(val saved: Int, val duplicates: Int, val failed: Int)

    private data class Key(val title: String, val text: List<String>)

    private fun key(doc: ScriptDocument) = Key(doc.title, doc.paragraphs.map { it.text })

    fun write(
        existing: Sequence<ScriptDocument>,
        incoming: List<ScriptDocument>,
        save: (index: Int, doc: ScriptDocument) -> Boolean,
    ): Result {
        val seen = existing.map(::key).toHashSet()
        var saved = 0
        var duplicates = 0
        var failed = 0
        incoming.forEachIndexed { i, doc ->
            val key = key(doc)
            when {
                key in seen -> duplicates++
                save(i, doc) -> {
                    seen.add(key)
                    saved++
                }
                else -> failed++
            }
        }
        return Result(saved, duplicates, failed)
    }
}
