package com.zyke.message

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every notification, widget and digest line names a sender or payee through the one resolver, `DisplayNames` in :domain, so a
 * nickname the person gave shows there as it does on screen. Like the other policy tests it reads the sources.
 */
class DisplayNamesPolicyTest {
    /** The text of the file that declares [symbol] (`"object LiveAlerts"`), wherever it lives. */
    private fun text(symbol: String) = Sources.declaring(symbol).text

    @Test
    fun theDigestAndTheOtherSummariesNameThingsThroughTheResolver() {
        for (name in listOf("object DailyDigest", "class WeeklySummary", "class HeadsUpKind")) {
            assertTrue("$name uses DisplayNames", "DisplayNames." in text(name))
        }
        assertTrue("the digest does not build names from raw sender ids", "message.sender" !in text("object DailyDigest"))
    }

    @Test
    fun aLiveTextGetsTheNicknamesBeforeAnyAlertIsPosted() {
        val receiver = text("object IncomingTexts")
        assertTrue("nicknames applied to the classified live text", "NicknameStage.apply(" in receiver && "container.messageClassifier.classify(" in receiver)
        val alerts = text("object LiveAlerts")
        assertTrue("the code alert names its sender through the resolver", "DisplayNames.sender(message" in alerts)
    }

    @Test
    fun noModelIsAskedForANameInNotifications() {
        val files = Sources.layer("notifications").files
        val offenders = files.filter { "DisplayNames" in it.text && Regex("""AiHub|domain\.ai\b|data\.ai\.""").containsMatchIn(it.text) }
        assertFalse("the resolver is rules only: ${offenders.map { it.name }}", offenders.isNotEmpty())
    }
}
