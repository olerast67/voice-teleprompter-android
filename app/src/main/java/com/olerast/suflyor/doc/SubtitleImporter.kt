package com.olerast.suflyor.doc

/** SRT and WebVTT share the same cue structure. Only the text after the timing line is spoken. */
object SubtitleImporter {
    private val WEBVTT = Regex("""^\uFEFF?WEBVTT(?:[ \t\r\n]|$)""")
    private const val TIME = """(?:\d+:)?\d{2}:\d{2}[.,]\d{3}"""
    private val TIMING = Regex("""$TIME[ \t]*-->[ \t]*$TIME(?:[ \t].*)?""")
    private val METADATA = Regex("""NOTE(?:[ \t].*)?|STYLE|REGION""")
    private val TAG = Regex("""</?[a-zA-Z][^<>]*>|<$TIME>""")
    private val SRT_OVERRIDE = Regex("""\{\\[^{}]*\}""")

    fun hasWebVttHeader(bytes: ByteArray): Boolean {
        // At most a UTF-8 BOM, "WEBVTT" and one delimiter.
        return WEBVTT.containsMatchIn(String(bytes, 0, minOf(bytes.size, 10), Charsets.UTF_8))
    }

    fun parse(text: String, title: String, format: String): ScriptDocument {
        val paragraphs = mutableListOf<Paragraph>()
        val cue = ParagraphBuilder()
        var inCue = false
        var skipBlock = false
        // The line before the current one. In a file without blank lines it can turn out to be the next cue's number.
        var last = ""
        var numbered: Boolean? = null
        fun addLast() {
            if (inCue) {
                val cueText = if (format == "SRT") SRT_OVERRIDE.replace(last, "") else last
                cue.append(" ")
                cue.append(HtmlImporter.decode(TAG.replace(cueText, "")))
            }
            last = ""
        }
        fun flush() {
            addLast()
            cue.build()?.let { paragraphs += it }
            cue.clear()
        }

        for (raw in text.lineSequence()) {
            val line = raw.trim()
            when {
                line.isEmpty() -> {
                    flush()
                    inCue = false
                    skipBlock = false
                }
                skipBlock -> continue
                // A WebVTT comment can contain an entire disabled cue, including its timing line.
                !inCue && METADATA.matches(line) -> skipBlock = true
                TIMING.matches(line) -> {
                    val number = last.isNotEmpty() && last.all { it.isDigit() }
                    // Without numbers in the file (the first cue has none), a number is something to say.
                    val counts = numbered ?: number.also { numbered = it }
                    if (format == "SRT" && number && counts) last = ""
                    flush()
                    inCue = true
                }
                else -> {
                    addLast()
                    last = line
                }
            }
        }
        flush()
        return ScriptDocument(title, format, paragraphs)
    }
}
