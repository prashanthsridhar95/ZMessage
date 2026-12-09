package com.zyke.message

import com.zyke.message.testsupport.Sources
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * Zyke Phone (docs/SUITE.md, section 4): becoming the default phone app is an opt-in of its own (InCallPolicyTest), a call only ever starts from a tap, the call log is changed only on
 * command, the one exported door takes a number and nothing else, nothing is touched in Demo mode, and nothing about a call is kept.
 */
class PhonePolicyTest {
    private val android = "http://schemas.android.com/apk/res/android"
    private val manifest: Element = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        .parse(Sources.appFile("src/main/AndroidManifest.xml")).documentElement

    private fun elements(tag: String): List<Element> =
        manifest.getElementsByTagName(tag).let { list -> (0 until list.length).map { list.item(it) as Element } }

    private fun names(parent: Element, tag: String, attr: String): List<String> =
        parent.getElementsByTagName(tag).let { list -> (0 until list.length).map { (list.item(it) as Element).getAttributeNS(android, attr) } }

    /** Phase 1's code: Zyke Phone's screens, port adapters and rules, apart from the opt-in in-call code under `incall` (InCallPolicyTest). */
    private val phoneCode: String get() = (Sources.presentation("phone").files + Sources.data("phone").files + Sources.domain("phone").files)
        .filterNot { "/incall/" in it.path }.joinToString("\n") { it.code }

    @Test
    fun itNeverScreensCallsBlocksOnlyThroughThePhonesOwnListAndTheCallServiceIsAnOptInOfItsOwn() {
        val forbidden = Regex("""CallScreeningService|ANSWER_PHONE_CALLS|MANAGE_OWN_CALLS|acceptRingingCall|endCall|BLOCKED_NUMBERS""")
        assertFalse(forbidden.containsMatchIn(Sources.allMain().code))
        val permissions = elements("uses-permission").map { it.getAttributeNS(android, "name") }
        assertFalse("android.permission.ANSWER_PHONE_CALLS" in permissions)
        // Blocking is Android's own blocked list, in one adapter; the SIM list is the one use of READ_PHONE_STATE, in the call placer.
        val blocking = Sources.allMain().files.filter { "BlockedNumberContract" in it.code }.map { it.name }
        assertEquals(listOf(Sources.declaring("class NumberBlockerAdapter").name), blocking)
        val phoneState = Sources.allMain().files.filter { "callCapablePhoneAccounts" in it.code }.map { it.name }.toSet()
        assertEquals(setOf(Sources.declaring("class CallPlacerAdapter").name, Sources.declaring("class TelecomCallBridge").name), phoneState)
        // Phase 1's screens and adapters never touch the call service or the role: that is the opt-in code, in the incall packages.
        assertFalse(Regex("""InCallService|ROLE_DIALER|RoleManager""").containsMatchIn(phoneCode))
        assertEquals(1, elements("service").count { "InCall" in it.getAttributeNS(android, "name") })
    }

    @Test
    fun aCallIsPlacedInOnePlaceAndOnlyFromATap() {
        val placing = Sources.allMain().files.filter { Regex("""\bplaceCall\(|ACTION_CALL\b""").containsMatchIn(it.code) }
        assertEquals(listOf(Sources.declaring("class CallPlacerAdapter").name), placing.map { it.name })
        assertFalse("ACTION_CALL needs no permission dance: placeCall and ACTION_DIAL only", "ACTION_CALL" in Sources.declaring("class CallPlacerAdapter").code)
        // The view model asks the port from the one place that carries out a button (PhoneActions), never from a collector or an init block.
        val callers = Sources.presentation("phone").files.filter { Regex("""\.place\(""").containsMatchIn(it.code) }.map { it.name }
        assertEquals(listOf(Sources.declaring("class PhoneActions").name), callers)
        val adapter = Sources.declaring("class CallPlacerAdapter").code
        assertTrue("TelecomManager" in adapter && "ACTION_DIAL" in adapter && "EXTRA_EXCLUDE_COMPONENTS" in adapter)
    }

    @Test
    fun theCallLogIsChangedOnlyByTheAdapterAndOnlyToDeleteOrMarkSeen() {
        val writers = Sources.allMain().files.filter { Regex("""CallLog\.Calls\.CONTENT_URI""").containsMatchIn(it.code) }.map { it.name }
        assertEquals(listOf(Sources.declaring("class CallLogAdapter").name), writers)
        val adapter = Sources.declaring("class CallLogAdapter").code
        assertEquals(2, Regex("""resolver\.delete\(""").findAll(adapter).count())
        assertEquals(1, Regex("""resolver\.update\(""").findAll(adapter).count())
        assertFalse("never adds an entry", "resolver.insert(" in adapter)
        // Both writes sit behind a command: Delete and Clear ask for WRITE_CALL_LOG first.
        val actions = Sources.declaring("class PhoneActions").code
        assertTrue("fun withWriteAccess" in actions && "Dialog.ExplainWrite" in actions)
        val model = Sources.declaring("class PhoneViewModel").code
        assertTrue("actions.withWriteAccess { delete(" in model && "actions.withWriteAccess { clearAll() }" in model)
    }

