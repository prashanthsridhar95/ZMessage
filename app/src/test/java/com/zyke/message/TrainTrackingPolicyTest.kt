package com.zyke.message

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The train twin of [FlightTrackingPolicyTest]: the train notification is a foreground service that fetches, so its shape is pinned
 * here the same way: what it may ask, who it tells, what it may write to the log, that it cannot be dismissed while the journey is under
 * way and can be afterwards, that no exact-alarm permission sneaks in, and that trains and flights together stay within two trips.
 */
class TrainTrackingPolicyTest {
    /** The text of the file that declares [symbol] (`"object TrainNotifier"`), wherever it lives. */
    private fun text(symbol: String) = Sources.declaring(symbol).text
    private val service get() = text("class TrainTrackingService")
    private val control get() = text("object TrainTrackingControl")
    private val notifier get() = text("object TrainNotifier")
    // The loop, the notification builders and the alarm rules are written once, in the shared base classes (TripTrackingPolicyTest pins both kinds together).
    private val baseService get() = text("class TripTrackingService")
    private val baseControl get() = text("class TripTrackingControl")
    private val baseNotifier get() = text("class TripNotifier")

    @Test fun theServiceIsADataSyncForegroundServiceThatEndsWhenTheSystemSays() {
        assertTrue("ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC" in baseService)
        assertTrue("startForeground(id, notification, ServiceInfo" in baseService)
        assertTrue("override fun onTimeout(startId: Int, fgsType: Int)" in baseService)
        assertTrue(baseService.substringAfter("override fun onTimeout").take(80).contains("StopReason.TIME_LIMIT"))
        assertTrue("START_NOT_STICKY" in baseService && "START_STICKY" !in baseService.replace("START_NOT_STICKY", ""))
    }

        @Test fun theServiceIsAThinSubclassOfTheSharedLoop() {
        assertTrue("class TrainTrackingService : TripTrackingService<" in service)
        assertFalse("onTimeout" in service || "startForeground" in service)
    }

    @Test fun theOngoingNotificationCannotBeSwipedAwayAndTheFinishedOneCan() {
        val ongoing = baseNotifier.substringAfter("fun ongoing(").substringBefore("fun finished(")
        assertTrue("setOngoing(true)" in ongoing)
        assertTrue("\"Stop tracking\"" in ongoing)
        assertTrue("setProgress(100" in ongoing)
        assertEquals("one action only", 1, Regex("addAction\\(").findAll(ongoing).count())
        val finished = baseNotifier.substringAfter("fun finished(").substringBefore("fun prompt(")
        assertTrue("setOngoing(false)" in finished && "setAutoCancel(true)" in finished)
        assertFalse("addAction(" in finished)
        assertTrue("NotificationPrivacy.text(" in ongoing && "NotificationPrivacy.text(" in finished)
    }

    @Test fun theLockScreenShowsTheTrainUnlessTheOneSharedSwitchIsOff() {
        val lock = baseNotifier.substringAfter("private fun NotificationCompat.Builder.lockScreen(").substringBefore("/** The ongoing notification")
        assertTrue("setVisibility(NotificationCompat.VISIBILITY_PUBLIC)" in lock)
        assertTrue("setVisibility(NotificationCompat.VISIBILITY_PRIVATE)" in lock && "setPublicVersion(" in lock)
        assertTrue("TrainNotificationText.PUBLIC_TITLE" in notifier)
        val ongoing = baseNotifier.substringAfter("fun ongoing(").substringBefore("fun finished(")
        val finished = baseNotifier.substringAfter("fun finished(").substringBefore("fun prompt(")
        for (n in listOf(ongoing, finished)) {
            assertTrue(".lockScreen(context," in n)
            assertFalse("setPublicVersion(" in n || "VISIBILITY_PRIVATE" in n)
        }
        assertTrue("detailsOnLock(context)" in ongoing && "detailsOnLock(context)" in finished)
        // One switch for flights and trains: the train notifier reads the flight service's stored flag.
        assertTrue("container.flights.lockScreenDetails" in baseNotifier)
        assertTrue("VISIBILITY_PRIVATE" in baseNotifier.substringAfter("fun prompt(").substringBefore("fun paused("))
    }

