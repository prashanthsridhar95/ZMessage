package com.zyke.message

import com.zyke.message.domain.phone.incall.DefaultPhoneCopy
import com.zyke.message.domain.settings.SettingsIndex
import com.zyke.message.domain.settings.SettingsPageId
import com.zyke.message.testsupport.Sources
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * Zyke Phone as the default phone app (docs/SUITE.md, phase 2): an opt-in whose code is inert without the role. What must hold however the
 * screens grow: the call service is bound by the system only, every callback and command is guarded, nothing about a call is logged or kept,
 * no emergency number is ever gated, the role is requested only on a tap, and the demo touches no telecom API.
 */
class InCallPolicyTest {
    private val android = "http://schemas.android.com/apk/res/android"
    private val manifest: Element = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        .parse(Sources.appFile("src/main/AndroidManifest.xml")).documentElement

    private fun elements(tag: String): List<Element> =
        manifest.getElementsByTagName(tag).let { list -> (0 until list.length).map { list.item(it) as Element } }

    private fun named(tag: String, name: String): Element = elements(tag).single { it.getAttributeNS(android, "name") == name }

    private fun values(parent: Element, tag: String, attr: String): List<String> =
        parent.getElementsByTagName(tag).let { list -> (0 until list.length).map { (list.item(it) as Element).getAttributeNS(android, attr) } }

    private val incallCode: String
        get() = (Sources.presentation("phone").files + Sources.data("phone").files + Sources.domain("phone").files + Sources.main("notifications").files)
            .filter { "/incall/" in it.path || it.name in notificationFiles }.joinToString("\n") { it.code }

    private val notificationFiles = setOf("ZykeInCallService.kt", "InCallNotifier.kt", "InCallActionReceiver.kt")

    @Test
    fun theCallServiceIsBoundByTheSystemOnlyAndSaysItDrawsTheCallScreen() {
        val service = named("service", ".notifications.ZykeInCallService")
        assertEquals("true", service.getAttributeNS(android, "exported"))
        assertEquals("android.permission.BIND_INCALL_SERVICE", service.getAttributeNS(android, "permission"))
        val meta = service.getElementsByTagName("meta-data").item(0) as Element
        assertEquals("android.telecom.IN_CALL_SERVICE_UI", meta.getAttributeNS(android, "name"))
        assertEquals("true", meta.getAttributeNS(android, "value"))
        assertEquals(listOf("android.telecom.InCallService"), values(service, "action", "name"))
        assertEquals("the ongoing call's notification is the service's foreground one", "phoneCall", service.getAttributeNS(android, "foregroundServiceType"))
        // Only the call service of the dialer is exported with a system-only guard; nothing else of the phase is reachable from outside.
        val screen = named("activity", ".presentation.phone.incall.InCallActivity")
        assertEquals("false", screen.getAttributeNS(android, "exported"))
        assertEquals(0, screen.getElementsByTagName("intent-filter").length)
        assertEquals("true", screen.getAttributeNS(android, "showWhenLocked"))
        assertEquals("true", screen.getAttributeNS(android, "turnScreenOn"))
        assertEquals("com.zyke.message.incall", screen.getAttributeNS(android, "taskAffinity"))
        assertFalse(screen.getAttributeNS(android, "excludeFromRecents") == "true")
        val receiver = named("receiver", ".notifications.InCallActionReceiver")
        assertEquals("false", receiver.getAttributeNS(android, "exported"))
        assertEquals(0, receiver.getElementsByTagName("intent-filter").length)
    }

