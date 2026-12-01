package com.zyke.message.domain

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Size rule (docs/ARCHITECTURE_STANDARD.md, "File size"): a Kotlin source file is at most 600 lines and a composable at most 150
 * lines. Files and composables that were already larger when the rule was introduced are in `src/test/resources/source_size_baseline.txt`
 * as `file|lines` and `file#Composable|lines` (paths start with `domain/` or `app/`); each may only shrink, and a line that no longer
 * applies must be deleted. Covers `:domain` and `:app` main sources. Tighten with `SOURCE_SIZE_BASELINE_UPDATE=1 ./gradlew :domain:cleanTest :domain:test --tests '*SourceSizeTest'`.
 */
class SourceSizeTest {
    private val maxFile = 600
    private val maxComposable = 150

    private val domainRoot: File = listOf("src/main/kotlin", "domain/src/main/kotlin").map { File(it) }.first { it.isDirectory }
    private val appRoot: File? = listOf("../app/src/main/java", "app/src/main/java").map { File(it) }.firstOrNull { it.isDirectory }
    private val baselineFile: File = listOf("src/test/resources", "domain/src/test/resources").map { File(it, "source_size_baseline.txt") }
        .first { it.parentFile.isDirectory }
    private val updating = System.getenv("SOURCE_SIZE_BASELINE_UPDATE") == "1"

    private val triple = Regex("\"\"\".*?\"\"\"", RegexOption.DOT_MATCHES_ALL)
    private val string = Regex("\"(?:\\\\.|[^\"\\\\\\n])*\"")
    private val char = Regex("'(?:\\\\.|[^'\\\\\\n])'")
    private val annotation = Regex("(?m)^[ \\t]*@Composable\\b[^\\n]*")
    private val function = Regex("\\bfun\\s+(?:<[^>]*>\\s*)?(?:[\\w.<>?]+\\.)?(\\w+)\\s*\\(")

    private val block = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL)
    private val line = Regex("(?<!:)//[^\\n]*")
    private fun newlines(match: MatchResult) = match.value.filter { it == '\n' }

    /** The code with comments, strings and character literals emptied; line breaks are kept so line counts stay true. */
    private fun code(text: String): String =
        text.replace(block) { newlines(it) }.replace(line, "").replace(triple) { newlines(it) }.replace(string, "\"\"").replace(char, "''")

    private fun sources(): Map<String, String> {
        val found = sortedMapOf<String, String>()
        domainRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { found["domain/" + it.relativeTo(domainRoot).invariantSeparatorsPath] = it.readText() }
        appRoot?.walkTopDown()?.filter { it.isFile && it.extension == "kt" }?.forEach { found["app/" + it.relativeTo(appRoot).invariantSeparatorsPath] = it.readText() }
        return found
    }

    /** Lines of the body of every block-bodied composable of [text], by name (the longest when a name repeats). */
    private fun composables(text: String): Map<String, Int> {
        val out = HashMap<String, Int>()
        for (start in annotation.findAll(text)) {
            val fn = function.find(text, start.range.last + 1) ?: continue
            if (text.substring(start.range.last + 1, fn.range.first).count { it == '\n' } > 3) continue
            var i = fn.range.last + 1
            var depth = 1
            while (i < text.length && depth > 0) { if (text[i] == '(') depth++ else if (text[i] == ')') depth--; i++ }
            while (i < text.length && text[i] != '{' && text[i] != '=') i++
            if (i >= text.length || text[i] == '=') continue
            var braces = 0
            var end = i
            while (end < text.length) { if (text[end] == '{') braces++ else if (text[end] == '}') { braces--; if (braces == 0) break }; end++ }
            val lines = text.substring(fn.range.first, minOf(end + 1, text.length)).count { it == '\n' } + 1
            out[fn.groupValues[1]] = maxOf(out[fn.groupValues[1]] ?: 0, lines)
        }
        return out
    }

    private val actual: Map<String, Int> by lazy {
        val found = sortedMapOf<String, Int>()
        for ((path, raw) in sources()) {
            val lines = raw.lines().let { if (it.lastOrNull() == "") it.size - 1 else it.size }
            if (lines > maxFile) found[path] = lines
            for ((name, n) in composables(code(raw))) if (n > maxComposable) found["$path#$name"] = n
        }
        found
    }

    private val baseline: Map<String, Int> by lazy {
        baselineFile.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.associate { it.substringBefore('|') to it.substringAfter('|').toInt() }
    }

    @Test
    fun noNewOversizedFileOrComposable_andNoBaselineLineLeftOver() {
        fun allowed(key: String) = baseline[key] ?: if ('#' in key) maxComposable else maxFile
        val added = actual.filter { (key, n) -> n > allowed(key) }.map { (k, n) -> "$k has $n lines (allowed ${allowed(k)})" }
        val stale = baseline.keys.filter { it !in actual }
        if (updating) {
            assertTrue("New offenders cannot be baselined, split them:\n" + added.joinToString("\n"), added.isEmpty())
            val header = baselineFile.readLines().takeWhile { it.startsWith("#") }
            baselineFile.writeText((header + baseline.filterKeys { it in actual }.map { (k, n) -> "$k|${minOf(n, actual.getValue(k))}" }).joinToString("\n") + "\n")
            return
        }
        assertTrue("Files over $maxFile lines or composables over $maxComposable lines must be split (ARCHITECTURE_STANDARD, File size):\n" + added.joinToString("\n"), added.isEmpty())
        assertTrue("Baseline lines that no longer apply, delete them from source_size_baseline.txt:\n" + stale.joinToString("\n"), stale.isEmpty())
    }
}
