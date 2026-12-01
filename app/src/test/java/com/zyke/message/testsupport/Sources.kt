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
        val code: String by lazy { stripComments(text) }

        /** The body of one declaration, see [Sources.body]. */
        fun body(declaration: String): String = Sources.body(text, declaration)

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
        fun declaring(declaration: String): SourceFile = single(declaration, files.filter { declares(it.code, declaration) })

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

    // ------------------------------------------------------------------ slicing

    /**
     * The text of one declaration: from its header to the closing brace that balances the first `{` after it (string literals, character
     * literals and comments do not count), or for a declaration with no braces (`fun f() = expr`, `val x = ...`) up to the end of that
     * statement. The header is [declaration] in the same form as for [declaring]. Fails when it appears more than once, so a
     * test never silently reads the wrong overload.
     */
    fun body(text: String, declaration: String): String {
        val matches = headers(declaration).findAll(text).toList()
        check(matches.isNotEmpty()) { "No declaration '$declaration'" }
        check(matches.size == 1) { "'$declaration' is declared ${matches.size} times; name it more precisely" }
        val start = matches.single().range.first
        return text.substring(start, endOfDeclaration(text, matches.single().range.last + 1))
    }

    /** Whether [text] declares [declaration] (comments already stripped by the caller when that matters). */
    fun declares(text: String, declaration: String): Boolean = headers(declaration).containsMatchIn(text)

    private fun single(declaration: String, found: List<SourceFile>): SourceFile {
        check(found.isNotEmpty()) { "No file declares '$declaration'" }
        check(found.size == 1) { "'$declaration' is declared in ${found.size} files (${found.joinToString { it.path }}); name it more precisely" }
        return found.single()
    }

    private val kinds = setOf("class", "object", "interface", "fun", "val", "var", "typealias")

    private fun headers(declaration: String): Regex {
        val words = declaration.trim().split(Regex("\\s+"))
        require(words.size >= 2 && words[words.size - 2] in kinds && words.last().matches(Regex("\\w+"))) {
            "Write a declaration as 'class Foo', 'object Foo', 'interface Foo', 'fun foo', 'val foo' (modifiers optional), not '$declaration'"
        }
        val kind = words[words.size - 2]
        val name = words.last()
        // line start, annotations and modifiers, the keyword, optional type parameters, optional receiver type, then the name as a whole word
        return Regex("""(?m)^[ \t]*(?:@\w+(?:\([^)]*\))?[ \t]+)*(?:(?:public|private|internal|protected|abstract|open|final|data|sealed|enum|annotation|value|inline|inner|override|operator|infix|tailrec|suspend|const|lateinit|expect|actual|external)[ \t]+)*$kind[ \t]+(?:<[^>\n]*>[ \t]+)?(?:[\w.<>?, ]+\.)?${Regex.escape(name)}\b""")
    }

    /** The index just after the declaration whose header ended at [from]. */
    private fun endOfDeclaration(text: String, from: Int): Int {
        var i = from
        var depth = 0
        var parens = 0
        var sawBrace = false
        while (i < text.length) {
            val c = text[i]
            when {
                text.startsWith("//", i) -> i = text.indexOf('\n', i).let { if (it < 0) text.length else it } - 1
                text.startsWith("/*", i) -> i = text.indexOf("*/", i + 2).let { if (it < 0) text.length else it + 1 }
                text.startsWith("\"\"\"", i) -> i = text.indexOf("\"\"\"", i + 3).let { if (it < 0) text.length else it + 2 }
                c == '"' -> i = skipString(text, i)
                c == '\'' && isCharLiteral(text, i) -> i = text.indexOf('\'', i + 2 + if (text[i + 1] == '\\') 1 else 0)
                c == '(' -> parens++
                c == ')' -> parens--
                c == '{' -> { depth++; sawBrace = true }
                c == '}' -> {
                    depth--
                    if (depth == 0 && sawBrace && parens <= 0) return i + 1
                    if (depth < 0) return i
                }
                c == '\n' && depth == 0 && parens <= 0 && !sawBrace && !continuesOnNextLine(text, i, from) -> return i
            }
            i++
        }
        return text.length
    }

    /** A brace-less declaration continues while the next non-blank line is indented deeper or starts with an operator or a dot. */
    private fun continuesOnNextLine(text: String, newline: Int, headerStart: Int): Boolean {
        val lineStart = text.lastIndexOf('\n', headerStart - 1) + 1
        val baseIndent = text.substring(lineStart).takeWhile { it == ' ' || it == '\t' }.length
        var j = newline + 1
        while (j < text.length && text[j] == '\n') j++
        val next = text.substring(j).substringBefore('\n')
        if (next.isBlank()) return false
        val indent = next.takeWhile { it == ' ' || it == '\t' }.length
        val trimmed = next.trim()
        return indent > baseIndent || trimmed.startsWith(".") || trimmed.startsWith("?.") || trimmed.startsWith("?:") ||
            trimmed.startsWith("&&") || trimmed.startsWith("||") || trimmed.startsWith("+") || trimmed.startsWith("-") ||
            trimmed.startsWith("{")
    }

    private fun skipString(text: String, open: Int): Int {
        var i = open + 1
        while (i < text.length) {
            when (text[i]) {
                '\\' -> i++
                '"' -> return i
                '\n' -> return i
            }
            i++
        }
        return text.length - 1
    }

    private fun isCharLiteral(text: String, i: Int): Boolean =
        (i + 2 < text.length && text[i + 2] == '\'' && text[i + 1] != '\\') || (i + 3 < text.length && text[i + 1] == '\\' && text[i + 3] == '\'')

    /** Removes `//` and block comments, leaving string literals (and what looks like a comment inside them) alone. */
    fun stripComments(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                text.startsWith("\"\"\"", i) -> {
                    val end = text.indexOf("\"\"\"", i + 3).let { if (it < 0) text.length - 3 else it }
                    out.append(text, i, end + 3); i = end + 3
                }
                c == '"' -> {
                    val end = skipString(text, i)
                    out.append(text, i, end + 1); i = end + 1
                }
                c == '\'' && isCharLiteral(text, i) -> {
                    val end = text.indexOf('\'', i + 2 + if (text[i + 1] == '\\') 1 else 0)
                    out.append(text, i, end + 1); i = end + 1
                }
                text.startsWith("//", i) -> i = text.indexOf('\n', i).let { if (it < 0) text.length else it }
                text.startsWith("/*", i) -> {
                    val end = text.indexOf("*/", i + 2).let { if (it < 0) text.length else it + 2 }
                    // keep the line count stable so a reported line number still matches the file
                    text.substring(i, end).forEach { if (it == '\n') out.append('\n') }
                    i = end
                }
                else -> { out.append(c); i++ }
            }
        }
        return out.toString()
    }

    // ------------------------------------------------------------------ plumbing

    private fun collect(label: String, base: File, pkg: String): SourceSet {
        val dir = if (pkg.isBlank()) base else File(base, pkg.replace('.', '/'))
        check(dir.isDirectory) { "No package directory $dir for $label" }
        return SourceSet(label, files(dir))
    }

    private fun files(dir: File): List<SourceFile> =
        dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.sortedBy { it.path }
            .map { SourceFile(it, it.relativeTo(root).invariantSeparatorsPath) }.toList()
}
