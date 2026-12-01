package com.zyke.message

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Demo mode must show only made-up data and touch nothing real. These tests read the sources, so a change that opens a path
 * from the demo to the person's own preferences, files, notifications, backups or the network fails the build.
 */
class DemoPolicyTest {
    /** The text of the file that declares [symbol] (`"object DemoMode"`), wherever it lives. */
    private fun text(symbol: String) = Sources.declaring(symbol).text
    private fun kotlinFiles() = Sources.allMain().files

    /** Every `by lazy` store in the container is built from `context` (which is a DemoContext in Demo mode), never from another context. */
    @Test fun theContainerBuildsEveryStoreFromItsOwnContext_andSwapsTheInbox() {
        val container = diWiring()
        val built = Regex("""\w+Impl\(([^)]*)\)""").findAll(container).map { it.groupValues[1] }.toList()
        assertTrue("stores are built from `context` only: $built", built.size > 30 && built.all { it == "context" || it == "smsDataSource" })
        assertTrue(container.contains("if (demo) DemoSmsRepository(demoData().messages) else SmsRepositoryImpl(smsDataSource)"))
        assertTrue("no disk cache of demo messages", container.contains("if (demo) NoClassificationCache else EncryptedClassificationCache"))
        assertTrue("no logo or picture downloads", container.contains("ImageStore(context, offline = demo)"))
        assertTrue("fixed market prices", container.contains("fixedQuotes = if (demo) demoData().quotes else null"))
        assertTrue("no Drive sign-in in the demo", container.contains("if (demo) null else"))
        assertTrue(container.contains("if (demo) DemoSeeder.seed(this, demoData)"))
        val app = text("class ZykeMessagesApplication")
        assertTrue(app.contains("AppContainer(com.zyke.message.data.demo.DemoContext(this), demo = true)"))
        // The switch is read before anything that can consult it.
        assertTrue(app.indexOf("DemoMode.init(this)") in 0 until app.indexOf("container.warmUp()"))
    }

    @Test fun theDemoContextHasNoWayBackToTheRealStorage() {
        val context = text("class DemoContext")
        for (member in listOf("getSharedPreferences", "getFilesDir", "getCacheDir", "getDatabasePath", "openFileOutput", "openFileInput", "getApplicationContext", "getDir", "deleteSharedPreferences", "moveSharedPreferencesFrom")) {
            assertTrue("DemoContext must override $member", context.contains("fun $member("))
        }
        assertFalse("DemoContext must not hand out the base context", Regex("""\bbaseContext\b|\bgetBaseContext\b""").containsMatchIn(context))
        // The only real thing the demo package reads or writes is its own switch file.
        val real = Regex("""getSharedPreferences\(([^,)]+)""")
        val demoFiles = Sources.data("demo").files
        val used = demoFiles.flatMap { f -> real.findAll(f.text).map { it.groupValues[1].trim() } }.filter { !it.startsWith("name:") }
        assertTrue("only DemoMode.PREFS may be opened for real: $used", used.all { it == "PREFS" })
    }

