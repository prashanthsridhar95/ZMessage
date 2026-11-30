package com.zyke.message

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The layering rules of docs/ARCHITECTURE_STANDARD.md, enforced as a ratchet.
 *
 * Sources are read as text (comments and string literals removed), so a rule needs no compiler plugin. Violations that
 * existed when the rules were introduced are listed in `src/test/resources/architecture_baseline.txt`
 * (`rule|path|count`, path relative to `com/zyke/message`). The test fails when
 *  - a file has MORE violations of a rule than its baseline line allows (a new violation), and
 *  - a baselined file has NONE any more (the entry is stale: delete the line).
 * A file with fewer violations than before but still some passes; the baseline is tightened with
 * `ARCHITECTURE_BASELINE_UPDATE=1 ./gradlew :app:cleanTestDebugUnitTest :app:testDebugUnitTest --tests '*ArchitectureTest'`
 * (that run only ever lowers counts and removes lines, and fails if anything new is found).
 */
class ArchitectureTest {

    private data class Key(val rule: String, val path: String)

    private val root: File = listOf("src/main/java", "app/src/main/java").map { File(it, "com/zyke/message") }.first { it.isDirectory }
    private val baselineFile: File = listOf("src/test/resources", "app/src/test/resources").map { File(it, "architecture_baseline.txt") }
        .first { it.parentFile.isDirectory }