    @Test
    fun theOneExportedDoorTakesADialIntentAndNeverCalls() {
        val door = elements("activity").single { it.getAttributeNS(android, "name") == ".presentation.phone.PhoneDialActivity" }
        assertEquals("true", door.getAttributeNS(android, "exported"))
        assertEquals("true", door.getAttributeNS(android, "excludeFromRecents"))
        val filters = door.getElementsByTagName("intent-filter")
        assertEquals(2, filters.length)
        for (i in 0 until filters.length) {
            val filter = filters.item(i) as Element
            assertEquals(listOf("android.intent.action.DIAL"), names(filter, "action", "name"))
            assertEquals(listOf("android.intent.category.DEFAULT"), names(filter, "category", "name"))
            assertTrue(names(filter, "data", "scheme").all { it == "tel" })
        }
        val code = Sources.declaring("class PhoneDialActivity").code
        assertTrue("SuiteLinks.dial(" in code && "Intent.ACTION_DIAL" in code)
        assertFalse(Regex("""placeCall|ACTION_CALL|CallPlacer|container|ZykeMessagesApplication|Log\.""").containsMatchIn(code))
        // The app's own activity stays private.
        val app = elements("activity").single { it.getAttributeNS(android, "name") == ".presentation.phone.PhoneActivity" }
        assertEquals("false", app.getAttributeNS(android, "exported"))
        assertEquals(0, app.getElementsByTagName("intent-filter").length)
    }

    @Test
    fun demoModeShowsMadeUpCallsAndTouchesNothing() {
        val module = Sources.declaring("class PhoneModule").code
        assertTrue("DemoCallLog(" in module && "NoPhoneSystem" in module && "NoCallPlacer" in module && "NoNumberBlocker" in module)
        assertEquals("call log, system, placer, the dismissals and the blocked list", 5, Regex("""if \(demo\)""").findAll(module).count())
        assertTrue("Demo dismissals live in memory only", "InMemoryCallBackDismissals()" in module)
        val screen = Sources.presentation("phone").text
        assertTrue("Demo data: made-up calls and people, nothing from your phone" in screen)
    }

    @Test
    fun permissionsAreAskedOnlyThroughTheActivityAfterAnExplanation() {
        val askers = Sources.allMain().files.filter { Regex("""RequestMultiplePermissions|requestPermissions\(""").containsMatchIn(it.code) && "/phone/" in it.path }
        assertEquals(listOf(Sources.declaring("class PhoneActivity").name), askers.map { it.name })
        // The system's dialog follows a tap on Continue or Allow (an Intent.AllowRequested), never the screen being drawn.
        val model = Sources.declaring("class PhoneActions").code
        assertEquals(1, Regex("""Effect\.Request\(""").findAll(model).count())
        assertTrue("fun allow(" in model)
        // READ_CALL_LOG is asked on Recents, not at app start: the pad works without it.
        val gate = Sources.declaring("fun CallLogGate").code
        assertTrue("AllowRequested(SuitePermission.READ_CALL_LOG)" in gate && "OpenAppSettings" in gate)
    }

    @Test
    fun nothingAboutACallIsStoredOrLogged() {
        val prefs = Sources.declaring("class PhonePrefs").code
        assertEquals(setOf("asked_permissions", "missed_seen_up_to"), Regex("""const val KEY_\w+ = "([^"]+)"""").findAll(prefs).map { it.groupValues[1] }.toSet())
        assertFalse(Regex("""AppLog|Log\.[dwei]\(|Toast""").containsMatchIn((Sources.presentation("phone").files.filter { it.name != "PhoneActivity.kt" } + Sources.data("phone").files).filterNot { "/incall/" in it.path || "/recording/" in it.path || "/screening/" in it.path }.joinToString("\n") { it.code }))
        val phone = Sources.presentation("phone")
        assertTrue("the clipboard text is read only in the number row, on the Paste tap", phone.code.count { false } == 0 &&
            Regex("""clipboard\.getText\(\)""").findAll(phone.code).count() == 1 && "clipboard.getText()" in phone.declaring("fun DigitsRow").text)
        val gate = phone.files.single { it.name == "PadClipboard.kt" }.code
        assertTrue("Paste is shown from the clipboard's description, which needs no read and shows no notice on Android 12+",
            "hasPrimaryClip()" in gate && "primaryClipDescription" in gate && "MIMETYPE_TEXT_PLAIN" in gate)
        assertFalse("the clip itself is never read to decide visibility", Regex("""primaryClip\b(?!Description)|getItemAt|coerceToText""").containsMatchIn(phone.code))
    }

    @Test
    fun theWhatsAppButtonSharesTheDialersNumberLogicAndChoice() {
        val actions = Sources.declaring("class PhoneActions").code
        assertTrue("WhatsAppTarget.choose(" in actions && "DialNumber.international(" in actions && "SuiteLinks.whatsApp(" in actions)
        val pad = Sources.declaring("fun DialPadTab").code
        assertTrue("the display speaks through the dialer's DialNumber", "DialNumber.spoken(" in Sources.presentation("phone").code)
        assertFalse("a call dials what was typed: no country chip or picker in Zyke Phone", Regex("""CountryChip|CountryPickerSheet|OpenCountries|PickCountry""").containsMatchIn(Sources.presentation("phone").code))
        assertTrue("Intent.WhatsAppTyped" in Sources.presentation("phone").code && pad.isNotEmpty())
    }

    @Test
    fun messageDetailsOfferCallAndWhatsAppOnANumber() {
        assertTrue("SenderActionsRow(message.sender)" in Sources.declaring("fun MessageDetailSheet").code)
        val row = Sources.declaring("fun SenderActionsRow").code
        assertTrue("SuiteLinks.senderActions(" in row && "AppDemo.active" in row && "AppSuiteNavigator.open(" in row)
    }
}
