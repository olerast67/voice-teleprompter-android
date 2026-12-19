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
        fun flush() {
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
                    flush()
                    inCue = true
                }
                inCue -> {
                    val cueText = if (format == "SRT") SRT_OVERRIDE.replace(line, "") else line
                    cue.append(" ")
                    cue.append(HtmlImporter.decode(TAG.replace(cueText, "")))
                }
            }
        }
        flush()
        return ScriptDocument(title, format, paragraphs)
    }
}