    @Test
    fun theRoleNeedsTheDialAndNoOtherPermissionThanTheFullScreenNotice() {
        val door = named("activity", ".presentation.phone.PhoneDialActivity")
        val filters = door.getElementsByTagName("intent-filter")
        val actions = (0 until filters.length).map { values(filters.item(it) as Element, "action", "name") }
        assertTrue("the dial door answers ACTION_DIAL with and without a tel: number", actions.all { it == listOf("android.intent.action.DIAL") })
        val permissions = elements("uses-permission").map { it.getAttributeNS(android, "name") }
        assertTrue("android.permission.USE_FULL_SCREEN_INTENT" in permissions)
        assertTrue("android.permission.WAKE_LOCK (the proximity lock) and VIBRATE (the call cues) are the two normal permissions of the call UI",
            "android.permission.WAKE_LOCK" in permissions && "android.permission.VIBRATE" in permissions)
        // BLUETOOTH_CONNECT is not the call UI's: only Zyke Phone's settings ask it, to tell headphones from a watch (ManifestPolicyTest).
        val never = listOf("MANAGE_OWN_CALLS", "ANSWER_PHONE_CALLS", "MODIFY_AUDIO_SETTINGS")
        never.forEach { assertFalse("$it is not needed and not asked", "android.permission.$it" in permissions) }
    }

    @Test
    fun theOngoingCallShowsInTheStatusBarAsTheServicesForegroundNotification() {
        val service = Sources.declaring("class ZykeInCallService").code
        assertTrue("the service runs in the foreground with the call's notification", "ServiceCompat.startForeground(" in service && "FOREGROUND_SERVICE_TYPE_PHONE_CALL" in service)
        assertTrue("and stops when no call is left", "STOP_FOREGROUND_REMOVE" in service && "InCallNotifier(this, ::foreground)" in service)
        val notifier = Sources.declaring("class InCallNotifier").code
        // Android 12+ refuses a call-style notification from notify() unless it is a foreground service's or full-screen: never post it bare.
        assertTrue("the ongoing call goes to the foreground first", "foreground(ID_ONGOING, ongoing(live, plan.audio, styled = true))" in notifier)
        assertTrue("the ongoing call has Mute and Speaker", "InCallIntents.ACTION_MUTE" in notifier && "InCallIntents.ACTION_SPEAKER" in notifier)
        // The status bar's call chip times from the notification's time: none until the call is answered, then the moment it was.
        assertTrue("no timer before the call is answered", "setWhen(0L)" in notifier && "setWhen(call.connectedAt)" in notifier)
        assertTrue("a refused call style falls back to the plain notification", "catch (refused: IllegalArgumentException)" in notifier && "build(false)" in notifier)
        val activity = Sources.declaring("class PhoneActivity").code
        assertTrue("as the default phone app, Android 13's notification permission is asked once", "Manifest.permission.POST_NOTIFICATIONS" in activity && "KEY_ASKED_ALERTS" in activity)
    }

    @Test
    fun everyCallbackOfTheServiceAndEveryCommandOfTheControllerIsGuarded() {
        val service = Sources.declaring("class ZykeInCallService").code
        val callbacks = Regex("""override fun on\w+\(""").findAll(service).count()
        val guards = Regex("""CallGuard\.run\(""").findAll(service).count()
        assertTrue("every override of the service runs inside CallGuard ($callbacks callbacks, $guards guards)", callbacks > 0 && guards >= callbacks)
        val bridge = Sources.declaring("class TelecomCallBridge").code
        val commands = Regex("""override fun (answer|reject|rejectWithMessage|hangUp|hold|unhold|setMuted|setAudioRoute|playDtmf|stopDtmf|postDialContinue|addCall|merge|swap|split|silenceRinger|chooseAccount)\(""")
            .findAll(bridge).count()
        assertEquals("the controller's whole surface", 17, commands)
        val guarded = Regex("""(onCall|CallGuard\.run)\(""").findAll(bridge).count()
        assertTrue("each command is one guarded call", guarded >= commands)
        val guard = Sources.declaring("object CallGuard").code
        assertTrue("catch (ignored: Exception)" in guard && "AppLog.e(" in guard)
    }

