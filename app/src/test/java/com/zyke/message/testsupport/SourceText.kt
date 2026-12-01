package com.zyke.message.testsupport

/**
 * Text-level helpers behind [Sources]: finding a declaration header, cutting one declaration out of a file by balanced braces, and removing
 * comments. They work on a string, so they are tested on small samples (SourcesTest) as well as on the real tree.
 */
object SourceText {

    private val kinds = setOf("class", "object", "interface", "fun", "val", "var", "typealias")

    private const val MODIFIERS =
        "public|private|internal|protected|abstract|open|final|data|sealed|enum|annotation|value|inline|inner|override|operator|infix|" +
            "tailrec|suspend|const|lateinit|expect|actual|external"

    private const val HEADER_START =
        """(?m)^[ \t]*(?:@\w+(?:\([^)]*\))?[ \t]+)*(?:(?:$MODIFIERS)[ \t]+)*"""

    private const val AFTER_KEYWORD = """[ \t]+(?:<[^>\n]*>[ \t]+)?(?:[\w.<>?, ]+\.)?"""

    /** Matches every declaration of a file; group 1 is the keyword, group 2 the name. */
    val declarations = Regex("""$HEADER_START(class|object|interface|fun|val|var|typealias)$AFTER_KEYWORD(\w+)""")

    /** `"kind name"` of a declaration written as `"class Foo"`, `"fun foo"` (modifiers allowed before the keyword). */
    fun declarationKey(declaration: String): String {
        val words = declaration.trim().split(Regex("\\s+"))
        require(words.size >= 2 && words[words.size - 2] in kinds && words.last().matches(Regex("\\w+"))) {
            "Write a declaration as 'class Foo', 'object Foo', 'interface Foo', 'fun foo', 'val foo', not '$declaration'"
        }
        return words[words.size - 2] + " " + words.last()
    }

    private fun headers(declaration: String): Regex {
        val (kind, name) = declarationKey(declaration).split(' ')
        return Regex("""$HEADER_START$kind$AFTER_KEYWORD${Regex.escape(name)}\b""")
    }

    /** Whether [text] declares [declaration]. */
    fun declares(text: String, declaration: String): Boolean = headers(declaration).containsMatchIn(text)

    /**
     * The text of one declaration: from its header to the closing brace that balances the first `{` after it (string literals, character
     * literals and comments do not count), or for a declaration with no braces (`fun f() = expr`, `val x = ...`) up to the end of that
     * statement. Fails when it is missing or appears more than once, so a test never silently reads the wrong overload.
     */
    fun body(text: String, declaration: String): String {
        val matches = headers(declaration).findAll(text).toList()
        check(matches.isNotEmpty()) { "No declaration '$declaration'" }
        check(matches.size == 1) { "'$declaration' is declared ${matches.size} times; name it more precisely" }
        val header = matches.single()
        return text.substring(header.range.first, endOfDeclaration(text, header.range.first, header.range.last + 1))
    }

