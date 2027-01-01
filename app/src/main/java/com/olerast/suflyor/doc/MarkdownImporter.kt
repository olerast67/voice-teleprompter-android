package com.olerast.suflyor.doc

/**
 * Markdown (including Obsidian flavour) to teleprompter paragraphs. Keeps headings and **bold** / ==highlight==,
 * drops links, images, code markers, comments and ~~struck-through~~ text.
 */
object MarkdownImporter {
    private val HEADING_START = Regex("^\\s{0,3}#{1,6}\\s+")
    private val LIST = Regex("^\\s*([-*+]|\\d{1,3}[.)])\\s+")
    private val TASK = Regex("^\\[[ xX]]\\s+")
    private val FENCE = Regex("^\\s*(```|~~~)")

    // Every run stops at the next opening bracket or delimiter, so hostile input ("[[[[…", "<<<…") stays linear
    // without capping how long a real link, image (data: URIs) or tag may be.
    // Link targets may hold one level of parentheses: https://en.wikipedia.org/wiki/Mercury_(planet).
    private const val TARGET = "\\(([^()]*(?:\\([^()]*\\)[^()]*)*)\\)"
    private val IMAGE = Regex("!\\[[^\\[\\]]*]$TARGET|!\\[\\[[^\\[\\]]*]]")
    private val LINK = Regex("\\[([^\\[\\]]+)]$TARGET")
    private val WIKI = Regex("\\[\\[([^\\[\\]|#]*)(?:#[^\\[\\]|]*)?(?:\\|([^\\[\\]]+))?]]")
    private val CODE = Regex("`+([^`]*)`+")
    private val AUTOLINK = Regex("<(https?://|mailto:)[^<>\\s]+>")
    private val HTML_TAG = Regex("</?[a-zA-Z][^<>]*>")
    private val ESCAPE = Regex("\\\\([\\\\`*_{}\\[\\]()#+\\-.!=~|<>%&])")

    /** <br> and characters written by name or number (&amp;, &#8212;). Code spans match too, to be left as they are. */
    private val HTML_TEXT = Regex("${CODE.pattern}|<[bB][rR]\\s*/?>|${HtmlImporter.ENTITY.pattern}")

    /** Lines of a YAML block: "key: value" or, inside of a value, an indented line, "- item", a comment, "]". */
    private val YAML_KEY = Regex("[^\\s:]+( [^\\s:]+){0,2}\\s*:(\\s.*)?")
    private val YAML_MORE = Regex("|\\s.*|-(\\s.*)?|#.*|[\\]}],?\\s*")

    /** Linear: an opener without a partner means no later delimiter of its kind exists, so it fails only once. */
    private val STRONG = Regex("(\\*\\*|__|==)(.+?)\\1")

    /** Stand for the delimiters of [STRONG] until the italic ones are gone. */
    private const val BOLD_START = '\uFDD0'
    private const val BOLD_END = '\uFDD1'
    // Literal markers in the input must never be interpreted as an index or a formatting delimiter.
    private val PROTECT = Regex("${ESCAPE.pattern}|[\uE000\uE001$BOLD_START$BOLD_END]")
    private val PLACEHOLDER = Regex("\uE000([0-9]+)\uE001")

    /** Removes open…close spans in one pass; an unclosed opener is kept as text so nothing silently disappears. */
    private fun stripDelimited(src: String, open: String, close: String): String {
        if (!src.contains(open)) return src
        val out = StringBuilder(src.length)
        var i = 0
        while (true) {
            val start = src.indexOf(open, i)
            if (start < 0) {
                out.append(src, i, src.length)
                return out.toString()
            }
            out.append(src, i, start)
            val end = src.indexOf(close, start + open.length)
            if (end < 0) {
                out.append(src, start, src.length)
                return out.toString()
            }
            i = end + close.length
        }
    }

