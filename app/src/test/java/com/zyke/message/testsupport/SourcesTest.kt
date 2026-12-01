package com.zyke.message.testsupport

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The policy-test helper is itself tested: a slicing bug would make every policy test pass or fail for the wrong reason. */
class SourcesTest {

    private val sample = """
        package demo

        // class Ghost { }
        /** class Phantom { } */
        class Alpha(val a: Int) : Base() {
            private val brace = "}"
            private val open = '{'
            fun inner() { if (true) { println("x") } }
        }

        internal fun String.shout(): String = uppercase() + "!"

        private suspend fun <T> load(block: () -> T = { error("}") }): T {
            return block()
        }

        object Registry {
            val items = listOf(
                1,
                2,
            )
        }

        class Beta
        class Gamma { fun inner() = 1 }
    """.trimIndent()

    @Test
    fun theRepositoryRootIsFoundFromTheModuleDirectoryAndFromAnywhereBelowIt() {
        val repo = Sources.repoRoot()
        assertTrue(File(repo, "settings.gradle.kts").isFile)
        assertTrue(File(Sources.appRoot(), "src/main/AndroidManifest.xml").isFile)
        assertTrue(Sources.mainDir().isDirectory && Sources.domainDir().isDirectory)
        assertEquals(repo, Sources.findRoot(File(repo, "app/src/test")))
        assertEquals(repo, Sources.findRoot(repo))
    }

    @Test
    fun findRootFailsOutsideARepository() {
        val outside = Files.createTempDirectory("sources-outside").toFile()
        try {
            Sources.findRoot(outside)
            fail("a directory with no settings.gradle.kts above it has no repository root")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message!!.contains("settings.gradle.kts"))
        } finally {
            outside.delete()
        }
    }

    @Test
    fun aDeclarationIsFoundWithItsModifiersReceiverAndTypeParameters() {
        assertTrue(SourceText.declares(sample, "class Alpha"))
        assertTrue(SourceText.declares(sample, "fun shout"))
        assertTrue(SourceText.declares(sample, "fun load"))
        assertTrue(SourceText.declares(sample, "object Registry"))
        assertTrue(SourceText.declares(sample, "class Beta"))
        assertFalse("a prefix of a name is not the name", SourceText.declares(sample, "class Alph"))
        assertFalse("a call is not a declaration", SourceText.declares(sample, "fun println"))
    }

    @Test
    fun aBodyIsCutAtTheBraceThatBalancesItsOpeningOne() {
        val alpha = SourceText.body(sample, "class Alpha")
        assertTrue(alpha.startsWith("class Alpha(val a: Int)"))
        assertTrue("braces inside strings and chars do not count", alpha.contains("fun inner()") && alpha.trimEnd().endsWith("}"))
        assertFalse("the next declaration is outside", alpha.contains("shout"))
        val load = SourceText.body(sample, "fun load")
        assertTrue("a default lambda in the parameters is not the body", load.contains("return block()"))
        assertFalse(load.contains("Registry"))
    }

    @Test
    fun aDeclarationWithoutBracesEndsWithItsStatement() {
        assertEquals("""fun String.shout(): String = uppercase() + "!"""", SourceText.body(sample, "fun shout").removePrefix("internal "))
        val registry = SourceText.body(sample, "object Registry")
        assertTrue(registry.contains("2,") && registry.trimEnd().endsWith("}"))
        assertEquals("class Beta", SourceText.body(sample, "class Beta"))
        assertTrue(SourceText.body(sample, "class Gamma").endsWith("fun inner() = 1 }"))
    }

    @Test
    fun commentedOutDeclarationsAreNotDeclarationsInCode() {
        val code = SourceText.stripComments(sample)
        assertFalse(code.contains("Ghost") || code.contains("Phantom"))
        assertEquals("a stripped text keeps its line count", sample.lines().size, code.lines().size)
        assertTrue(SourceText.stripComments("val url = \"http://x\" // note").contains("http://x"))
        assertFalse(SourceText.stripComments("val url = \"http://x\" // note").contains("note"))
    }

    @Test
    fun aMissingOrAmbiguousDeclarationFailsLoudly() {
        try {
            SourceText.body(sample, "class Missing")
            fail("a missing declaration must not read as an empty body")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message!!.contains("Missing"))
        }
        try {
            SourceText.body("class A {\n    fun x() {}\n}\nclass B {\n    fun x() {}\n}", "fun x")
            fail("an ambiguous declaration must not silently pick one")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message!!.contains("2 times"))
        }
        try {
            SourceText.body(sample, "Alpha")
            fail("a declaration needs its keyword")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("class Foo"))
        }
    }

    @Test
    fun packagesFeaturesAndLayersAreUnionsOfTheirFilesAtAnyDepth() {
        val home = Sources.main("presentation/home")
        val dotted = Sources.main("presentation.home")
        assertEquals("dots and slashes both name a package", home.files.map { it.path }, dotted.files.map { it.path })
        assertTrue(home.files.all { it.path.startsWith("app/src/main/java/com/zyke/message/presentation/home/") })
        assertTrue("a package set sees nested packages", Sources.main("presentation/dashboard").files.any { "/components/" in it.path })
        assertTrue(Sources.main("presentation/dashboard").under("components").files.all { "/components/" in it.path })
        val ai = Sources.feature("ai")
        val layers = listOf("/presentation/ai/", "/data/ai/", "/domain/ai/")
        assertTrue("a feature spans the layers", layers.all { layer -> ai.files.any { layer in it.path } })
        assertTrue(Sources.layer("notifications").files.all { "/notifications/" in it.path })
        assertTrue(Sources.allMain().files.size > Sources.layer("presentation").files.size)
        assertTrue("a snippet is looked up in the union", "class SourcesTest" !in Sources.allMain())
    }

    @Test
    fun aSymbolIsFoundInTheFileThatDeclaresItAndSlicedOutOfIt() {
        val file = Sources.declaring("class AiHub")
        assertEquals("AiHub.kt", file.name)
        assertTrue(file.body("class AiHub").startsWith("class AiHub"))
        assertEquals(file.path, Sources.declaringInApp("class AiHub").path)
    }

    @Test
    fun aroundIsTheSiblingsOfTheFileThatDeclaresASymbol() {
        val around = Sources.around("class AiHub")
        assertTrue(around.files.all { it.path.substringBeforeLast('/') == Sources.declaring("class AiHub").path.substringBeforeLast('/') })
        assertTrue(around.files.size > 1)
    }

    @Test
    fun aMissingPackageFailsInsteadOfPassingEveryNegativeRule() {
        try {
            Sources.main("presentation/does_not_exist")
            fail("an empty set would make every 'no file contains' rule pass")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message!!.contains("does_not_exist"))
        }
        try {
            Sources.feature("does_not_exist")
            fail("a feature that does not exist must fail")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message!!.contains("does_not_exist"))
        }
    }
}