    @Test
    fun nothingAboutACallIsLoggedStoredOrSent() {
        val logging = Sources.allMain().files.filter { "/incall/" in it.path || it.name in notificationFiles }.filter { "AppLog" in it.code }.map { it.name }.toSet()
        assertEquals(setOf("CallGuard.kt", "InCallActionReceiver.kt"), logging)
        val lines = Sources.declaring("object CallGuard").text.lines() + Sources.declaring("class InCallActionReceiver").text.lines()
        lines.filter { "AppLog." in it }.forEach { line ->
            assertFalse("a log line names no number, name or text: $line", Regex("""number|displayName|\bname\b|handle|schemeSpecificPart|\btext\b|title""").containsMatchIn(line))
        }
        assertFalse(Regex("""\bLog\.[dwive]\(|Toast|println\(|printStackTrace""").containsMatchIn(incallCode))
        assertFalse("no network and no file for a call", Regex("""java\.net|HttpURLConnection|OkHttp|openFileOutput|FileOutputStream|SharedPreferences|getSharedPreferences|ContentValues|\.insert\(""").containsMatchIn(incallCode))
        assertFalse("no audio capture in the call code: it lives in data/phone/recording (RecordingPolicyTest)", Regex("""MediaRecorder|AudioRecord|CAPTURE_AUDIO|RECORD_AUDIO""").containsMatchIn(incallCode))
        val prefs = Sources.declaring("class PhonePrefs").code
        assertFalse("PhonePrefs keeps no call", Regex("""call-|incall|InCall""").containsMatchIn(prefs))
    }

    @Test
    fun noEmergencyNumberIsEverGatedRedirectedOrChanged() {
        // The label is the only use of the list: the domain's call text and the call model, and nothing that places or answers a call.
        val users = (Sources.allMain() + Sources.allDomain()).files.filter { Regex("""EmergencyNumbers|isEmergency""").containsMatchIn(it.code) }.map { it.name }.toSet()
        // Recording reads it too, to REFUSE to record an emergency call; that is a gate on recording, never on a call (RecordingPolicyTest).
        // Transcribing does the same: Transcribe is not offered and the transcriber refuses; the slide answers the call as always.
        assertEquals(
            setOf("EmergencyNumbers.kt", "CallModel.kt", "CallText.kt", "RecordingRules.kt", "RecordingCoordinator.kt", "DemoRecording.kt",
                "MediaCallRecorder.kt", "CallTranscriber.kt", "SpeechCallTranscriber.kt"), users
        )
        listOf("class CallPlacerAdapter", "object CallPlacerRules", "object CallPrompt", "class PhoneActions", "class TelecomCallBridge", "class ZykeInCallService").forEach {
            assertFalse("$it must not look at emergency numbers", Regex("""(?i)emergency""").containsMatchIn(Sources.declaring(it).code))
        }
        // The one place a call is placed hands the typed digits to the phone and never branches on what they are.
        val adapter = Sources.declaring("class CallPlacerAdapter").code
        assertTrue("TelecomManager" in adapter && "placeCall(Uri.fromParts(SCHEME_TEL, number, null)" in adapter)
        val label = Sources.declaring("object CallText").code
        assertTrue("EmergencyNumbers.LABEL" in label)
        // Neither the in-call controls nor the rules hide or block a control because a call is an emergency one.
        assertFalse(Regex("""isEmergency""").containsMatchIn(Sources.declaring("object InCallRules").code))
    }