    // The same stripping and counting is done by the throwaway scanner that generated the baseline; keep them equal.
    private val block = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL)
    private val line = Regex("(?<!:)//.*")
    private val triple = Regex("\"\"\".*?\"\"\"", RegexOption.DOT_MATCHES_ALL)
    private val string = Regex("\"(?:\\\\.|[^\"\\\\\\n])*\"")

    private fun strip(text: String): String =
        text.replace(block, "").replace(line, "").replace(triple, "\"\"").replace(string, "\"\"")

    private fun count(code: String, pattern: Regex): Int = code.split('\n').count { pattern.containsMatchIn(it) }

    private fun layer(path: String): String = if ('/' in path) path.substringBefore('/') else "root"

    private val sources: Map<String, String> by lazy {
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }
            .associate { it.relativeTo(root).invariantSeparatorsPath to strip(it.readText()) }
    }

    /** Layer -> layers it must not import. Everything else (domain, kotlin, android, its own layer) is free. */
    private val forbidden: Map<String, List<String>> = mapOf(
        "presentation" to listOf("data", "di", "notifications", "wear"),
        "notifications" to listOf("presentation"),
        "data" to listOf("presentation", "notifications", "di"),
        "wear" to listOf("presentation")
    )

    /** The permitted imports between layers; must stay acyclic (checked below). `root` is the Application class. */
    private val allowed: Map<String, List<String>> = mapOf(
        "presentation" to emptyList(),
        "data" to emptyList(),
        "wear" to emptyList(),
        "notifications" to listOf("data", "di"),
        "di" to listOf("data", "wear")
    )

    private fun edge(target: String) = Regex("com\\.zyke\\.message\\.$target\\.")
    private val container = Regex("ZykeMessagesApplication|\\bAppContainer\\b|\\)\\.container\\b|\\bcontext\\.container\\b")
    private val viewModelDecl = Regex("\\)\\s*:\\s*(MviViewModel|ViewModel|AndroidViewModel)\\b|:\\s*ViewModel\\(\\)")
    private val androidContext = Regex(
        "android\\.content\\.(Context|SharedPreferences)\\b|android\\.content\\.res\\.Resources|android\\.app\\.Application|android\\.content\\.\\*"
    )
    private val repositoryImpl = Regex("\\b\\w+RepositoryImpl\\b|\\bSmsDataSource\\b")

    /** Every violation in the tree, by rule and file. */
    private val actual: Map<Key, Int> by lazy {
        val found = sortedMapOf<Key, Int>(compareBy({ it.rule }, { it.path }))
        for ((path, code) in sources) {
            val from = layer(path)
            // presentation/di is the composition root of the screen view models: like an Activity it may see the container.
            val root = path.startsWith("presentation/di/")
            for (target in forbidden[from].orEmpty()) {
                if (root && target == "di") continue
                count(code, edge(target)).takeIf { it > 0 }?.let { found[Key("edge:$from->$target", path)] = it }
            }
            if (from == "presentation") {
                if (!path.endsWith("Activity.kt") && !root) {
                    count(code, container).takeIf { it > 0 }?.let { found[Key("presentation-no-container", path)] = it }
                }
                if (viewModelDecl.containsMatchIn(code)) {
                    count(code, androidContext).takeIf { it > 0 }?.let { found[Key("viewmodel-no-android-context", path)] = it }
                    count(code, repositoryImpl).takeIf { it > 0 }?.let { found[Key("viewmodel-no-impl", path)] = it }
                }
            }
        }
        found
    }

    private val baseline: Map<Key, Int> by lazy {
        baselineFile.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.associate { entry ->
            val (rule, path, n) = entry.split('|')
            Key(rule, path) to n.toInt()
        }
    }

    private val updating = System.getenv("ARCHITECTURE_BASELINE_UPDATE") == "1"

    private fun check(rulePrefix: String, advice: String) {
        val now = actual.filterKeys { it.rule.startsWith(rulePrefix) }
        val before = baseline.filterKeys { it.rule.startsWith(rulePrefix) }
        val added = now.filter { (key, n) -> n > (before[key] ?: 0) }.map { (k, n) -> "${k.rule} ${k.path} has $n (baseline ${before[k] ?: 0})" }
        val stale = before.keys.filter { (now[it] ?: 0) == 0 }.map { "${it.rule}|${it.path}" }
        if (updating) {
            assertTrue("New violations cannot be baselined, fix them:\n" + added.joinToString("\n"), added.isEmpty())
            writeBaseline()
            return
        }
        assertTrue("New violations (fix them; do not add to the baseline). $advice\n" + added.joinToString("\n"), added.isEmpty())
        assertTrue(
            "These baseline lines no longer violate: delete them from architecture_baseline.txt (or run with ARCHITECTURE_BASELINE_UPDATE=1):\n" +
                stale.joinToString("\n"),
            stale.isEmpty()
        )
    }

    /** Lowers counts and drops finished lines for every rule; never adds. */
    private fun writeBaseline() {
        val merged = baseline.mapNotNull { (key, n) -> actual[key]?.let { key to minOf(it, n) } }
            .sortedWith(compareBy({ it.first.rule }, { it.first.path }))
        val header = baselineFile.readLines().takeWhile { it.startsWith("#") }
        baselineFile.writeText((header + merged.map { (k, n) -> "${k.rule}|${k.path}|$n" }).joinToString("\n") + "\n")
    }

    @Test
    fun presentationDoesNotImportTheDataLayer() =
        check("edge:presentation->data", "Presentation talks to :domain interfaces; data is wired in di and reached through a ViewModel or use case.")

    @Test
    fun presentationDoesNotImportDiNotificationsOrWear() {
        check("edge:presentation->di", "Only entry points (Activities, Application) may touch di.")
        check("edge:presentation->notifications", "Start services and post notifications through a domain port, not by importing notifications.")
        check("edge:presentation->wear", "The watch bridge is reached through a domain port.")
    }

    @Test
    fun composablesDoNotReachTheContainer() =
        check("presentation-no-container", "Give the screen a ViewModel (or a state holder) that receives its dependencies; composables take state and callbacks.")

    @Test
    fun viewModelsDoNotUseAndroidContextOrRepositoryImplementations() {
        check("viewmodel-no-android-context", "A ViewModel must not hold Context, Resources or SharedPreferences; inject a domain interface.")
        check("viewmodel-no-impl", "A ViewModel depends on repository interfaces from :domain, never on the Impl.")
    }

    @Test
    fun notificationsDoNotImportPresentation() =
        check("edge:notifications->presentation", "Move what both need into :domain (a use case or a formatter) and import that.")

    @Test
    fun dataAndWearDoNotImportUpperLayers() {
        check("edge:data->", "The data layer implements :domain interfaces and knows nothing of the layers above it.")
        check("edge:wear->", "The watch bridge must not reach into presentation.")
    }

    @Test
    fun everyViewModelHasAContractBesideIt() {
        val missing = sources.filter { (path, code) ->
            layer(path) == "presentation" && path.endsWith("ViewModel.kt") && !path.startsWith("presentation/mvi/") && viewModelDecl.containsMatchIn(code)
        }.keys.filter { path -> !File(root, path.removeSuffix("ViewModel.kt") + "Contract.kt").isFile }
        assertTrue("A ViewModel needs a <Name>Contract.kt (State, Intent, Effect) in the same package: $missing", missing.isEmpty())
    }

    @Test
    fun theAllowedDependencyGraphIsAcyclicAndNoCycleHidesInTheCode() {
        // 1. the declared graph
        assertTrue("The allowed layer graph has a cycle: $allowed", cycles(allowed).isEmpty())
        // 2. the real graph, leaving out only the imports that the baseline already tracks as violations
        val real = mutableMapOf<String, MutableSet<String>>()
        for ((path, code) in sources) {
            val from = layer(path)
            if (from == "root") continue
            for (target in listOf("presentation", "data", "notifications", "di", "wear")) {
                if (target == from) continue
                val n = count(code, edge(target))
                if (n == 0) continue
                val tracked = (baseline[Key("edge:$from->$target", path)] ?: 0) >= n
                if (!tracked) real.getOrPut(from) { mutableSetOf() }.add(target)
            }
        }
        val cycles = cycles(real.mapValues { it.value.toList() })
        assertTrue("Import cycle between top-level packages (not covered by the baseline): $cycles", cycles.isEmpty())
    }

    @Test
    fun baselineIsWellFormed() {
        val lines = baselineFile.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val bad = lines.filter { it.split('|').let { p -> p.size != 3 || p[2].toIntOrNull()?.let { n -> n > 0 } != true } }
        val missing = baseline.keys.filter { it.path !in sources }.map { "${it.rule}|${it.path}" }
        assertTrue("Malformed baseline lines: $bad", bad.isEmpty())
        assertTrue("Baseline lists files that no longer exist (delete the lines): $missing", missing.isEmpty() || updating)
        assertTrue("Duplicate baseline lines", lines.size == baseline.size)
    }

    /** Layers that can reach themselves. */
    private fun cycles(graph: Map<String, List<String>>): Set<String> {
        fun reaches(start: String): Boolean {
            val seen = mutableSetOf<String>()
            val stack = ArrayDeque(graph[start].orEmpty())
            while (stack.isNotEmpty()) {
                val next = stack.removeLast()
                if (next == start) return true
                if (seen.add(next)) stack.addAll(graph[next].orEmpty())
            }
            return false
        }
        return graph.keys.filter { reaches(it) }.toSet()
    }
}