    /** Removes `//` and block comments, leaving string literals (and what looks like a comment inside them) alone. */
    fun stripComments(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val end = tokenEnd(text, i)
            when {
                end == i -> out.append(text[i++])
                isComment(text, i) -> {
                    appendLineBreaks(out, text, i, end)
                    i = end
                }
                else -> {
                    out.append(text, i, end)
                    i = end
                }
            }
        }
        return out.toString()
    }

    // ------------------------------------------------------------------ scanning

    /** Keeps the line count stable, so a reported line number still matches the file. */
    private fun appendLineBreaks(out: StringBuilder, text: String, from: Int, to: Int) {
        for (k in from until to) if (text[k] == '\n') out.append('\n')
    }

    private fun isComment(text: String, i: Int): Boolean = text.startsWith("//", i) || text.startsWith("/*", i)

    /** The index just after the string, character literal or comment that starts at [i]; [i] itself when none starts there. */
    private fun tokenEnd(text: String, i: Int): Int = when {
        text.startsWith("//", i) -> text.indexOf('\n', i).let { if (it < 0) text.length else it }
        text.startsWith("/*", i) -> text.indexOf("*/", i + 2).let { if (it < 0) text.length else it + 2 }
        text.startsWith("\"\"\"", i) -> text.indexOf("\"\"\"", i + 3).let { if (it < 0) text.length else it + 3 }
        text[i] == '"' -> stringEnd(text, i)
        text[i] == '\'' && isCharLiteral(text, i) -> text.indexOf('\'', i + 2 + escapeWidth(text, i)) + 1
        else -> i
    }

    private fun escapeWidth(text: String, quote: Int): Int = if (text[quote + 1] == '\\') 1 else 0

    private fun isCharLiteral(text: String, i: Int): Boolean = plainChar(text, i) || escapedChar(text, i)

    private fun plainChar(text: String, i: Int): Boolean = i + 2 < text.length && text[i + 2] == '\'' && text[i + 1] != '\\'

    private fun escapedChar(text: String, i: Int): Boolean = i + 3 < text.length && text[i + 1] == '\\' && text[i + 3] == '\''

    /** The index after the closing quote of the string that opens at [open] (or after the end of its line when it never closes). */
    private fun stringEnd(text: String, open: Int): Int {
        var i = open + 1
        while (i < text.length && text[i] != '"' && text[i] != '\n') i += if (text[i] == '\\') 2 else 1
        return minOf(i + 1, text.length)
    }

    /** Bracket depth while walking a declaration. */
    private class Balance {
        var braces = 0
        var parens = 0
        var sawBrace = false

        fun open(c: Char) {
            when (c) {
                '(' -> parens++
                ')' -> parens--
                '{' -> { braces++; sawBrace = true }
                '}' -> braces--
            }
        }

        /** The closing brace of the declaration's own body (or of an enclosing one) has just been read. */
        fun closed(c: Char): Boolean = c == '}' && (braces < 0 || ownBodyClosed())

        private fun ownBodyClosed(): Boolean = braces == 0 && sawBrace && parens <= 0

        fun atStatementEnd(): Boolean = braces == 0 && parens <= 0 && !sawBrace
    }

    /** The index just after the declaration that starts at [headerStart] and whose header ended at [from]. */
    private fun endOfDeclaration(text: String, headerStart: Int, from: Int): Int {
        val balance = Balance()
        var i = from
        var end = -1
        while (i < text.length && end < 0) {
            val skipped = tokenEnd(text, i)
            if (skipped > i) {
                i = skipped
            } else {
                end = endAt(text, i, headerStart, balance)
                i++
            }
        }
        return if (end >= 0) end else text.length
    }

    /** The end of the declaration when the character at [i] finishes it, else -1. */
    private fun endAt(text: String, i: Int, headerStart: Int, balance: Balance): Int {
        val c = text[i]
        balance.open(c)
        return when {
            balance.closed(c) -> if (balance.braces < 0) i else i + 1
            c == '\n' && balance.atStatementEnd() && !continuesOnNextLine(text, i, headerStart) -> i
            else -> -1
        }
    }

    /** A brace-less declaration continues while the next non-blank line is indented deeper or starts with an operator or a dot. */
    private fun continuesOnNextLine(text: String, newline: Int, headerStart: Int): Boolean {
        val lineStart = text.lastIndexOf('\n', headerStart - 1) + 1
        val baseIndent = indentOf(text.substring(lineStart))
        var j = newline + 1
        while (j < text.length && text[j] == '\n') j++
        val next = text.substring(j).substringBefore('\n')
        if (next.isBlank()) return false
        val trimmed = next.trim()
        return indentOf(next) > baseIndent || continuations.any { trimmed.startsWith(it) }
    }

    private val continuations = listOf(".", "?.", "?:", "&&", "||", "+", "-", "{")

    private fun indentOf(line: String): Int = line.takeWhile { it == ' ' || it == '\t' }.length
}