    @Test
    fun theRoleIsRequestedOnlyOnATapAndNothingRunsWithoutIt() {
        val requests = Sources.allMain().files.filter { Regex("""createRequestRoleIntent|ACTION_CHANGE_DEFAULT_DIALER""").containsMatchIn(it.code) }.map { it.name }
        assertEquals(setOf("DefaultPhoneRequest.kt", "DefaultSmsRequest.kt"), requests.toSet())
        val callers = Sources.allMain().files.filter { Regex("""DefaultPhoneRequest\.intent\(""").containsMatchIn(it.code) }.map { it.name }
        assertEquals("the page's route is the one place that asks", listOf("DefaultPhonePage.kt"), callers)
        val model = Sources.declaring("class DefaultPhoneViewModel").code
        assertEquals("the request effect is sent from one place", 1, Regex("""Effect\.LaunchRequest""").findAll(model).count())
        assertTrue("it is sent by MakeDefault only", "Intent.MakeDefault -> makeDefault()" in model && "private fun makeDefault()" in model)
        assertFalse("no role request in an init block, a collector or a lifecycle callback", Regex("""init \{[^}]*LaunchRequest""").containsMatchIn(model))
        val activities = Sources.allMain().files.filter { Regex("""RoleManager""").containsMatchIn(it.code) }.map { it.name }.toSet()
        assertEquals(setOf("DefaultPhoneRequest.kt", "DialerRoleAdapter.kt", "DefaultSmsRequest.kt", "DefaultSmsRole.kt"), activities)
        // The call service never starts anything but the call screen, by name, and never reaches the demo.
        assertFalse(Regex("""DemoInCall|EXTRA_DEMO""").containsMatchIn(Sources.declaring("class ZykeInCallService").code + Sources.declaring("class TelecomCallBridge").code))
    }

    @Test
    fun theDemoTouchesNoTelecomApi() {
        val demo = Sources.declaring("class DemoInCall").code
        assertFalse(Regex("""android\.|Telecom|InCallService|Call\b\.\w+\(""").containsMatchIn(demo))
        val activity = Sources.declaring("class InCallActivity").code
        assertTrue("the made-up call uses its own ports", "DemoInCall(System::currentTimeMillis)" in activity && "NoContactsRepository" in activity)
        // The made-up and the real ports are chosen in one place, by the demo flag of the intent.
        assertEquals(1, Regex("""if \(demoMode\) \{""").findAll(activity).count())
        val page = Sources.declaring("class DefaultPhoneViewModel").code
        assertTrue("a real call refuses the test", "calls.snapshot.value.hasLive" in page)
        // DefaultPhoneRequest alone names TelecomManager, for the change-default-dialer screen before Android 10.
        val screens = Sources.presentation("phone").files.filter { "/incall/" in it.path && it.name != "DefaultPhoneRequest.kt" }.joinToString("\n") { it.code }
        assertFalse("no screen of the call UI reads the phone's call service or the container", Regex("""TelecomCallBridge|InCallService|android\.telecom|AppContainer|\.container\b""").containsMatchIn(screens))
    }

    @Test
    fun theWakeLockIsTheProximityOneOnlyAndIsLetGoOnEveryWayOut() {
        val everywhere = Sources.allMain().files.filter { it.name != "ProximityScreen.kt" }.joinToString("\n") { it.code }
        assertFalse("no other file takes a wake lock", Regex("""newWakeLock|WakeLock|PARTIAL_WAKE_LOCK|FULL_WAKE_LOCK|FLAG_KEEP_SCREEN_ON|keepScreenOn""").containsMatchIn(
            everywhere))
        val adapter = Sources.declaring("class ProximityScreen").code
        assertTrue("only the proximity level", Regex("""newWakeLock\(PowerManager\.PROXIMITY_SCREEN_OFF_WAKE_LOCK""").containsMatchIn(adapter))
        assertFalse("never another level", Regex("""PARTIAL|FULL_WAKE|SCREEN_DIM|SCREEN_BRIGHT|ACQUIRE_CAUSES_WAKEUP""").containsMatchIn(adapter))
        assertTrue("support is checked first", "isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)" in adapter)
        assertTrue("it has a time limit", Regex("""acquire\(MAX_HOLD_MS\)""").containsMatchIn(adapter))
        assertTrue("release waits for the phone to leave the ear", "RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY" in adapter)
        assertTrue("every step is guarded", adapter.split("try {").size - 1 >= 2 && "CallGuard.failed" in adapter)
        val service = Sources.declaring("class ZykeInCallService").code
        assertTrue("the service lets go when it goes down and when no call is left", "proximity?.release()" in service && "proximity?.set(false)" in service)
        assertTrue("the lock follows the domain rule and the open panels", "ProximityRules.shouldTurnScreenOff(" in service && "InCallOverlays.isOpen" in service)
        val rules = Sources.declaring("object ProximityRules").code
        assertTrue("a ringing call, a held call, the speaker, a headset and an open panel never turn the screen off",
            "CallState.Dialing" in rules && "CallState.Active" in rules && "CallAudioRoute.Earpiece" in rules && "!overlaysOpen" in rules && "Ringing" !in rules.substringAfter("fun shouldTurnScreenOff"))
    }

