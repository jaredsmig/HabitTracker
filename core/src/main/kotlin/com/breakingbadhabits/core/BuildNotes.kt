package com.breakingbadhabits.core

/**
 * The notes BBH Lab shows for a feature build, read from its pull request's description.
 *
 * A feature PR's body has three sections (see CLAUDE.md, "How work ships"):
 * `## What changed`, `## Where to look and what to test` and `## How it works`. Those are shown,
 * in that order. A body with none of them is shown whole. Either way the "Generated with" footer
 * and HTML comments are dropped.
 *
 * Only the markdown that turns up in practice is understood: headings, `-` / `*` bullets (nested),
 * `1.` lists, `**bold**`, `` `code` ``, links (shown as their text) and fenced code. Anything else
 * passes through as plain text. Rendering is the app's job; this only decides what each line is.
 */
object BuildNotes {
    val SECTIONS = listOf("What changed", "Where to look and what to test", "How it works")

    /** The short section every PR body starts with (CLAUDE.md), shown by default in Lab. */
    const val SUMMARY = "Summary"

    /** At most this many summary bullets. */
    const val SUMMARY_MAX = 5

    /** A fallback summary bullet is cut to about this many characters. */
    const val SUMMARY_CHARS = 80

    /** The body as lines to render, ready for the screen. Empty when there's nothing to show. */
    fun parse(body: String?): List<NoteLine> = classify(select(clean(body.orEmpty())))

    /** Both readings of a body: the short summary shown first, and the full notes behind a toggle. */
    fun read(body: String?): ParsedNotes = ParsedNotes(summary(body), parse(body))

