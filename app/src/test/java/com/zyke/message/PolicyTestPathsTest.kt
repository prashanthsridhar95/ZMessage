package com.zyke.message

import com.zyke.message.testsupport.Sources
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Policy tests read the sources through [Sources] by package, feature, layer or symbol, never by the path of a file: a path breaks the
 * day the file is split or moved (docs/ARCHITECTURE_STANDARD.md, "Writing a policy test"). This ratchet fails when a test under
 * `app/src/test` writes a literal that points into the Kotlin source tree, either `src/main/java`, `src/main/kotlin`, or a
 * `dir/File.kt` path. The few that remain are listed with the reason; lowering a count is welcome, raising one is not.
 */
class PolicyTestPathsTest {

    /** Test file name to the number of literals it may keep, with the reason. */
    private val allowed = mapOf(
        // The baseline-profile test checks that every rule names a package directory that still exists, so it must name the source roots.
        "PerformancePolicyTest.kt" to 2
    )

    private val sourceRoot = Regex("\"[^\"\\n]*src/main/(?:java|kotlin)[^\"\\n]*\"")
    private val filePath = Regex("\"[^\"\\n]*\\b[A-Za-z0-9_]+/[A-Za-z0-9_/]*[A-Za-z0-9_]+\\.kt\"")

    private fun literals(text: String): Int = sourceRoot.findAll(text).count() + filePath.findAll(text).count()

    private fun testSources(): List<File> =
        File(Sources.appRoot(), "src/test/java").walkTopDown()
            .filter { it.isFile && it.extension == "kt" && "/testsupport/" !in it.invariantSeparatorsPath && it.name != "PolicyTestPathsTest.kt" }
            .toList()

    @Test
    fun noPolicyTestNamesASourcePathBeyondTheAllowedOnes() {
        val found = testSources().associate { it.name to literals(it.readText()) }.filterValues { it > 0 }
        val over = found.filter { (name, count) -> count > (allowed[name] ?: 0) }
        assertTrue(
            "Read sources with Sources.main/presentation/feature/layer/declaring, not a path (see ARCHITECTURE_STANDARD.md): $over",
            over.isEmpty()
        )
        val stale = allowed.filter { (name, count) -> (found[name] ?: 0) < count }
        assertTrue("Lower or delete these entries, the literals are gone: $stale", stale.isEmpty())
    }

    @Test
    fun theDetectorSeesAPathAndLeavesPackageNamesAlone() {
        assertEquals(1, literals("""val x = "presentation/home/HomeScreen.kt""""))
        assertEquals(1, literals("""val x = File("src/main/java/com/zyke/message")"""))
        assertEquals(0, literals("""val x = Sources.presentation("home") + Sources.declaring("fun HomeScreen")"""))
        assertEquals(0, literals("""val x = it.name == "AskHomeSheet.kt""""))
    }
}
