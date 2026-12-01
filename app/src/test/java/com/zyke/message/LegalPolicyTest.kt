package com.zyke.message

import com.zyke.message.domain.legal.LegalInfo
import com.zyke.message.domain.legal.LegalText
import com.zyke.message.domain.legal.OpenSourceNotices
import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Privacy and terms page and the Open-source licences page say what the app really does, and cannot drift from it:
 * every manifest permission is explained, the hosts the page names are the hosts in the code, every dependency is credited.
 * This keeps the words honest; it is not a legal review (see docs/LEGAL_NOTES.md).
 */
class LegalPolicyTest {
    /** The text of the file that declares [symbol], wherever it lives. */
    private fun main(symbol: String) = Sources.declaring(symbol).text

    @Test
    fun everyManifestPermissionIsExplainedOnThePage() {
        val manifest = Sources.appText("src/main/AndroidManifest.xml")
        val declared = Regex("""<uses-permission\s+android:name="android\.permission\.([A-Z_]+)"""").findAll(manifest).map { it.groupValues[1] }.toSet()
        assertTrue("no permissions found", declared.isNotEmpty())
        assertEquals("LegalText.permissions must list exactly the manifest's permissions", declared, LegalText.permissions.toSet())
        val text = LegalText.fullText()
        declared.forEach { assertTrue("$it is not explained in LegalText", it in text) }
        val privacyDoc = Sources.text("docs/PRIVACY.md")
        declared.forEach { assertTrue("$it is not mentioned in docs/PRIVACY.md", it in privacyDoc) }
    }

    @Test
    fun theHostsOnThePageAreTheHostsInTheCode() {
        val hostPattern = Regex("""https://([a-z0-9.]+)/""")
        val files = listOf(
            "class LogoFetcher", "class QuoteFetcher", "class FlightFetcher", "class TrainFetcher",
            "class DriveBackupClient", "fun ImageSearchSheet", "class TileFetcher"
        )
        val inCode = files.flatMap { f -> hostPattern.findAll(main(f)).map { it.groupValues[1] }.toList() }.toSet()
        assertEquals("the hosts named by LegalText.networkHosts differ from the hosts in the network code", inCode, LegalText.networkHosts)
        val text = LegalText.fullText()
        val doc = Sources.text("docs/PRIVACY.md")
        LegalText.networkHosts.forEach {
            assertTrue("$it missing from the page text", it in text)
            assertTrue("$it missing from docs/PRIVACY.md", it in doc)
        }
    }

    @Test
    fun theTrainProviderIsNamedEverywhere_andTheOldUnofficialSourcesAreGone() {
        val text = LegalText.fullText()
        val notice = Sources.text("NOTICE")
        val privacy = Sources.text("docs/PRIVACY.md")
        val notes = Sources.text("docs/LEGAL_NOTES.md")
        val architecture = Sources.text("docs/ARCHITECTURE.md")
        val security = Sources.text("SECURITY.md")
        assertEquals("indianrailapi.com", LegalText.HOST_TRAINS)
        for ((name, doc) in listOf("the page" to text, "PRIVACY.md" to privacy, "LEGAL_NOTES.md" to notes, "NOTICE" to notice, "ARCHITECTURE.md" to architecture, "SECURITY.md" to security)) {
            assertTrue("indianrailapi.com missing from $name", "indianrailapi.com" in doc)
            for (gone in listOf("confirmtkt", "railyatri.in", "ixigo.com", "enquiry.indianrail.gov.in", "trainman.in", "runningstatus.in", "Probe train sources")) {
                assertFalse("$gone is still in $name", gone in doc)
            }
        }
        // What is sent: the number, the day, the person's own key, over HTTPS; the key stays on the phone.
        val lower = text.lowercase()
        assertTrue("your own train data key" in lower && "https" in lower && "not backed up" in lower)
        assertTrue("train number" in privacy.lowercase() && "journey date" in privacy.lowercase() && "key" in privacy.lowercase() && "https" in privacy.lowercase())
        // The provider's terms and prices are unchecked, and the notes say so.
        assertTrue("unverified" in notes.lowercase() && "indianrailapi.com" in notes)
        assertTrue(Regex("(?i)terms").containsMatchIn(notes.substringAfter("Live train status source").substringBefore("\n")))
    }

    @Test
    fun theLegalPagesAreReachableFromSettings() {
        val screen = main("fun SettingsRoute")
        assertTrue("SettingsGroup.LEGAL -> LegalContent(" in screen)
        assertTrue("SettingsGroup.LICENCES -> LicencesContent()" in screen)
        // The point-of-use links: both SMS-sending features, and the first-run screen.
        assertTrue("SeeWhatIsSentLink()" in main("fun CodeSharingEntry"))
        assertTrue("SeeWhatIsSentLink()" in main("class BalanceTarget"))
        assertTrue("By continuing you agree to the Terms and Privacy" in main("fun WelcomeBack"))
    }

    @Test
    fun theOperatorDetailsLiveInOnePlaceAndAreFlaggedForTheOwner() {
        val info = Sources.declaring("object LegalInfo").text
        assertTrue("LegalInfo must carry a TODO(owner) to confirm the name and address", "TODO(owner)" in info)
        // The app's code never spells the operator out itself; it all comes from LegalInfo.
        val offenders = Sources.allMain().files.filter { LegalInfo.CONTACT_EMAIL in it.text }.map { it.name }
        assertEquals(emptyList<String>(), offenders)
    }

    @Test
    fun everyDependencyIsCreditedOnTheLicencesPage() {
        val covered = OpenSourceNotices.coveredCoordinates
        val toml = Sources.text("gradle/libs.versions.toml").substringAfter("[libraries]").substringBefore("[plugins]")
        val coordinates = toml.lines().mapNotNull { line ->
            val module = Regex("""module\s*=\s*"([^"]+)"""").find(line)?.groupValues?.get(1)
            val group = Regex("""group\s*=\s*"([^"]+)"""").find(line)?.groupValues?.get(1)
            val name = Regex("""name\s*=\s*"([^"]+)"""").find(line)?.groupValues?.get(1)
            module ?: if (group != null && name != null) "$group:$name" else null
        }
        assertTrue("no libraries parsed from libs.versions.toml", coordinates.size > 10)
        coordinates.forEach { assertTrue("$it is not credited in OpenSourceNotices", it in covered) }
        // Libraries written straight into a build file.
        listOf("app/build.gradle.kts", "wear/build.gradle.kts").forEach { path ->
            Regex(""""([a-z0-9.\-]+:[a-z0-9.\-]+):[0-9][^"]*"""").findAll(Sources.text(path)).map { it.groupValues[1] }.forEach {
                assertTrue("$it (in $path) is not credited in OpenSourceNotices", it in covered)
            }
        }
    }

    @Test
    fun theFontAndTheNoticeFileAreInTheRepository() {
        assertTrue(Sources.text("third_party/fonts/PlusJakartaSans-OFL.txt").isNotEmpty())
        assertEquals(
            "NOTICE is generated from OpenSourceNotices.noticeFileText(); regenerate it when the list changes",
            OpenSourceNotices.noticeFileText(), Sources.text("NOTICE")
        )
    }

    @Test
    fun theDocsSayTheyAreNotLegalAdvice() {
        val notes = Sources.text("docs/LEGAL_NOTES.md").lowercase()
        assertTrue("lawyer" in notes && "not legal advice" in notes)
        assertTrue("restricted" in notes && "send_sms" in notes)
    }

    @Test
    fun theWhatsAppDialerIsExplainedOnThePageAndInThePrivacyNotes() {
        val page = LegalText.fullText()
        val notes = Sources.text("docs/PRIVACY.md")
        for ((name, body) in listOf("the page" to page, "PRIVACY.md" to notes)) {
            assertTrue("$name must say what is launched", "launches WhatsApp with the number you typed" in body)
            assertTrue("$name must say chats are never seen", "never sees your chats" in body)
            assertTrue("$name must name the link", "wa.me" in body)
            assertTrue("$name must say why the two package names are asked about", "package names" in body)
        }
        // It is explained as what it is: no permission was added for it and no host (the link is handed to the phone, not requested by the app).
        assertFalse(LegalText.permissions.any { "QUERY_ALL_PACKAGES" in it })
        assertFalse(LegalText.networkHosts.any { "wa.me" in it })
        assertTrue("com.whatsapp.w4b" in notes && "com.whatsapp" in notes)
    }
}