    fun parse(text: String, title: String): ScriptDocument {
        var src = skipFrontMatter(text.replace("\r\n", "\n").replace('\r', '\n'))
        src = stripDelimited(stripDelimited(src, "<!--", "-->"), "%%", "%%")

        val paragraphs = mutableListOf<Paragraph>()
        val pending = StringBuilder()
        var inFence = false

        fun emit(raw: String, kind: Paragraph.Kind) {
            inline(raw, kind)?.let { paragraphs += it }
        }

        fun flush() {
            if (pending.isNotBlank()) emit(pending.toString(), Paragraph.Kind.BODY)
            pending.setLength(0)
        }

        for (rawLine in src.split('\n')) {
            val line = rawLine.trimEnd()
            if (FENCE.containsMatchIn(line)) {
                flush()
                inFence = !inFence
                continue
            }
            if (inFence) {
                if (line.isNotBlank()) paragraphs += listOfNotNull(ParagraphBuilder().apply { append(line) }.build())
                continue
            }
            if (line.isBlank()) {
                flush()
                continue
            }
            val heading = HEADING_START.find(line)
            if (heading != null) {
                flush()
                emit(headingText(line.substring(heading.range.last + 1)), Paragraph.Kind.HEADING)
                continue
            }
            if (isHorizontalRule(line)) {
                flush()
                continue
            }
            var content = stripQuote(line)
            val list = LIST.find(content)
            if (list != null && list.range.first == 0) {
                flush()
                content = TASK.replace(content.substring(list.range.last + 1), "")
                emit(content, Paragraph.Kind.BODY)
                continue
            }
            if (content.trimStart().startsWith("|")) {
                if (isTableSeparator(content)) continue
                content = content.trim().trim('|').split('|').joinToString(" ") { it.trim() }
            }
            if (pending.isNotEmpty()) pending.append(' ')
            pending.append(content.trim())
        }
        flush()
        return ScriptDocument(title, "Markdown", paragraphs)
    }

    /** Drops the properties of the note (tags, dates) between "---" lines. Two rules around a part of the script look alike. */
    private fun skipFrontMatter(src: String): String {
        if (!src.startsWith("---\n")) return src
        val lines = src.split('\n')
        val end = (1 until lines.size).firstOrNull { lines[it].trimEnd() == "---" } ?: return src
        // YAML permits blank lines and comments before the first property.
        val block = lines.subList(1, end).dropWhile { it.isBlank() || it.trimStart().startsWith("# ") }
        val isYaml = end == 1 ||
            (block.isNotEmpty() && YAML_KEY.matches(block.first()) &&
                block.all { YAML_KEY.matches(it) || YAML_MORE.matches(it) })
        return if (isYaml) lines.subList(end + 1, lines.size).joinToString("\n") else src
    }

    /** Converts inline markdown of one paragraph to text with emphasis ranges. */
    fun inline(raw: String, kind: Paragraph.Kind): Paragraph? {
        // Protect escaped characters first, so no other rule reads them as markup; restored at the end.
        val escapes = mutableListOf<String>()
        var s = PROTECT.replace(raw) { m ->
            escapes += m.groups[1]?.value ?: m.value
            "\uE000${escapes.size - 1}\uE001"
        }
        s = HTML_TEXT.replace(s) { m ->
            when (m.value[0]) {
                '`' -> m.value
                '<' -> " "
                // Protected as well: "&lt;b&gt;" is text, not a tag.
                else -> {
                    escapes += HtmlImporter.decode(m.value)
                    "\uE000${escapes.size - 1}\uE001"
                }
            }
        }
        s = IMAGE.replace(s, "")
        s = WIKI.replace(s) { m -> m.groupValues[2].ifEmpty { m.groupValues[1] } }
        s = LINK.replace(s) { m -> m.groupValues[1] }
        s = AUTOLINK.replace(s, "")
        // Protected as well: the stars of `*.kt` or `2*3*4` are no markup.
        s = CODE.replace(s) { m ->
            escapes += restore(m.groupValues[1], escapes)
            "\uE000${escapes.size - 1}\uE001"
        }
        s = stripDelimited(s, "~~", "~~")
        s = HTML_TAG.replace(s, "")
        // Italic can start or end on either side of a bold delimiter: ***both***, *all **bold** all*, **bold *both***.
        s = stripItalic(STRONG.replace(s) { m -> "$BOLD_START${m.groupValues[2]}$BOLD_END" })
        val pb = ParagraphBuilder()
        var last = 0
        for (i in s.indices) {
            if (s[i] != BOLD_START && s[i] != BOLD_END) continue
            pb.append(restore(s.substring(last, i), escapes), s[i] == BOLD_END)
            last = i + 1
        }
        pb.append(restore(s.substring(last), escapes), false)
        return pb.build(kind)
    }