    @Test
    fun theCallScreenIsReachableAtOnceAndHandsOverToTheLockScreenOnlyWhenLeaving() {
        val adapter = Sources.declaring("class CallPlacerAdapter").code
        assertTrue("the screen opens before the phone reports the call, only when Zyke Phone is the default", adapter.indexOf("showCallScreen(number)") in 0 until adapter.indexOf("telecom.placeCall(") && "AppDialerRole.isDefault()" in adapter)
        val activity = Sources.declaring("class InCallActivity").code
        assertTrue("requestDismissKeyguard is asked only for an Unlock effect", activity.split("requestDismissKeyguard").size - 1 == 1 && "Effect.Unlock -> unlockIfLocked()" in activity)
        val model = Sources.declaring("class InCallViewModel").code
        assertEquals("the screen answers only on an Answer tap and for the notification's Answer, never by itself", 2, Regex("""controller\.answer\(""").findAll(model).count())
    }

    @Test
    fun theCallControlsAreLabelledTargetsAndTheStateIsAnnounced() {
        val parts = Sources.presentation("phone").files.filter { "/incall/" in it.path }
        val code = parts.joinToString("\n") { it.code }
        assertFalse("every tap goes through tappable, which carries the role", Regex("""\.clickable\(""").containsMatchIn(code))
        assertTrue("LiveRegionMode.Polite" in code && "liveRegion" in code)
        assertFalse("no literal colour and no one-off motion in the call UI", Regex("""Color\(\s*0x|Color\.(Black|White)\b|(?<![\w.])(tween|spring)\s*\(|rememberInfiniteTransition""").containsMatchIn(code))
        assertTrue("the end of a call can always be reached by touch", "CallEndButton(" in code && "CallPebbleButton(" in code)
    }

    @Test
    fun theOptInPageIsInPhonesMenuAndInSettingsWithSearchEntriesAndNeverNags() {
        val route = Sources.declaring("fun SettingsRoute").text
        assertTrue("SettingsGroup.DEFAULT_PHONE -> com.zyke.message.presentation.suite.DefaultPhoneContent()" in route)
        assertTrue(SettingsIndex.all.count { it.page == SettingsPageId.DEFAULT_PHONE } >= 2)
        val menu = Sources.declaring("fun PhoneMenu").code
        assertTrue("Intent.OpenDefaultPhone" in menu && "DropdownMenu(" in menu)
        // Opening the page asks nothing: the role is asked for by the button, and the application never starts the request.
        assertFalse(Regex("""DefaultPhoneRequest|createRequestRoleIntent|ROLE_DIALER""").containsMatchIn(Sources.declaring("class ZykeMessagesApplication").code))
        assertFalse(Regex("""DefaultPhoneRequest|createRequestRoleIntent|ROLE_DIALER""").containsMatchIn(Sources.declaring("class PhoneActivity").code))
        val page = Sources.declaring("fun DefaultPhonePage").text
        assertEquals("Make Zyke Phone my default", DefaultPhoneCopy.MAKE)
        assertEquals("Not now", DefaultPhoneCopy.NOT_NOW)
        assertEquals("Test the call screen", DefaultPhoneCopy.TEST)
        assertTrue("Emergency calls always work" in DefaultPhoneCopy.WHAT_CHANGES && "Phone app" in DefaultPhoneCopy.SWITCH_BACK)
        assertTrue("the explanation comes before the buttons", page.indexOf("DefaultPhoneCopy.WHAT_CHANGES") < page.indexOf("DefaultPhoneCopy.MAKE"))
        assertTrue("the two buttons are one equal pair", "SuiteActionPair(" in page)
    }
}
