package com.zyke.message.domain

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * :domain is pure Kotlin (docs/ARCHITECTURE_STANDARD.md): no Android, no :app, no files, sockets or UI.
 *
 * The compiler already keeps android.* and :app out of this module; this test keeps them out of the source text too
 * (so a copy-paste of a platform class, or a reference by fully qualified name, is caught) and adds the rules the
 * compiler cannot see. Violations that existed when the rule was introduced are listed in
 * `src/test/resources/domain_purity_baseline.txt` as `rule|path|count` (path relative to `com/zyke/message/domain`).
 * A file may not have more violations than its line allows, and a line whose file no longer violates must be deleted.
 * Tighten with `DOMAIN_BASELINE_UPDATE=1 ./gradlew :domain:cleanTest :domain:test --tests '*DomainPurityTest'`.
 */
class DomainPurityTest {

    private data class Key(val rule: String, val path: String)

    private val root: File = listOf("src/main/kotlin", "domain/src/main/kotlin").map { File(it, "com/zyke/message/domain") }.first { it.isDirectory }
    private val baselineFile: File = listOf("src/test/resources", "domain/src/test/resources").map { File(it, "domain_purity_baseline.txt") }
        .first { it.parentFile.isDirectory }

    private val block = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL)
    private val line = Regex("(?<!:)//.*")
    private val triple = Regex("\"\"\".*?\"\"\"", RegexOption.DOT_MATCHES_ALL)
    private val string = Regex("\"(?:\\\\.|[^\"\\\\\\n])*\"")

    private fun strip(text: String): String =
        text.replace(block, "").replace(line, "").replace(triple, "\"\"").replace(string, "\"\"")

    private val sources: Map<String, String> by lazy {
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }
            .associate { it.relativeTo(root).invariantSeparatorsPath to strip(it.readText()) }
    }

    private val rules = mapOf(
        "domain-no-android" to Regex("\\bandroid(x)?\\."),
        // In-memory and marker types are pure JVM and allowed; files, readers, writers and sockets are not.
        "domain-no-java-io" to Regex("\\bjava\\.io\\.(?!(ByteArrayInputStream|ByteArrayOutputStream|InputStream|OutputStream|IOException|Serializable)\\b)|\\bjava\\.net\\."),
        "domain-no-app" to Regex("com\\.zyke\\.message\\.(data|di|presentation|notifications|wear)\\."),
        "domain-no-ui" to Regex("\\bjavax\\.swing\\.|\\bjava\\.awt\\.|\\bjava\\.nio\\.file\\.")
    )

    private val actual: Map<Key, Int> by lazy {
        val found = sortedMapOf<Key, Int>(compareBy({ it.rule }, { it.path }))
        for ((path, code) in sources) for ((rule, pattern) in rules) {
            code.split('\n').count { pattern.containsMatchIn(it) }.takeIf { it > 0 }?.let { found[Key(rule, path)] = it }
        }
        found
    }

    private val baseline: Map<Key, Int> by lazy {
        baselineFile.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.associate { entry ->
            val (rule, path, n) = entry.split('|')
            Key(rule, path) to n.toInt()
        }
    }

    private val updating = System.getenv("DOMAIN_BASELINE_UPDATE") == "1"

    private fun check(rule: String, advice: String) {
        val now = actual.filterKeys { it.rule == rule }
        val before = baseline.filterKeys { it.rule == rule }
        val added = now.filter { (key, n) -> n > (before[key] ?: 0) }.map { (k, n) -> "${k.path} has $n (baseline ${before[k] ?: 0})" }
        val stale = before.keys.filter { (now[it] ?: 0) == 0 }.map { "${it.rule}|${it.path}" }
        if (updating) {
            assertTrue("New violations cannot be baselined, fix them:\n" + added.joinToString("\n"), added.isEmpty())
            val merged = baseline.mapNotNull { (key, n) -> actual[key]?.let { key to minOf(it, n) } }
                .sortedWith(compareBy({ it.first.rule }, { it.first.path }))
            val header = baselineFile.readLines().takeWhile { it.startsWith("#") }
            baselineFile.writeText((header + merged.map { (k, n) -> "${k.rule}|${k.path}|$n" }).joinToString("\n") + "\n")
            return
        }
        assertTrue("$rule: new violations. $advice\n" + added.joinToString("\n"), added.isEmpty())
        assertTrue("$rule: baseline lines that no longer violate, delete them from domain_purity_baseline.txt:\n" + stale.joinToString("\n"), stale.isEmpty())
    }

    @Test
    fun domainDoesNotUseAndroid() = check("domain-no-android", "Hide the platform behind an interface in :domain and implement it in :app/data.")

    @Test
    fun domainDoesNotReachTheAppLayers() = check("domain-no-app", "Dependencies point inward: :domain never knows data, di, presentation or notifications.")

    @Test
    fun domainDoesNotTouchFilesOrUi() = check("domain-no-ui", "Files and UI belong to :app.")

    @Test
    fun domainDoesNotUseJavaIo() = check(
        "domain-no-java-io",
        "Files, readers, writers and sockets belong to the data layer; take and return Strings, ByteArrays or Lists."
    )

    @Test
    fun baselineIsWellFormed() {
        val missing = baseline.keys.filter { it.path !in sources }.map { "${it.rule}|${it.path}" }
        assertTrue("Baseline lists files that no longer exist (delete the lines): $missing", missing.isEmpty() || updating)
        assertTrue("Unknown rule in the baseline", baseline.keys.all { it.rule in rules })
    }
}