    /** "# Title ##" → "Title": a closing run of '#' counts only after a space, so "# C#" stays "C#". */
    private fun headingText(rest: String): String {
        val t = rest.trimEnd()
        val hashes = t.length - t.trimEnd('#').length
        return if (hashes > 0 && (hashes == t.length || t[t.length - hashes - 1].isWhitespace())) {
            t.dropLast(hashes).trimEnd()
        } else {
            t
        }
    }

    // Quote and rule markers are scanned by hand: repeated regex groups recurse once per repetition in
    // java.util.regex, and a line of a few thousand "> " would overflow the stack.

    /** "> > text" → "text". */
    private fun stripQuote(line: String): String {
        var i = 0
        while (i < line.length && line[i].isWhitespace()) i++
        if (i >= line.length || line[i] != '>') return line
        while (i < line.length && line[i] == '>') {
            i++
            if (i < line.length && line[i].isWhitespace()) i++
        }
        return line.substring(i)
    }

    /** "---", "* * *", "___": three or more of one marker, spaces allowed, at most three spaces of indent. */
    private fun isHorizontalRule(line: String): Boolean {
        var i = 0
        while (i < line.length && line[i].isWhitespace()) i++
        if (i > 3 || i >= line.length) return false
        val marker = line[i]
        if (marker != '-' && marker != '*' && marker != '_') return false
        var count = 0
        for (k in i until line.length) {
            val c = line[k]
            if (c == marker) count++ else if (!c.isWhitespace()) return false
        }
        return count >= 3
    }

    /** "|---|:--:|" rows of a table. */
    private fun isTableSeparator(line: String): Boolean {
        val t = line.trim()
        return t.contains("--") && t.all { it == '|' || it == ':' || it == '-' || it == ' ' || it == '\t' }
    }