    @Test fun theOngoingNotificationIsGlanceableAndQuiet_onItsOwnChannel() {
        val ongoing = baseNotifier.substringAfter("fun ongoing(").substringBefore("fun finished(")
        assertTrue("setOnlyAlertOnce(true)" in ongoing)
        assertTrue("CATEGORY_PROGRESS" in ongoing)
        assertTrue("setUsesChronometer(true)" in ongoing && "setChronometerCountDown(true)" in ongoing)
        assertFalse(Regex("setColorized|RemoteViews|setCustom\\w*View|setVibrate|setDefaults|setFullScreenIntent|setTimeoutAfter").containsMatchIn(notifier + baseNotifier))
        val channel = baseNotifier.substringAfter("NotificationChannel(look.trackingChannel, look.trackingName").substringBefore("NotificationChannel(look.promptChannel")
        assertTrue("trackingName = \"Train tracking\"" in notifier && "promptName = \"Train reminders\"" in notifier)
        assertTrue("IMPORTANCE_DEFAULT" in channel && "IMPORTANCE_HIGH" !in channel)
        assertTrue("setSound(null, null)" in channel && "enableVibration(false)" in channel && "enableLights(false)" in channel)
        assertFalse("lockscreenVisibility =" in channel)
        // Its own channel ids, so the person can mute trains apart from flights (a channel's settings cannot be changed afterwards).
        assertTrue("TRACKING_CHANNEL = \"train_live\"" in notifier && "PROMPT_CHANNEL = \"train_prompts\"" in notifier)
        // Only constants and APIs the flight notifier already uses.
        assertFalse("VISIBILITY_NO_OVERRIDE" in (notifier + baseNotifier).replace("(VISIBILITY_NO_OVERRIDE)", ""))
    }

    @Test fun liveUpdatesAreAskedForTheOngoingNoticeOnlyAndOnlyWhileTheLockScreenSwitchIsOn() {
        assertTrue("if (details) LiveUpdates.promote(" in baseNotifier)
        assertFalse("LiveUpdates.promote(" in baseNotifier.substringAfter("fun finished(").substringBefore("fun prompt("))
        assertTrue("R.drawable.baseline_train_24" in notifier && "look.icon" in baseNotifier.substringAfter("if (details) LiveUpdates.promote("))
    }

    @Test fun theAlarmIsInexactAndTheAppAsksForNoExactAlarmPermission() {
        assertFalse(Regex("setExact|setAlarmClock|canScheduleExactAlarms").containsMatchIn(control + baseControl))
        assertTrue("setAndAllowWhileIdle" in baseControl)
        val boot = text("class BootReceiver")
        assertTrue("TrainTrackingControl.rearm(context)" in boot)
        assertFalse("startService" in boot || "TrainTrackingService" in boot)
        assertTrue(baseControl.substringAfter("fun startService(").contains("catch (e: Exception)"))
        assertTrue("TrainNotificationText.tapToStart(" in control)
    }