    @Test fun theSwitchFileIsLeftOutOfEveryBackup() {
        val backup = text("object PrefsBackup")
        assertTrue(Regex("""EXCLUDED = setOf\([^)]*"demo_mode"""").containsMatchIn(backup))
        assertEquals("demo_mode", Regex("""const val PREFS = "([^"]+)"""").find(Sources.data("demo").declaring("object DemoMode").text)!!.groupValues[1])
        assertTrue(backup.contains("check(!com.zyke.message.data.demo.DemoMode.active)"))
        // Android's own backup takes only the encrypted file (ManifestPolicyTest); and the backup engine, runner, scheduler and job refuse in the demo.
        for (f in listOf("class BackupEngine", "class BackupRunner", "class BackupScheduler", "class BackupJobService")) {
            assertTrue("$f must refuse to run in Demo mode", text(f).contains("DemoMode.active"))
        }
        assertTrue("Delete all must not reach the real files from the demo", text("object DataWipe").contains("DemoMode.active"))
    }

    @Test fun nothingIsPostedScheduledOrReadInTheBackgroundWhileDemoIsOn() {
        for (f in listOf(
            "object IncomingTexts", "class DigestReceiver", "class WeeklyReceiver", "class BootReceiver",
            "object ReminderAlarms", "class DigestScheduler", "class WeeklyScheduler", "object LiveAlerts",
            "class MarketCloseReceiver", "class MarketCloseScheduler",
            "object FlightTrackingControl", "object TrainTrackingControl",
            // The service and notifier of both kinds are the shared classes (the thin Flight/Train ones only name them; TripTrackingPolicyTest).
            "class TripTrackingControl", "class TripTrackingService", "class TripNotifier",
            "object CodeSharer", "class CodeShareStatusReceiver", "fun CodeSharingEntry",
            "object BalanceRequester", "class BalanceTarget", "object BalanceRefresher", "class BalanceRefreshReceiver",
            "object DigestProvider", "class DaysAheadWidget", "class QuickAddWidget", "class RcsNotificationListener",
            "object AppIconSwitcher"
        )) assertTrue("$f must check the demo flag (DemoMode.active, or AppDemo.active in the UI)", text(f).let { it.contains("DemoMode.active") || it.contains("AppDemo.active") })
        val digest = text("class DigestReceiver")
        assertTrue("canNotify is false in the demo", Regex("""fun canNotify\(context: Context\): Boolean =\s*!com\.zyke\.message\.data\.demo\.DemoMode\.active""").containsMatchIn(digest))
    }

    @Test fun theDemoNeverSendsATextOrReadsContacts() {
        val container = diWiring()
        assertTrue("no code sharing in the demo", container.contains("if (demo) com.zyke.message.domain.sharing.NoCodeSharing else com.zyke.message.data.repository.CodeSharingRepositoryImpl(context)"))
        assertTrue("balance requests are in memory only in the demo", container.contains("if (demo) com.zyke.message.domain.balance.InMemoryBalanceCheck() else com.zyke.message.data.repository.BalanceCheckRepositoryImpl(context)"))
        val requester = text("object BalanceRequester")
        assertTrue("a balance request stops in the demo", requester.substringAfter("fun send(").take(200).contains("DemoMode.active"))
        // The sheet answers a Send in the demo with a labelled stand-in, before anything is handed to the requester.
        val checkUi = text("class BalanceTarget")
        assertTrue(checkUi.indexOf("Demo: balance updated") in 0 until checkUi.indexOf("viewModel.send("))
        val sharer = text("object CodeSharer")
        for (door in listOf("fun onLiveMessage(", "fun sendTest(", "fun sendPlain(")) {
            assertTrue("$door must stop in the demo", sharer.substringAfter(door).take(300).contains("DemoMode.active"))
        }
        assertTrue("canSend is false in the demo", sharer.contains("fun canSend(context: Context): Boolean =\n        !DemoMode.active"))
        val page = text("fun CodeSharingEntry")
        // The page is shown as a notice only; the picker and the permission prompts are in CodeSharingContent.
        assertTrue(page.substringAfter("internal fun CodeSharingPage(").substringBefore("CodeSharingContent()").contains("AppDemo.active"))
    }

    @Test fun theDemoNeverAsksForPermissionsOrReadsTheInbox() {
        val activity = text("class MainActivity")
        val flow = activity.substringAfter("private fun startPermissionFlow()").substringBefore("private fun askNextPermission")
        assertTrue(flow.contains("AppDemo.active"))
        for (screen in listOf("fun HomeScreen", "fun MessagesScreen", "fun DashboardScreen", "fun SettingsRoute")) {
            assertTrue("$screen must treat the demo as permitted", text(screen).contains("AppDemo.active || ContextCompat.checkSelfPermission"))
        }
        assertFalse("the demo repository must not touch the provider", text("class DemoSmsRepository").let { "ContentResolver" in it || "Telephony" in it || "SmsDataSource" in it })
        assertTrue(text("fun PictureSource").contains("AppDemo.active"))
    }

    @Test fun marketPricesAreFixedInTheDemo_andNoOtherFileGainsNetworkCode() {
        val ticker = text("class MarketTicker")
        assertTrue(ticker.contains("fixedQuotes"))
        // Each of the ticker's four network doors returns early with fixed prices.
        for (door in listOf("suspend fun refresh()", "suspend fun check(", "suspend fun checkTyped(", "suspend fun search(", "suspend fun history(")) {
            val body = ticker.substringAfter(door).take(600)
            assertTrue("$door must answer from fixed prices in the demo", body.contains("fixedQuotes"))
        }
        val demoCode = kotlinFiles().filter { it.path.contains("/demo/") }.joinToString("\n") { it.text }
        assertFalse(Regex("HttpURLConnection|openConnection|java\\.net\\.URL|okhttp").containsMatchIn(demoCode))
    }

    @Test fun liveFlightStatusIsMadeUpInTheDemo_andNeverAsksTheNetwork() {
        assertTrue("the service is told it is the demo", diWiring().contains("FlightService(com.zyke.message.data.flights.FlightSettings(context), demo)"))
        val service = text("class FlightService")
        val refresh = service.substringAfter("suspend fun refresh(")
        assertTrue("the demo is answered before the fetcher is reached", refresh.indexOf("if (demo)") in 0 until refresh.indexOf("fetcher.diagnose("))
        assertTrue(refresh.substringAfter("if (demo)").substringBefore("return@forEach").contains("DemoFlights.live("))
        assertTrue("the flight is in the demo's own messages", Sources.declaring("object DemoData").text.contains("flightToday()"))
    }

    @Test fun flightTrackingNeverStartsAnAlarmOrAServiceInTheDemo_andAHandMadeFlightIsInMemoryOnly() {
        val container = diWiring()
        // Built like every other store: from `context`, which is a DemoContext in the demo (in-memory preferences, nothing kept).
        assertTrue(container.contains("ManualFlightRepositoryImpl(context)"))
        assertTrue(container.contains("FlightPlanStore(context)"))
        val control = text("object FlightTrackingControl")
        val sharedControl = text("class TripTrackingControl")
        for (door in listOf("fun onForeground(", "fun rearm(", "fun onAlarm(")) {
            assertTrue("$door must stop in the demo", sharedControl.substringAfter(door).take(500).contains("DemoMode.active"))
        }
        assertTrue("the alarm receiver stops in the demo", control.substringAfter("class FlightAlarmReceiver").contains("DemoMode.active"))
        val service = text("class TripTrackingService")
        assertTrue("the service answers the demo with nothing to watch", service.contains("if (DemoMode.active) null else"))
        assertTrue(service.substringAfter("if (first == null || DemoMode.active)").take(120).contains("finishService"))
        // The form's look-up is answered before the network is reached, and the demo never reaches it.
        val flights = text("class FlightService")
        val lookup = flights.substringAfter("suspend fun lookup(")
        assertTrue(lookup.indexOf("if (demo ||") in 0 until lookup.indexOf("fetcher.fetch("))
        // The form asks only when live status is on and this is not the demo; the rule is one line of the state, the form reads it.
        assertTrue(text("object FlightsContract").contains("val canLookUp: Boolean get() = liveEnabled && !demo"))
        assertTrue(text("class ManualFlightActions").contains("val canLookUp = shared.canLookUp"))
        // The tracking code itself has no way to the network except through the service.
        assertFalse(Regex("HttpURLConnection|openConnection|java\\.net\\.URL|okhttp").containsMatchIn(control + sharedControl + service + text("object FlightNotifier") + text("class TripNotifier")))
    }

    @Test fun liveTrainStatusIsMadeUpInTheDemo_andNeverAsksTheNetwork() {
        assertTrue("the service is told it is the demo", diWiring().contains("TrainService(com.zyke.message.data.trains.TrainSettings(context), demo)"))
        val service = text("class TrainService")
        val refresh = service.substringAfter("suspend fun refresh(")
        assertTrue("the demo is answered before the fetcher is reached", refresh.indexOf("if (demo)") in 0 until refresh.indexOf("ask(train)"))
        assertTrue(refresh.substringAfter("if (demo)").substringBefore("return@forEach").contains("DemoTrains.live("))
        val lookup = service.substringAfter("suspend fun lookup(")
        assertTrue(lookup.indexOf("if (demo ||") in 0 until lookup.indexOf("ask(train)"))
        assertTrue("the train is in the demo's own messages", Sources.declaring("object DemoData").text.contains("trainToday()"))
        // No key is asked for, saved or needed in the demo: the settings show a note instead of the key field, and the service answers first.
        val settings = text("fun TrainSettingsSection")
        assertTrue("if (demo) Caption(" in settings && "else TrainKeySection()" in settings)
        assertTrue("fun isOn(): Boolean = demo || settings.liveEnabled.value" in service)
        assertTrue("diagnose" in service && "if (demo) return null" in service.substringAfter("suspend fun diagnose(").take(120))
        assertFalse("the demo never reads a key", "settings.key()" in refresh.substringBefore("ask(train)").substringAfter("if (demo)").substringBefore("return@forEach"))
    }

    @Test fun trainTrackingNeverStartsAnAlarmOrAServiceInTheDemo_andAHandMadeTrainIsInMemoryOnly() {
        val container = diWiring()
        assertTrue(container.contains("ManualTrainRepositoryImpl(context)"))
        assertTrue(container.contains("TrainPlanStore(context)"))
        val control = text("object TrainTrackingControl")
        val sharedControl = text("class TripTrackingControl")
        for (door in listOf("fun onForeground(", "fun rearm(", "fun onAlarm(")) {
            assertTrue("$door must stop in the demo", sharedControl.substringAfter(door).take(500).contains("DemoMode.active"))
        }
        assertTrue("the alarm receiver stops in the demo", control.substringAfter("class TrainAlarmReceiver").contains("DemoMode.active"))
        val service = text("class TripTrackingService")
        assertTrue("the service answers the demo with nothing to watch", service.contains("if (DemoMode.active) null else"))
        assertTrue(service.substringAfter("if (first == null || DemoMode.active)").take(120).contains("finishService"))
        assertTrue(text("object TrainsContract").contains("val canLookUp: Boolean get() = liveEnabled && !demo"))
        assertTrue(text("class ManualTrainActions").contains("val canLookUp = shared.canLookUp"))
        // Home's foreground check never starts the alarm or the service in the demo: the view model does nothing there.
        assertTrue("is Intent.HomeShown -> if (!demo) tracking.onForeground(" in text("class TrainsViewModel"))
        assertTrue("is Intent.HomeShown -> if (!demo) tracking.onForeground(" in text("class FlightsViewModel"))
        assertFalse(Regex("HttpURLConnection|openConnection|java\\.net\\.URL|okhttp").containsMatchIn(control + sharedControl + service + text("object TrainNotifier") + text("class TripNotifier")))
    }

    @Test fun theBannerIsOnEveryTab_andSettingsCanStartAndLeave() {
        assertTrue(text("fun AppRoot").contains("DemoBanner()"))
        val settings = text("fun SettingsRoute")
        assertTrue(settings.contains("SettingsGroup.DEMO -> com.zyke.message.presentation.demo.DemoModeSettings()"))
        val ui = text("fun DemoBanner")
        assertTrue(ui.contains("AppDemo.enter()") && ui.contains("AppDemo.exit()"))
        assertTrue("leaving asks first", ui.contains("ExitDemoDialog"))
    }

    /**
     * The "Chat on WhatsApp" widget is only a dialer, so it works in Demo mode; what it remembers (the country chip's default and the chosen
     * app) goes through the container's context, which is the demo's in-memory one, so nothing is stored. It holds no number anywhere.
     */
    @Test fun theWhatsAppDialerStoresNothingInTheDemo() {
        val container = diWiring()
        assertTrue(container.contains("com.zyke.message.data.dialer.DialerPreferencesImpl(context)"))
        assertTrue(container.contains("com.zyke.message.data.dialer.DialerWidgetPinnerImpl(context)"))
        val prefs = text("class DialerPreferencesImpl")
        assertTrue("the demo's context answers for the application", prefs.contains("context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)"))
        assertFalse(Regex("""DemoMode|baseContext|getBaseContext""").containsMatchIn(prefs))
        val activity = text("class DialerSheetActivity")
        assertTrue("the sheet reads and writes its preferences through the container only", activity.contains("container.dialerPreferences"))
        assertFalse("the sheet opens no preference file of its own", activity.contains("getSharedPreferences"))
        // The widget is a door: no stores, no data, nothing to hide.
        val widget = text("class WhatsAppDialerWidget")
        assertFalse(Regex("""container|SharedPreferences|ManualEntry|Repository""").containsMatchIn(widget.lines().filterNot { it.trim().startsWith("*") || it.trim().startsWith("/**") }.joinToString("\n")))
    }
}