    /**
     * Removes *italic* / _italic_ markers. Pairs them like the lazy regex
     * `(?<![letter digit * _])([*_])(?=\S)(.+?)(?<=\S)\1(?![letter digit * _])` did on Android, but in one pass:
     * for each opener, the nearest closer of the same kind at least two characters later.
     */
    private fun stripItalic(s: String): String {
        if (s.indexOf('*') < 0 && s.indexOf('_') < 0) return s
        // Android's regex engine (ICU) counts \s as tab, line breaks, form feed and every Unicode space (NBSP too).
        fun blank(c: Char) = c == '\t' || c == '\n' || c == '\r' || c == '\u000C' || Character.isSpaceChar(c)
        fun joins(c: Char) = c.isLetterOrDigit() || c == '*' || c == '_'
        val starClosers = ArrayList<Int>()
        val underClosers = ArrayList<Int>()
        for (j in 1 until s.length) {
            val c = s[j]
            if ((c == '*' || c == '_') && !blank(s[j - 1]) && (j + 1 == s.length || !joins(s[j + 1]))) {
                (if (c == '*') starClosers else underClosers) += j
            }
        }
        val out = StringBuilder(s.length)
        var copied = 0
        var nextStar = 0
        var nextUnder = 0
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if ((c == '*' || c == '_') && (i == 0 || !joins(s[i - 1])) && i + 1 < s.length && !blank(s[i + 1])) {
                val closers = if (c == '*') starClosers else underClosers
                var k = if (c == '*') nextStar else nextUnder
                while (k < closers.size && closers[k] < i + 2) k++
                if (c == '*') nextStar = k else nextUnder = k
                if (k < closers.size) {
                    val close = closers[k]
                    out.append(s, copied, i).append(s, i + 1, close)
                    copied = close + 1
                    i = close + 1
                    continue
                }
            }
            i++
        }
        out.append(s, copied, s.length)
        return out.toString()
    }

    /**
     * The document as editor text that [parse] reads back into the same paragraphs: headings as "# ", emphasis as
     * "**", and a backslash before every character [parse] would otherwise take for markup. Only those characters are
     * escaped, so ordinary text stays readable in the editor ("1\. Intro", not "1\.\ Intro\.").
     */
    fun toMarkdown(doc: ScriptDocument): String = doc.paragraphs.joinToString("\n\n") { p ->
        when (p.kind) {
            Paragraph.Kind.HEADING -> "# " + escapeHeadingEnd(escapeInline(p.text))
            Paragraph.Kind.BODY -> escapeLineStart(buildString {
                var last = 0
                for (r in p.emphasis.sortedBy { it.first }) {
                    if (r.first < last || r.last >= p.text.length) continue
                    append(escapeInline(p.text.substring(last, r.first)))
                    append("**").append(escapeInline(p.text.substring(r.first, r.last + 1))).append("**")
                    last = r.last + 1
                }
                append(escapeInline(p.text.substring(last)))
            })
        }
    }

    private const val ESCAPABLE = "\\`*_{}[]()#+-.!=~|<>%&"

    private fun escapeInline(t: String): String = buildString(t.length + 8) {
        for (i in t.indices) {
            val c = t[i]
            val prev = if (i > 0) t[i - 1] else ' '
            val next = if (i + 1 < t.length) t[i + 1] else ' '
            val escape = when (c) {
                // A backslash at the end could pair with the "**" that follows it.
                '\\' -> next in ESCAPABLE || i + 1 == t.length
                '*', '_', '`' -> true
                '=', '~' -> next == c // ==mark==, ~~strike~~
                // %%comment%% is cut from the whole text before escapes are read, so the pair itself must be broken.
                '%' -> prev == '%'
                '[' -> prev == '!' || prev == '[' // ![image], [[wiki]]
                '(' -> prev == ']' // [link](target)
                '<' -> next.isLetter() || next == '/' || next == '!' // <tag>, </tag>, <!-- comment -->, <https://…>
                '!' -> prev == '<'
                '&' -> HtmlImporter.ENTITY.matchesAt(t, i) // &amp;
                else -> false
            }
            if (escape) append('\\')
            append(c)
        }
    }

    /** Line-start markers of [parse]: headings, quotes, tables, lists, rules and code fences. */
    private fun escapeLineStart(line: String): String {
        val first = line.firstOrNull() ?: return line
        if (first in "#>|+-~") return "\\" + line
        val digits = line.takeWhile { it.isDigit() }.length
        if (digits in 1..3 && digits < line.length && line[digits] in ".)" && line.getOrElse(digits + 1) { ' ' }.isWhitespace()) {
            return line.substring(0, digits) + "\\" + line.substring(digits)
        }
        return line
    }

    /** "# Part #" would lose its last "#" as a closing run of the heading. */
    private fun escapeHeadingEnd(text: String): String {
        val hashes = text.length - text.trimEnd('#').length
        if (hashes == 0 || (hashes < text.length && !text[text.length - hashes - 1].isWhitespace())) return text
        return text.dropLast(hashes) + "\\#".repeat(hashes)
    }

    private fun restore(s: String, escapes: List<String>): String =
        if (escapes.isEmpty()) s else PLACEHOLDER.replace(s) { m ->
            escapes.getOrElse(m.groupValues[1].toInt()) { "" }
        }
}