    /**
     * What Lab shows before "Full notes": at most [SUMMARY_MAX] one-line bullets, no headings and
     * nothing nested. In order of preference:
     *  1. the bullets of a `## Summary` section, as written;
     *  2. else the top-level bullets of `## What changed`, each cut to its bold lead or first
     *     sentence, and to about [SUMMARY_CHARS] characters with an ellipsis;
     *  3. else the first lines of the body, cut the same way.
     */
    fun summary(body: String?): List<NoteLine> {
        val text = clean(body.orEmpty())
        val lines = text.lines()
        section(lines, SUMMARY)?.let { part ->
            val items = topLevelItems(part).map { NoteLine.Bullet(0, Inline.parse(checkbox(it))) }
            if (items.isNotEmpty()) return items.take(SUMMARY_MAX)
        }
        section(lines, SECTIONS[0])?.let { part ->
            val items = topLevelItems(part).map { NoteLine.Bullet(0, listOf(NoteSpan(shorten(it)))) }
            if (items.isNotEmpty()) return items.take(SUMMARY_MAX)
        }
        return lines.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !RULE.matches(it) && !it.startsWith("```") }
            .map { l -> HEADING.matchEntire(l)?.groupValues?.get(2) ?: BULLET.matchEntire(l)?.groupValues?.get(1)
                ?: NUMBERED.matchEntire(l)?.groupValues?.get(2) ?: l }
            .filter { it.isNotBlank() }
            .take(SUMMARY_MAX)
            .map { NoteLine.Bullet(0, listOf(NoteSpan(shorten(it)))) }
            .toList()
    }

    /** The lines under a `## [title]` heading, up to the next heading of its level or above. */
    private fun section(lines: List<String>, title: String): List<String>? {
        val start = lines.indexOfFirst { sectionTitle(it)?.equals(title, ignoreCase = true) == true }
        if (start < 0) return null
        var end = start + 1
        while (end < lines.size && !endsSection(lines[end])) end++
        return lines.subList(start + 1, end)
    }

    /** Unindented `-`, `*`, `+` and `1.` items; nested ones and paragraphs are skipped. */
    private fun topLevelItems(lines: List<String>): List<String> = lines.mapNotNull { raw ->
        val line = raw.replace("\t", "    ").trimEnd()
        if (line.isEmpty() || line[0].isWhitespace()) return@mapNotNull null
        (BULLET.matchEntire(line)?.groupValues?.get(1) ?: NUMBERED.matchEntire(line)?.groupValues?.get(2))
            ?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * One bullet as a short line of plain text: its bold lead if it starts with one ("**Budget
     * ring:** the ring…" → "Budget ring"), else its first sentence, cut at a word to about
     * [SUMMARY_CHARS] characters with "…".
     */
    fun shorten(item: String): String {
        val lead = Regex("""^\*\*(.+?)\*\*""").find(item.trim())?.groupValues?.get(1)
        val plain = Inline.parse(lead ?: item).joinToString("") { it.text }.trim().trimEnd(':').trim()
        val sentence = if (lead != null) plain else Regex("""^(.+?[.!?])(\s|$)""").find(plain)?.groupValues?.get(1) ?: plain
        if (sentence.length <= SUMMARY_CHARS) return sentence
        val cut = sentence.take(SUMMARY_CHARS - 1)
        val atWord = cut.substringBeforeLast(' ', cut).trimEnd(',', ';', ':', ' ', '·', '-', '—')
        return (if (atWord.length >= SUMMARY_CHARS / 2) atWord else cut.trimEnd()) + "…"
    }

    /** Drops HTML comments, the "Generated with" footer and whatever trails it. */
    fun clean(body: String): String {
        val noComments = body.replace("\r\n", "\n").replace('\r', '\n')
            .replace(Regex("<!--[\\s\\S]*?-->"), "")
            .let { s -> s.indexOf("<!--").let { if (it >= 0) s.substring(0, it) else s } }
        val lines = noComments.lines()
        val footer = lines.indexOfFirst { isFooter(it) }
        val kept = (if (footer >= 0) lines.subList(0, footer) else lines).toMutableList()
        // What's left over at the end of a footer: a rule, a session link, blank lines.
        while (kept.isNotEmpty() && isTrailingJunk(kept.last())) kept.removeAt(kept.size - 1)
        return kept.joinToString("\n")
    }

    /**
     * The three convention sections, in their set order, each with its own heading. A body with
     * none of them comes back as it is.
     */
    fun select(body: String): String {
        val lines = body.lines()
        val found = SECTIONS.mapNotNull { title ->
            val start = lines.indexOfFirst { sectionTitle(it)?.equals(title, ignoreCase = true) == true }
            if (start < 0) return@mapNotNull null
            var end = start + 1
            while (end < lines.size && !endsSection(lines[end])) end++
            lines.subList(start, end).joinToString("\n").trimEnd()
        }
        return if (found.isEmpty()) body else found.joinToString("\n\n")
    }

    /** Markdown lines → what to draw. Blank runs collapse to one; none lead or trail. */
    fun classify(text: String): List<NoteLine> {
        val out = mutableListOf<NoteLine>()
        val listIndents = mutableListOf<Int>() // indents of the open list levels, outermost first
        var fence: StringBuilder? = null

        fun depthFor(indent: Int): Int {
            while (listIndents.isNotEmpty() && listIndents.last() > indent) listIndents.removeAt(listIndents.size - 1)
            if (listIndents.isEmpty() || listIndents.last() < indent) listIndents.add(indent)
            return listIndents.size - 1
        }

        for (raw in text.lines()) {
            val line = raw.replace("\t", "    ").trimEnd()
            val open = fence
            if (open != null) {
                if (line.trimStart().startsWith("```")) {
                    out += NoteLine.Code(open.toString().trimEnd('\n'))
                    fence = null
                } else open.append(line).append('\n')
                continue
            }
            val indent = line.length - line.trimStart().length
            val body = line.trimStart()
            when {
                body.isEmpty() -> out += NoteLine.Blank
                body.startsWith("```") -> fence = StringBuilder()
                RULE.matches(body) -> { listIndents.clear(); out += NoteLine.Blank }
                HEADING.matches(body) -> {
                    listIndents.clear()
                    val m = HEADING.matchEntire(body)!!
                    out += NoteLine.Heading(m.groupValues[1].length, Inline.parse(m.groupValues[2]))
                }
                BULLET.matches(body) -> {
                    val item = BULLET.matchEntire(body)!!.groupValues[1]
                    out += NoteLine.Bullet(depthFor(indent), Inline.parse(checkbox(item)))
                }
                NUMBERED.matches(body) -> {
                    val m = NUMBERED.matchEntire(body)!!
                    out += NoteLine.Numbered(depthFor(indent), m.groupValues[1], Inline.parse(m.groupValues[2]))
                }
                else -> {
                    // An indented line under a list item belongs to that item; anything else ends the list.
                    val depth = if (indent > 0 && listIndents.isNotEmpty()) listIndents.count { it < indent } else 0
                    if (indent == 0) listIndents.clear()
                    out += NoteLine.Text(depth, Inline.parse(body))
                }
            }
        }
        fence?.let { out += NoteLine.Code(it.toString().trimEnd('\n')) } // unclosed fence: keep what's there

        val collapsed = mutableListOf<NoteLine>()
        for (l in out) {
            if (l is NoteLine.Blank && (collapsed.isEmpty() || collapsed.last() is NoteLine.Blank)) continue
            collapsed += l
        }
        while (collapsed.lastOrNull() is NoteLine.Blank) collapsed.removeAt(collapsed.size - 1)
        return collapsed
    }

    private val HEADING = Regex("""^(#{1,6})\s+(.*?)(\s+#+)?$""")
    private val BULLET = Regex("""^[-*+]\s+(.*)$""")
    private val NUMBERED = Regex("""^(\d{1,3})[.)]\s+(.*)$""")
    private val RULE = Regex("""^([-*_])(\s*\1){2,}$""")
    private val SESSION_LINK = Regex("""^<?https://claude\.ai/code\S*>?$""")

    private fun isFooter(line: String): Boolean {
        val t = line.trim()
        return t.startsWith("🤖 Generated with") ||
            Regex("""^_?(🤖\s*)?Generated (with|by) \[Claude Code]""").containsMatchIn(t)
    }

    private fun isTrailingJunk(line: String): Boolean {
        val t = line.trim()
        return t.isEmpty() || RULE.matches(t) || SESSION_LINK.matches(t)
    }

    /** "## What changed" → "What changed"; null when the line isn't a level-2 heading. */
    private fun sectionTitle(line: String): String? {
        val t = line.trim()
        if (!t.startsWith("## ")) return null
        return t.removePrefix("## ").trim().trimEnd('#').trim().trimEnd(':').trim()
    }

    /** A section runs until the next heading of its level or above. */
    private fun endsSection(line: String): Boolean {
        val t = line.trim()
        return t.startsWith("# ") || t.startsWith("## ")
    }

    private fun checkbox(item: String): String = when {
        item.startsWith("[ ] ") -> "☐ " + item.substring(4)
        item.startsWith("[x] ", ignoreCase = true) -> "☑ " + item.substring(4)
        else -> item
    }
}

/** A body's short summary (shown first) and its full notes (behind "Full notes"). */
data class ParsedNotes(val summary: List<NoteLine>, val full: List<NoteLine>)

/** One line of build notes, as the app draws it. [depth] 0 is the outermost list level. */
sealed interface NoteLine {
    data class Heading(val level: Int, val spans: List<NoteSpan>) : NoteLine
    data class Bullet(val depth: Int, val spans: List<NoteSpan>) : NoteLine
    data class Numbered(val depth: Int, val number: String, val spans: List<NoteSpan>) : NoteLine
    data class Text(val depth: Int, val spans: List<NoteSpan>) : NoteLine
    data class Code(val text: String) : NoteLine
    data object Blank : NoteLine
}

/** A run of text with one style. */
data class NoteSpan(
    val text: String,
    val bold: Boolean = false,
    val code: Boolean = false,
    val italic: Boolean = false,
)

/** Inline markdown: `code`, **bold**, *italic*, [links](…) as their text, <tags> dropped, \escapes. */
object Inline {
    private const val ESCAPABLE = "\\`*_[]()#+-.!<>|~"
    private val TAG = Regex("""^</?[A-Za-z][A-Za-z0-9-]*(\s[^<>]*)?/?>""")
    private val AUTOLINK = Regex("""^<(https?://[^<>\s]+)>""")

    fun parse(text: String): List<NoteSpan> {
        val out = mutableListOf<NoteSpan>()
        scan(text, bold = false, italic = false, out)
        return merge(out)
    }

    private fun scan(s: String, bold: Boolean, italic: Boolean, out: MutableList<NoteSpan>) {
        val buf = StringBuilder()
        fun flush() {
            if (buf.isNotEmpty()) { out += NoteSpan(buf.toString(), bold = bold, italic = italic); buf.clear() }
        }
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '\\' && i + 1 < s.length && s[i + 1] in ESCAPABLE -> { buf.append(s[i + 1]); i += 2 }
                c == '`' -> {
                    val ticks = s.substring(i).takeWhile { it == '`' }
                    val end = s.indexOf(ticks, i + ticks.length)
                    if (end > i) {
                        flush()
                        out += NoteSpan(s.substring(i + ticks.length, end).trim(), bold = bold, code = true, italic = italic)
                        i = end + ticks.length
                    } else { buf.append(ticks); i += ticks.length }
                }
                s.startsWith("**", i) -> {
                    val end = s.indexOf("**", i + 2)
                    if (end > i + 2) {
                        flush()
                        scan(s.substring(i + 2, end), bold = true, italic = italic, out)
                        i = end + 2
                    } else { buf.append("**"); i += 2 }
                }
                c == '*' -> {
                    val end = singleStar(s, i + 1)
                    if (end > i + 1 && !s[i + 1].isWhitespace() && !s[end - 1].isWhitespace()) {
                        flush()
                        scan(s.substring(i + 1, end), bold = bold, italic = true, out)
                        i = end + 1
                    } else { buf.append(c); i++ }
                }
                c == '[' || (c == '!' && s.startsWith("![", i)) -> {
                    val open = if (c == '!') i + 1 else i
                    val close = s.indexOf(']', open + 1)
                    val urlEnd = if (close > 0 && s.startsWith("(", close + 1)) s.indexOf(')', close + 2) else -1
                    if (urlEnd > 0) {
                        flush()
                        scan(s.substring(open + 1, close), bold, italic, out)
                        i = urlEnd + 1
                    } else { buf.append(c); i++ }
                }
                c == '<' -> {
                    val rest = s.substring(i)
                    val auto = AUTOLINK.find(rest)
                    val tag = TAG.find(rest)
                    when {
                        auto != null -> { buf.append(auto.groupValues[1]); i += auto.value.length }
                        tag != null -> i += tag.value.length
                        else -> { buf.append(c); i++ }
                    }
                }
                else -> { buf.append(c); i++ }
            }
        }
        flush()
    }

    /** The next lone `*` from [from] (not half of a `**`), or -1. */
    private fun singleStar(s: String, from: Int): Int {
        var j = from
        while (j < s.length) {
            if (s[j] == '*') {
                if (j + 1 < s.length && s[j + 1] == '*') { j += 2; continue }
                return j
            }
            j++
        }
        return -1
    }

    private fun merge(spans: List<NoteSpan>): List<NoteSpan> {
        val out = mutableListOf<NoteSpan>()
        for (s in spans) {
            if (s.text.isEmpty()) continue
            val last = out.lastOrNull()
            if (last != null && last.bold == s.bold && last.code == s.code && last.italic == s.italic) {
                out[out.size - 1] = last.copy(text = last.text + s.text)
            } else out += s
        }
        return out
    }
}

