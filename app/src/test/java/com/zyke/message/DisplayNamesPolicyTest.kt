package com.zyke.message

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every notification, widget and digest line names a sender or payee through the one resolver, `DisplayNames` in :domain, so a
 * nickname the person gave shows there as it does on screen. Like the other policy tests it reads the sources.
 */
class DisplayNamesPolicyTest {
    private fun appRoot(): File = listOf(".", "app").map { File(it) }.first { File(it, "src/main/java").isDirectory }
    private fun repoRoot(): File = appRoot().canonicalFile.let { if (it.name == "app") it.parentFile else it }
    private val main get() = File(appRoot(), "src/main/java/com/zyke/message")
    private val insights get() = File(repoRoot(), "domain/src/main/kotlin/com/zyke/message/domain/insights")

    @Test
    fun theDigestAndTheOtherSummariesNameThingsThroughTheResolver() {
        for (name in listOf("DailyDigest.kt", "WeeklySummary.kt", "HeadsUp.kt")) {
            assertTrue("$name uses DisplayNames", "DisplayNames." in File(insights, name).readText())
        }
        assertTrue("the digest does not build names from raw sender ids", "message.sender" !in File(insights, "DailyDigest.kt").readText())
    }

    @Test
    fun aLiveTextGetsTheNicknamesBeforeAnyAlertIsPosted() {
        val receiver = File(main, "notifications/IncomingTexts.kt").readText()
        assertTrue("nicknames applied to the classified live text", "NicknameStage.apply(" in receiver && "container.messageClassifier.classify(" in receiver)
        val alerts = File(main, "notifications/LiveAlerts.kt").readText()
        assertTrue("the code alert names its sender through the resolver", "DisplayNames.sender(message" in alerts)
    }

    @Test
    fun noModelIsAskedForANameInNotifications() {
        val files = File(main, "notifications").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        val offenders = files.filter { "DisplayNames" in it.readText() && Regex("""AiHub|domain\.ai\b|data\.ai\.""").containsMatchIn(it.readText()) }
        assertFalse("the resolver is rules only: ${offenders.map { it.name }}", offenders.isNotEmpty())
    }
}
