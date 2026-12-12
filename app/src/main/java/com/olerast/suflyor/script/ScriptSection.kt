package com.olerast.suflyor.script

/**
 * A part of the script under one heading, filmed as a take of its own. [first] is its first spoken word and [end] the
 * first spoken word of the next section (or the token count), both indices into [ScriptModel.tokens].
 */
data class ScriptSection(
    /** The heading; empty for the text before the first one. */
    val title: String,
    /** Opening words of the text, to name a section without a heading. */
    val opening: String,
    val first: Int,
    val end: Int,
    val spokenTokens: Int,
    /** Survives edits of the text: the heading and its number among equal headings. */
    val key: String,
) {
    companion object {
        private const val OPENING_WORDS = 4

        /** A script without sections, read as one take. */
        fun whole(tokens: List<Token>): List<ScriptSection> {
            val first = tokens.indexOfFirst { it.spoken }
            return if (first < 0) emptyList() else listOf(ScriptSection("", "", first, tokens.size, tokens.count { it.spoken }, ""))
        }

        /**
         * @param headings ranges of the headings in [text], in order. A heading with nothing to read before the next
         *   one (a document title above "Intro") makes no section. Fewer than two sections are no sections at all.
         */
        fun split(text: String, tokens: List<Token>, headings: List<IntRange>): List<ScriptSection> {
            if (headings.isEmpty()) return emptyList()
            val starts = listOf<IntRange?>(null) + headings
            val used = HashMap<String, Int>()
            data class Part(val title: String, val spoken: List<Int>)
            val parts = starts.mapIndexedNotNull { i, heading ->
                val from = heading?.let { it.last + 1 } ?: 0
                val to = starts.getOrNull(i + 1)?.first ?: text.length
                val spoken = tokens.indices.filter { tokens[it].spoken && tokens[it].start in from until to }
                if (spoken.isEmpty()) null else Part(heading?.let { text.substring(it).trim() }.orEmpty(), spoken)
            }
            if (parts.size < 2) return emptyList()
            return parts.mapIndexed { i, p ->
                val n = used.merge(p.title, 1, Int::plus)!!
                val last = tokens[p.spoken[minOf(OPENING_WORDS, p.spoken.size) - 1]]
                ScriptSection(
                    title = p.title,
                    opening = text.substring(tokens[p.spoken[0]].start, last.end).replace('\n', ' '),
                    first = p.spoken[0],
                    end = parts.getOrNull(i + 1)?.spoken?.first() ?: tokens.size,
                    spokenTokens = p.spoken.size,
                    key = "$n:${p.title}",
                )
            }
        }
    }
}

/**
 * Notices a section read from its beginning to its end while another app was recording: that is a filmed take.
 * Fed with the next expected word after every change; a jump (tap, remote, a skip of the tracker) is not reading.
 */
class SectionTakes(private val sections: List<ScriptSection>, unitsPerWord: Float = 1f) {
    /** Chinese and Korean scripts move by characters. */
    private val maxStep = MAX_STEP * unitsPerWord
    private val startSlack = START_SLACK * unitsPerWord

    private var current = -1
    private var fromStart = false
    private var lastToken = -1
    private var wasRecording = false

    /** @return the section just read to its end, or null. */
    fun onProgress(nextToken: Int, recording: Boolean): ScriptSection? {
        val before = lastToken
        lastToken = nextToken
        val step = nextToken - before
        val started = recording && !wasRecording
        wasRecording = recording
        if (!recording || started || before < 0 || step < 0 || step > maxStep) {
            enter(nextToken, recording)
            return null
        }
        // The last word is often cut short by the end of the take, so being at it is enough.
        val section = sections.getOrNull(current)
        if (section != null && fromStart && nextToken >= section.end - 1) {
            fromStart = false
            if (nextToken >= section.end) enter(nextToken, recording)
            return section
        }
        if (section == null || nextToken >= section.end) enter(nextToken, recording)
        return null
    }

    private fun enter(nextToken: Int, recording: Boolean) {
        current = sections.indexOfLast { it.first <= nextToken }
        val s = sections.getOrNull(current)
        fromStart = recording && s != null && nextToken < s.end - 1 && nextToken - s.first <= startSlack
    }

    private companion object {
        /** Words the recognizer may confirm at once while the reader just reads on. */
        const val MAX_STEP = 12

        /** A take whose recording is noticed a few words late still starts at the beginning. */
        const val START_SLACK = 6
    }
}