/**
 * How a Lab build differs from the real app: the commits on its branch that `main` doesn't have.
 * The app reads them from GitHub's compare API (oldest first, as GitHub lists them).
 */
object BranchDiff {
    /** One commit as GitHub reports it. [parents] above 1 means a merge. */
    data class Commit(val message: String, val parents: Int = 1)

    /**
     * [count] is every change not in the real app; [titles] the first lines of the newest
     * [limit] of them, newest first; [more] how many titles didn't fit.
     */
    data class Summary(val count: Int, val titles: List<String>, val more: Int) {
        val headline: String
            get() = when (count) {
                0 -> "Nothing here that the real app doesn't have already."
                1 -> "1 change not in the real app yet"
                else -> "$count changes not in the real app yet"
            }
    }

    /**
     * Merge commits are left out: they only bring `main` in. GitHub lists at most 250 commits,
     * so when [totalCommits] is higher, the unlisted ones are counted as changes too.
     */
    fun summarize(commits: List<Commit>, totalCommits: Int = commits.size, limit: Int = 30): Summary {
        val changes = commits.filter { it.parents <= 1 }
            .map { it.message.lineSequence().firstOrNull { l -> l.isNotBlank() }?.trim().orEmpty() }
            .reversed()
        val unlisted = (totalCommits - commits.size).coerceAtLeast(0)
        val count = changes.size + unlisted
        val shown = changes.take(limit)
        return Summary(count, shown, count - shown.size)
    }
}
