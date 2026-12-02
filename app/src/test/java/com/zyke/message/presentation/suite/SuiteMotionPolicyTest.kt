package com.zyke.message.presentation.suite

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The suite's shared motion kit (docs/SUITE_DESIGN.md, section 7a): every helper goes through the funnel, nothing loops, and the kit is documented. */
class SuiteMotionPolicyTest {
    private val kit get() = Sources.declaring("fun SuiteTicker")

    private val code get() = kit.text.lines().map { it.substringBefore("//") }
        .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("/*") || it.trimStart().startsWith("import ") }
        .joinToString("\n")

    @Test
    fun theKitUsesTheFunnelAndNeverLoops() {
        assertFalse("no raw spec", Regex("""(?<![\w.])(tween|spring|snap|keyframes)\s*[(<]""").containsMatchIn(code))
        assertFalse("no loop", Regex("""rememberInfiniteTransition|infiniteRepeatable|RepeatMode""").containsMatchIn(code))
        assertTrue("every helper asks the funnel", Regex("(?m)^@Composable").split(code).drop(1).all { "rememberMotion()" in it || "SlideSwap(" in it ||
            "enterOnce(" in it || "pressFeedback(" in it || "rememberEnterGate()" in it || "TickerChar(" in it })
    }

    @Test
    fun everyHelperIsInTheDesignDoc() {
        val doc = Sources.text("docs/SUITE_DESIGN.md")
        listOf("rememberSuiteEntrance", "suiteEnter", "suitePress", "SuiteTabSwap", "SuiteExpand", "suitePop", "SuiteTicker").forEach {
            assertTrue("$it is missing from docs/SUITE_DESIGN.md", it in doc)
        }
    }
}
