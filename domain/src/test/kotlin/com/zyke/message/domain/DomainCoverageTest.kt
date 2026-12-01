package com.zyke.message.domain

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every public class or object in :domain is named by at least one domain test (docs/ARCHITECTURE_STANDARD.md, "Domain"). Repository
 * and port interfaces, their `NoXxx` null objects and files that hold only data (no function) are exempt. A file is covered when any
 * of its public concrete types is named in a test; files that were not when the rule was introduced are in
 * `src/test/resources/domain_coverage_baseline.txt`, which may only shrink: write the test, then delete the line.
 */
class DomainCoverageTest {
    private val main: File = listOf("src/main/kotlin", "domain/src/main/kotlin").map { File(it, "com/zyke/message/domain") }.first { it.isDirectory }
    private val tests: File = listOf("src/test/kotlin", "domain/src/test/kotlin").map { File(it) }.first { it.isDirectory }
    private val baselineFile: File = listOf("src/test/resources", "domain/src/test/resources").map { File(it, "domain_coverage_baseline.txt") }
        .first { it.parentFile.isDirectory }

    private val block = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL)
    private val line = Regex("(?<!:)//.*")
    private val triple = Regex("\"\"\".*?\"\"\"", RegexOption.DOT_MATCHES_ALL)
    private val string = Regex("\"(?:\\\\.|[^\"\\\\\\n])*\"")
    private val declaration = Regex("(?m)^(?!private|internal)((?:\\w+\\s+)*?)(class|object|interface)\\s+(\\w+)")
    private val word = Regex("[A-Za-z_][A-Za-z0-9_]*")
    private val nullObject = Regex("No[A-Z]\\w*")

    private val named: Set<String> by lazy {
        tests.walkTopDown().filter { it.isFile && it.extension == "kt" }.flatMap { word.findAll(it.readText()).map { m -> m.value } }.toSet()
    }

    /** The files with no test naming any of their public concrete types, relative to the domain package. */
    private val uncovered: List<String> by lazy {
        main.walkTopDown().filter { it.isFile && it.extension == "kt" }.mapNotNull { file ->
            val code = file.readText().replace(block, "").replace(line, "").replace(triple, "\"\"").replace(string, "\"\"")
            val types = declaration.findAll(code)
                .filter { "private" !in it.groupValues[1] && "internal" !in it.groupValues[1] && it.groupValues[2] != "interface" }
                .map { it.groupValues[3] }.filter { !nullObject.matches(it) }.toList()
            if (types.isEmpty() || !Regex("\\bfun\\b").containsMatchIn(code) || types.any { it in named }) null
            else file.relativeTo(main).invariantSeparatorsPath
        }.sorted().toList()
    }

    private val baseline: List<String> by lazy { baselineFile.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") } }

    @Test
    fun noNewDomainFileWithoutATestThatNamesIt() {
        val added = uncovered.filter { it !in baseline }
        assertTrue("Write a test that names a public type of each file (or make it data only):\n" + added.joinToString("\n"), added.isEmpty())
    }

    @Test
    fun noBaselineLineForAFileThatIsCoveredOrGone() {
        val stale = baseline.filter { it !in uncovered }
        assertTrue("Delete these lines from domain_coverage_baseline.txt:\n" + stale.joinToString("\n"), stale.isEmpty())
    }
}