    @Test fun nothingAboutATrainIsEverWrittenToTheLog() {
        val files = listOf(
            service, control, notifier, baseService, baseControl, baseNotifier, text("class TrainService"), text("class ManualTrainActions"), text("class TrainsToday"),
            text("class ManualTrainRepositoryImpl"), text("class TrainPlanStore"), text("class TrainFetcher")
        )
        val logged = files.flatMap { f -> f.lines().filter { ("DevLog." in it || "AppLog." in it) || "Log." in it || "println(" in it } }
        assertTrue(logged.isNotEmpty())
        // Counts, switches and exception class names only: no key, number, station, route, title, text, PNR or status.
        val forbidden = Regex("\\.key|\\.train|snapshot|notice|pnr|number|title|\\.code|route|station|origin|destination|status\\b|\\.text")
        val offenders = logged.filter { line -> forbidden.containsMatchIn(line.substringAfter("{", "")) && "TrainFetcher: " !in line }
        assertTrue("log lines must not carry train details:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    @Test fun theServiceAsksTheNetworkOnlyThroughTrainService_andStopsOnTheListedReasons() {
        assertTrue("control.refresh(" in baseService && "trains.refresh(" in control)
        assertFalse(Regex("TrainFetcher|IndianRailApiParser").containsMatchIn(service + control + baseService + baseControl + baseNotifier))
        val stops = baseService.substringAfter("private suspend fun watch()").substringBefore("private fun countFailures")
        assertTrue("control.stopReason(" in stops && "TrainTracking.stopReason(" in control)
        assertTrue("control.pollDelayMs(" in stops && "TrainTracking.pollDelayMs(" in control)
        assertTrue("canNotify" in stops && "liveOn" in stops && "trackingOn" in stops)
    }

    @Test fun lowEndModeGetsNoExtraMotion() {
        for (f in listOf("class ManualTrainActions", "class TrainsToday", "fun TrainSettingsSection", "fun TrainPill")) {
            assertFalse("$f must not animate", Regex("animate\\w*As|AnimatedVisibility|AnimatedContent|infiniteRepeatable|rememberInfiniteTransition|Crossfade").containsMatchIn(text(f)))
        }
    }

    @Test fun handMadeTrainsTravelWithTheBackup_andTheServicesBookkeepingDoesNot() {
        val backup = text("object PrefsBackup")
        val excluded = backup.substringAfter("EXCLUDED = setOf(").substringBefore(")")
        assertTrue("\"train_plan\"" in excluded)
        // The key and the day's request count describe this phone and are left out, like the UAN; the two switches travel.
        assertTrue("\"train_key_device\"" in excluded && "\"train_usage_device\"" in excluded)
        assertFalse("manual_trains" in excluded || "train_status" in excluded)
        assertTrue("\"manual_trains\"" in text("class ManualTrainRepositoryImpl"))
        assertTrue("\"train_plan\"" in text("class TrainPlanStore"))
        assertTrue("\"train_status\"" in text("class TrainService"))
    }

    @Test fun atMostTwoTripsInAllAndTheThirtySecondPoll() {
        val domain = Sources.declaring("object TrainTracking").text
        assertTrue("const val MAX_TRACKED = FlightTracking.MAX_TRACKED" in domain)
        assertTrue("const val POLL_MS = FlightTracking.POLL_MS" in domain)
        assertTrue("fun slotsLeft(otherActive: Int)" in domain)
        // The flights are counted first, and the train service only takes what is left.
        assertTrue("TrainTracking.slotsLeft(" in control && "FlightTracking.active(" in control)
        val flights = Sources.declaring("object FlightTracking").text
        assertTrue("const val MAX_TRACKED = 2" in flights && "const val POLL_MS = 30_000L" in flights)
    }

    @Test fun theSettingsExplainWhatIsSentAndKeepTheSwitchesApart() {
        val settings = text("fun TrainSettingsSection")
        assertTrue("Only the train number (like 12633), the day it started and your own key are sent" in settings)
        assertFalse("unofficial" in settings.lowercase() || "unofficial" in text("class TrainsToday").lowercase())
        assertTrue("Track trains on the day you travel" in settings && "Notification while I travel" in settings)
        assertTrue("prefs.getBoolean(LIVE, false)" in text("class TrainService"))
    }

    private val keyStore get() = text("class TrainKeyStore")
    private val keyUi get() = text("fun TrainKeySection")

    @Test fun theKeyIsKeptLikeTheUan_onThisPhoneOnly() {
        // Two device files, written nowhere else, and neither is in a backup.
        assertTrue("\"train_key_device\"" in keyStore && "\"train_usage_device\"" in keyStore)
        assertTrue("keyPrefs.edit().putString(KEY, clean)" in keyStore)
        assertFalse("train_key_device" in text("class TrainService") || "train_key_device" in keyUi)
        assertEquals(1, Sources.allMain().files.count { "getSharedPreferences(\"train_key_device\"" in it.text })
        // The usage file holds a day and a count, never the key.
        val usage = keyStore.substringAfter("fun recordRequest()").substringBefore("fun syncDay()")
        assertTrue("usagePrefs.edit().putString(DAY, day).putInt(COUNT, count + 1)" in usage)
        assertFalse(Regex("key|KEY").containsMatchIn(usage))
        // The backup rules already leave every shared preference file out of Auto Backup and device transfer.
        val rules = Sources.appText("src/main/res/xml/backup_rules.xml") + Sources.appText("src/main/res/xml/data_extraction_rules.xml")
        assertTrue("<exclude domain=\"sharedpref\" path=\".\" />" in rules)
        assertFalse("train_key_device" in rules && "<include" in rules.substringAfter("train_key_device").take(40))
    }

    @Test fun theKeyIsNeverLoggedShownInANotificationOrKeptInSavedState() {
        val notificationAndLogFiles = listOf(service, control, notifier, baseService, baseControl, baseNotifier, text("class TrainService"), keyStore, keyUi, text("class TrainFetcher"))
        for (f in notificationAndLogFiles) {
            for (line in f.lines().filter { ("DevLog." in it || "AppLog." in it) || "Log." in it || "println(" in it || "BlackBox" in it }) {
                assertFalse("a log line may carry the key: $line", Regex("(?i)\\bkey\\(|\\bsafeKey\\b|\\bapi_?key\\b|\\bdraft\\b").containsMatchIn(line.substringAfter("{", "")))
            }
        }
        assertFalse(Regex("(?i)\\bkey\\(").containsMatchIn(notifier + baseNotifier) || "settings.key" in notifier + baseNotifier)
        // What is typed is in memory only (not rememberSaveable, which would put it in the saved instance state).
        assertFalse("rememberSaveable" in keyUi.lines().filterNot { it.trim().startsWith("*") || it.trim().startsWith("//") || it.trim().startsWith("/**") }.joinToString("\n"))
        assertTrue("var draft by remember { mutableStateOf(\"\") }" in keyUi)
        // The screens get a mask, never the key: only the settings and the service read it.
        for (f in listOf("class TrainsToday", "class ManualTrainActions", "fun TrainSettingsSection", "fun LiveStatusChecks", "fun SettingsRoute")) {
            assertFalse("$f must not read the key", Regex("\\.key\\(\\)").containsMatchIn(text(f)))
        }
    }

    @Test fun theKeyFieldIsOneMaskedLine_withShowHideDoneAndEqualWidthSaveAndClear() {
        assertTrue("PasswordVisualTransformation()" in keyUi && "VisualTransformation.None" in keyUi)
        assertTrue("singleLine = true" in keyUi)
        assertTrue("ImeAction.Done" in keyUi && "KeyboardType.Password" in keyUi)
        assertTrue("TrainApi.keyProblem(draft)" in keyUi)
        assertTrue("ResponsiveRow(" in keyUi && Regex("Modifier\\.cell\\(\\)").findAll(keyUi).count() == 2)
        assertTrue("\"Save\"" in keyUi)
        assertTrue("\"Clear\"" in keyUi)
        assertTrue("Get a free key at indianrailapi.com and paste it here. It stays on this phone and is never backed up or logged. Live train status needs it." in keyUi)
    }

    @Test fun withoutAKeyTheLiveSwitchCannotBeTurnedOn_andClearingTheKeyTurnsItOff() {
        val settings = text("class TrainService").substringAfter("class TrainSettings").substringBefore("Keeps today's live train status")
        assertTrue("if (on && !keys.hasKey.value) return" in settings)
        assertTrue("MutableStateFlow(live.value && keys.hasKey.value)" in settings)
        val clear = settings.substringAfter("fun clearKey()").substringBefore("fun maskedKey()")
        assertTrue("live.value = false" in clear && "putBoolean(LIVE, false)" in clear)
        val ui = text("fun TrainSettingsSection")
        assertTrue("enabled = canSwitch" in ui && "Add a train data key above to turn this on." in ui)
        // Everything that asks reads the effective flag, not the raw switch.
        assertFalse("liveSwitch" in service + control + baseService + baseControl + text("class TrainsToday") + text("class ManualTrainActions"))
    }

    @Test fun theRequestsOfTheDayAreCountedAndShownWithTheHonestHint() {
        val ui = text("fun TrainSettingsSection")
        assertTrue("Live train requests today: " in ui && "Your plan may limit requests" in ui)
        // Every request that goes out is counted, retries included, and no figure about the provider's limits is claimed anywhere.
        val fetcher = text("class TrainFetcher")
        assertTrue("onSend()" in fetcher.substringAfter("private fun once("))
        assertEquals(2, Regex("onSend = settings::recordRequest").findAll(text("class TrainService")).count())
        assertFalse(Regex("\\b\\d+\\s*(requests|calls|hits)\\s*(a|per|/)\\s*(day|month|hour)", RegexOption.IGNORE_CASE).containsMatchIn(ui + keyUi + text("class TrainsToday")))
    }

    @Test fun pollingStopsAfterThreeRefusalsAndNeverRunsWhenNothingIsShowing() {
        val svc = text("class TrainService")
        assertTrue("const val PAUSE_AFTER = 3" in svc)
        val refresh = svc.substringAfter("suspend fun refresh(").substringBefore("private companion object")
        assertTrue("isPaused(it.key)" in refresh)
        assertTrue("noteOutcome(" in refresh)
        // A pause ends with a new key or a new day.
        assertTrue("seenKeyEpoch" in svc && "since == LocalDate.now(Stations.ZONE)" in svc)
        assertTrue("fun saveKey(raw: String): Boolean = settings.saveKey(raw).also { if (it) resumePaused() }" in svc)
        // Asking happens only from the sheet while it is open and the app is in front, from Home coming to the front, and from the service
        // that runs only while a journey is under way: all three are tied to a lifecycle, none is a background timer.
        val ui = text("class TrainsToday")
        assertTrue("repeatOnLifecycle(Lifecycle.State.STARTED)" in ui)
        assertFalse(Regex("Timer|Handler\\(|postDelayed|scheduleAtFixedRate|AlarmManager").containsMatchIn(svc))
    }
}
