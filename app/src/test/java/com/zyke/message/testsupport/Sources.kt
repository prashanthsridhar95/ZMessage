package com.zyke.message.testsupport

import java.io.File

/**
 * The one way a policy test reads the sources (docs/ARCHITECTURE_STANDARD.md, "Writing a policy test").
 *
 * A policy test asserts an invariant of the code, not of a file: so it names a package, a feature, a layer or a symbol and never a file
 * path. When a god file is split into several files in the same package, every test written against this helper keeps passing with the
 * same strictness, because it reads the union.
 *
 *  - [main] / [domain] / [wear]: every `.kt` file under a package, recursively (`"presentation/home"` or `"presentation.home"`).
 *  - [feature]: the union of presentation, data, notifications and domain packages that carry the same name (`"ai"`).
 *  - [layer]: one top-level layer of the app (`"notifications"`, `"data"`, `"presentation"`, `"di"`).
 *  - [declaring]: the file that declares a symbol (`"class Foo"`, `"fun foo"`, `"object Foo"`), wherever a refactor moved it to.
 *  - [SourceSet.body] / [body]: the text of one declaration (balanced braces) to assert "inside class X" rather than "inside file Y".
 *  - [appRoot] / [repoRoot] / [text]: the canonical roots and the non-Kotlin files (manifest, gradle, docs) that policies also read.
 */
@Suppress("TooManyFunctions") // a facade of one-line entry points: the point is one place to call them
object Sources {

    /** The repository root: the nearest ancestor of the working directory (Gradle runs `:app` tests in `app/`) that holds `settings.gradle.kts`. */
    fun repoRoot(): File = root

    /** `app/` under [repoRoot]. */
    fun appRoot(): File = File(root, "app")

    /** `app/src/main/java/com/zyke/message`. */
    fun mainDir(): File = File(appRoot(), "src/main/java/com/zyke/message")

    /** `domain/src/main/kotlin/com/zyke/message/domain`. */
    fun domainDir(): File = File(root, "domain/src/main/kotlin/com/zyke/message/domain")

    /** `wear/src/main` (empty set when the module has no Kotlin). */
    fun wearDir(): File = File(root, "wear/src/main")

    private val root: File by lazy { findRoot(File(System.getProperty("user.dir") ?: ".")) }

    /** Visible for the self test: the closest ancestor of [start] (itself included) that holds `settings.gradle.kts`. */
    fun findRoot(start: File): File {
        var dir: File? = start.absoluteFile.normalize()
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile) return dir
            dir = dir.parentFile
        }
        error("No settings.gradle.kts above $start; policy tests must run inside the repository")
    }

    /** One Kotlin file: its path relative to the repository, its text, and the text with comments removed. */
    class SourceFile(val file: File, val path: String) {
        val name: String get() = file.name
        val text: String by lazy { file.readText() }

        /** The text without `//` comments and KDoc/block comments (string literals are kept). */
        val code: String by lazy { SourceText.stripComments(text) }

        /** Every declaration of the file as `"kind name"` (`"class Foo"`, `"fun foo"`), found in one pass; what [Sources.declaring] looks up. */
        val declared: Set<String> by lazy {
            SourceText.declarations.findAll(code).map { it.groupValues[1] + " " + it.groupValues[2] }.toSet()
        }

        /** The body of one declaration, see [Sources.body]. */
        fun body(declaration: String): String = SourceText.body(text, declaration)

        override fun toString(): String = path
    }

    /** A set of files read together: the union is what an assertion is about. */
    class SourceSet(val label: String, val files: List<SourceFile>) {
        init {
            check(files.isNotEmpty()) { "No Kotlin files found for $label" }
        }

        val text: String by lazy { files.joinToString("\n") { it.text } }
        val code: String by lazy { files.joinToString("\n") { it.code } }
        val names: List<String> get() = files.map { it.name }

        operator fun contains(snippet: String): Boolean = snippet in text

        /** The files whose text contains [snippet]. */
        fun filesWith(snippet: String): List<SourceFile> = files.filter { snippet in it.text }

        /** The files whose (comment-free) code matches [pattern]. */
        fun filesMatching(pattern: Regex): List<SourceFile> = files.filter { pattern.containsMatchIn(it.code) }

        /** The body of the one declaration named [declaration] in this set; fails when it is not there exactly once. */
        fun body(declaration: String): String = declaring(declaration).body(declaration)

        /** The one file of this set that declares [declaration]. */
        fun declaring(declaration: String): SourceFile {
            val key = SourceText.declarationKey(declaration)
            return single(declaration, files.filter { key in it.declared })
        }

        /** The part of this set that lies under [subPackage] (relative to the set's own root, e.g. `"components"`). */
        fun under(subPackage: String): SourceSet {
            val marker = "/" + subPackage.replace('.', '/').trim('/') + "/"
            return SourceSet("$label/$subPackage", files.filter { marker in it.path.substringBeforeLast('/') + "/" })
        }

        operator fun plus(other: SourceSet) = SourceSet("$label + ${other.label}", (files + other.files).distinctBy { it.path })

        override fun toString(): String = label
    }

    // ------------------------------------------------------------------ package level

    /** Every file under `app/src/main/java/com/zyke/message/<pkg>`, recursively. [pkg] may be `""` for the whole app. */
    fun main(pkg: String): SourceSet = collect("app:$pkg", mainDir(), pkg)

    /** [main] for `presentation/<pkg>`: `presentation("home")`. */
    fun presentation(pkg: String): SourceSet = main(if (pkg.isBlank()) "presentation" else "presentation/$pkg")

    /** [main] for `data/<pkg>`: `data("ai")`. */
    fun data(pkg: String): SourceSet = main(if (pkg.isBlank()) "data" else "data/$pkg")

    /** Every file under the domain package `com.zyke.message.domain.<pkg>`, recursively. */
    fun domain(pkg: String): SourceSet = collect("domain:$pkg", domainDir(), pkg)

    /** Every file of the watch module. */
    fun wear(): SourceSet = collect("wear", wearDir(), "")

    /** Every app source file. */
    fun allMain(): SourceSet = main("")

    /** Every domain source file. */
    fun allDomain(): SourceSet = domain("")

    /** Every Kotlin source file of the app, the domain and the watch. */
    fun everything(): SourceSet = allMain() + allDomain() + wear()

    /** One top-level layer of the app (`presentation`, `data`, `notifications`, `di`, `wear`, ...). */
    fun layer(name: String): SourceSet = main(name)

    /**
     * Everything of one feature: its presentation, data, notifications and domain packages (`feature("ai")` is `presentation/ai`,
     * `data/ai`, `notifications/ai` and `domain/ai`, whichever of them exist; at least one must).
     */
    fun feature(name: String): SourceSet {
        val parts = listOf("presentation", "data", "notifications", "di").map { File(mainDir(), "$it/$name") } + File(domainDir(), name)
        val existing = parts.filter { it.isDirectory }
        check(existing.isNotEmpty()) { "No package named '$name' in presentation, data, notifications, di or domain" }
        return SourceSet("feature:$name", existing.flatMap { files(it) })
    }

    /** The union of several sets, for a rule about "these packages". */
    fun union(vararg sets: SourceSet): SourceSet = sets.reduce { a, b -> a + b }

    // ------------------------------------------------------------------ symbol level

    /**
     * The one file, anywhere in the app or the domain (the watch module has its own `wear()` set), that declares [declaration]: `"class Foo"`, `"object Foo"`,
     * `"interface Foo"`, `"fun foo"`, `"val foo"`, with any modifiers or receiver in the source (`private fun String.foo` matches `"fun foo"`).
     * Fails when no file or more than one file declares it.
     */
    fun declaring(declaration: String): SourceFile = (allMain() + allDomain()).declaring(declaration)

    /** The files that declare each of [declarations] (one file per declaration, duplicates removed): a scope named by symbols, not paths. */
    fun declaringAll(vararg declarations: String): SourceSet =
        SourceSet("declaring ${declarations.joinToString()}", declarations.map { declaring(it) }.distinctBy { it.path })

    /** Every file in the package directory of the file that declares [declaration]: a component's own file and the siblings it may be split into. */
    fun around(declaration: String): SourceSet {
        val dir = File(root, declaring(declaration).path).parentFile
        return SourceSet("around $declaration", files(dir).filter { File(root, it.path).parentFile == dir })
    }

    /** [declaring] limited to the app. */
    fun declaringInApp(declaration: String): SourceFile = allMain().declaring(declaration)

    /** The body of [declaration] wherever it is declared (balanced braces, or the expression after `=` for a one-line function). */
    fun body(declaration: String): String = declaring(declaration).body(declaration)

    // ------------------------------------------------------------------ non-Kotlin files

    /** A text file by path from the repository root (manifest, gradle files, docs, resources): `text("docs/DESIGN.md")`. */
    fun text(pathFromRepoRoot: String): String = File(root, pathFromRepoRoot).also { check(it.isFile) { "Missing file $it" } }.readText()

    /** A file under `app/` (`text`-like, for `src/main/AndroidManifest.xml`, `build.gradle.kts`, `src/main/res/...`). */
    fun appText(pathFromApp: String): String = File(appRoot(), pathFromApp).also { check(it.isFile) { "Missing file $it" } }.readText()

    /** A file under `app/` as a [File] (for XML parsing). */
    fun appFile(pathFromApp: String): File = File(appRoot(), pathFromApp).also { check(it.isFile) { "Missing file $it" } }

    private fun single(declaration: String, found: List<SourceFile>): SourceFile {
        check(found.isNotEmpty()) { "No file declares '$declaration'" }
        check(found.size == 1) {
            "'$declaration' is declared in ${found.size} files (${found.joinToString { it.path }}); name it more precisely"
        }
        return found.single()
    }

    // ------------------------------------------------------------------ plumbing

    private fun collect(label: String, base: File, pkg: String): SourceSet {
        val dir = if (pkg.isBlank()) base else File(base, pkg.replace('.', '/'))
        check(dir.isDirectory) { "No package directory $dir for $label" }
        return SourceSet(label, files(dir))
    }

    /** One [SourceFile] per path for the whole test run, so a text read once (and stripped once) is never read again. */
    private val known = java.util.concurrent.ConcurrentHashMap<String, SourceFile>()

    private fun files(dir: File): List<SourceFile> =
        dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.sortedBy { it.path }
            .map { f -> known.getOrPut(f.path) { SourceFile(f, f.relativeTo(root).invariantSeparatorsPath) } }.toList()
}
