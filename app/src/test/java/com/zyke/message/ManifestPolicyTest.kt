package com.zyke.message

import com.zyke.message.domain.model.AppIconChoice
import com.zyke.message.domain.suite.SuitePackages
import com.zyke.message.testsupport.Sources
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.NodeList

/**
 * The privacy promise ("nothing leaves your phone") is enforced here, so a change that breaks it
 * fails the build instead of shipping.
 */
class ManifestPolicyTest {
    private val android = "http://schemas.android.com/apk/res/android"

    private val manifest: Element = DocumentBuilderFactory.newInstance()
        .apply { isNamespaceAware = true }
        .newDocumentBuilder()
        .parse(Sources.appFile("src/main/AndroidManifest.xml"))
        .documentElement

    private fun NodeList.names(attribute: String) =
        (0 until length).map { (item(it) as Element).getAttributeNS(android, attribute) }

    @Test
    fun onlyTheNamedPermissionsAreRequested() {
        val permissions = manifest.getElementsByTagName("uses-permission").names("name")
        assertEquals(
            listOf(
                "android.permission.READ_SMS",
                "android.permission.INTERNET", // brand logos, and prices for the market strip (off until switched on)
                "android.permission.POST_NOTIFICATIONS", // morning digest
                "android.permission.RECEIVE_BOOT_COMPLETED", // putting the digest alarm back after a restart
                "android.permission.RECEIVE_SMS", // live code and bill buttons, off until switched on
                "android.permission.SEND_SMS", // passing a login code on to chosen people, off until switched on; asked for only then
                "android.permission.RECEIVE_MMS", // "Default messaging app" (opt-in): the system delivers a picture-message notice to Zyke only while it holds the SMS role
                "android.permission.RECEIVE_WAP_PUSH", // the same: the WAP push that announces a picture message; Phase 1 records a placeholder only
                "android.permission.WRITE_SMS", // the SMS role's provider-write permission; every provider write is behind the default-app check (SmsDefaultPolicyTest)
                "android.permission.FOREGROUND_SERVICE", // reading a very large inbox month by month, and the in-flight notification, each with a visible notification
                "android.permission.FOREGROUND_SERVICE_DATA_SYNC", // the same two services (type dataSync); no exact-alarm permission is asked for
                "android.permission.POST_PROMOTED_NOTIFICATIONS", // Android 16 Live Updates for the in-flight notification; a normal permission, ignored before 16
                "android.permission.ACCESS_FINE_LOCATION", // "Remember where I spend": one fix when a purchase text arrives, off until switched on
                "android.permission.ACCESS_COARSE_LOCATION", // the same, asked together with the fine one so the person may allow approximate
                "android.permission.ACCESS_BACKGROUND_LOCATION", // the same, because the text arrives while the app is closed; never used for tracking
                "android.permission.READ_CONTACTS", // Zyke Contacts: the phone's contacts and the name behind a number; asked on the first open of that app, after an explanation
                "android.permission.WRITE_CONTACTS", // Zyke Contacts: save, edit, delete, merge; asked at the first save
                "android.permission.READ_CALENDAR", // Zyke Calendar: the phone's calendars and events; asked on the first open of that app, after an explanation
                "android.permission.WRITE_CALENDAR", // Zyke Calendar: add, change and delete events; asked at the first save,
                "android.permission.CALL_PHONE", // Zyke Phone: place the call at the first tap on Call; without it the dial pad opens
                "android.permission.READ_CALL_LOG", // Zyke Phone: recents and the history of a number; asked on the first open of Recents, after an explanation
                "android.permission.WRITE_CALL_LOG", // Zyke Phone: delete or clear calls on the person's command; asked at the first delete
                "android.permission.BLUETOOTH", // Zyke Phone, to Android 11 only (maxSdkVersion 30): headphones told from a watch, so a call never starts on the watch
                "android.permission.BLUETOOTH_CONNECT", // the same from Android 12 (Nearby devices), asked only from Zyke Phone's settings on a tap
                "android.permission.READ_PHONE_STATE", // Zyke Phone: the SIMs that can call (a Call button each, the SIM for calls) and the network a call is on
                "android.permission.USE_FULL_SCREEN_INTENT", // Zyke Phone as the default phone app (opt-in): the incoming call over the lock screen
                "android.permission.WAKE_LOCK", // Zyke Phone as the default phone app: the proximity wake lock only, so the display goes dark at the ear
                "android.permission.VIBRATE", // Zyke Phone as the default phone app: the short buzz when a call connects, ends or fails
                "android.permission.RECORD_AUDIO", // Zyke Phone call recording (opt-in, asked just in time after an explanation): the microphone, only for a recording the person chose
                "android.permission.FOREGROUND_SERVICE_MICROPHONE", // the same recording's foreground service (type microphone, with a visible notification)
                "android.permission.FOREGROUND_SERVICE_PHONE_CALL", // Zyke Phone as the default phone app: the call service in the foreground while a call is on, so its notification shows
                "com.zyke.permission.SUITE_LINK" // the suite's own signature permission: opening another Zyke app's link door (granted only to apps signed with the same key)
            ),
            permissions
        )
        assertFalse("ACCESS_NETWORK_STATE" in Sources.appText("src/main/AndroidManifest.xml"))
        // Location is the three above and nothing else: no Wi-Fi scan, no activity recognition, no foreground-service location type.
        val text = Sources.appText("src/main/AndroidManifest.xml")
        for (banned in listOf("ACCESS_WIFI_STATE", "CHANGE_WIFI_STATE", "ACTIVITY_RECOGNITION", "FOREGROUND_SERVICE_LOCATION", "ACCESS_MEDIA_LOCATION", "BLUETOOTH_SCAN", "BLUETOOTH_ADMIN", "NEARBY_WIFI_DEVICES")) assertFalse(banned, banned in text)
        // The legacy Bluetooth permission is only for the phones that have no Nearby devices permission.
        assertTrue(Regex("""android\.permission\.BLUETOOTH"\s+android:maxSdkVersion="30"""").containsMatchIn(text))
    }

    /**
     * INTERNET exists for six features (the sixth, reading bank alert emails over IMAP, is a direct TLS connection to one of four fixed mail hosts and is pinned by
     * EmailPolicyTest): the brand-logo fetch (on by default, can be turned off), the market strip's
     * prices (off until switched on), live flight status (off until switched on; the airline code and flight number only), live train status (off until the person has saved their own key and switched it on; the train number, the run's start day and the key only) and the optional backup to the person's own Google Drive (off until switched on).
     * The promise "your messages never leave the phone" is kept by making sure the network is reachable from exactly
     * five files: one sending only a brand's website name, one only an airline code and flight number (live flight status), one only a train number, start day and the person's own key (live train status), one only a ticker from their watch list (or the few letters typed into the add-stock box, to suggest names),
     * and one only the single PIN-encrypted backup file, to the private app folder of the person's own Drive.
     */
    @Test
    fun networkCodeLivesInOneFile_andOnlyAsksPublicIconServices() {
        val network = Regex("HttpURLConnection|openConnection|java\\.net\\.URL|okhttp|HttpClient|Socket\\(")
        val offenders = Sources.allMain().files
            .filter { network.containsMatchIn(it.text) }
            .map { it.name }
        assertEquals(listOf(Sources.declaring("class DriveBackupClient").name, Sources.declaring("class FlightFetcher").name, Sources.declaring("class ImapClient").name, Sources.declaring("class LogoFetcher").name, Sources.declaring("class QuoteFetcher").name, Sources.declaring("class TileFetcher").name, Sources.declaring("class TrainFetcher").name), offenders.sorted())

        val fetcher = Sources.declaring("class LogoFetcher").text
        val hosts = Regex("https://([a-z.]+)/").findAll(fetcher).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("www.google.com", "icons.duckduckgo.com"), hosts)
        // The brand's own site is the third source, and the address is always built from the known-domain list.
        assertTrue("https://{domain}/apple-touch-icon.png" in fetcher)

        val quotes = Sources.declaring("class QuoteFetcher").text
        val quoteHosts = Regex("https://([a-z0-9.]+)/").findAll(quotes).map { it.groupValues[1] }.toSet()
        // Prices come from the chart endpoint on query1 and name suggestions from the search endpoint on query2; no other host.
        assertEquals(setOf("query1.finance.yahoo.com", "query2.finance.yahoo.com"), quoteHosts)
        assertTrue("https://query1.finance.yahoo.com/v8/finance/chart/" in quotes)
        assertTrue("https://query2.finance.yahoo.com/v1/finance/search?q=" in quotes)

        // Live flight status (off until switched on) asks one host, for one flight number: the airline code and number, nothing else.
        val flights = Sources.declaring("class FlightFetcher").text
        val flightHosts = Regex("https://([a-z0-9.]+)/").findAll(flights).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("api.flightradar24.com"), flightHosts)
        assertTrue("https://api.flightradar24.com/common/v1/flight/list.json?query=" in flights)
        // No redirects to another host, no cookies, no identifiers of the person or the phone.
        assertTrue("instanceFollowRedirects = false" in flights)
        assertFalse(Regex("CookieHandler|Authorization|ANDROID_ID|Settings\\.Secure|advertising", RegexOption.IGNORE_CASE).containsMatchIn(flights))
        // Only the flight fetcher and the service that calls it know about flights; the fetcher is built in one place.
        assertEquals(1, Sources.allMain().files.count { "FlightFetcher()" in it.text })
        assertTrue("FlightFetcher()" in Sources.declaring("class FlightService").text)
        // The in-flight tracking service reuses that one fetcher through FlightService.refresh; it has no network code or fetcher of its own.
        val shared = listOf("class TripTrackingService", "class TripTrackingControl", "class TripNotifier").map { Sources.declaring(it).text }
        val tracking = Sources.declaring("class FlightTrackingService").text + Sources.declaring("object FlightTrackingControl").text
        assertTrue("flights.refresh(" in tracking)
        assertFalse("FlightFetcher" in tracking || shared.any { "FlightFetcher" in it })

        // Live train status (off until the person has saved their own key and switched it on) asks one host over HTTPS, for one train: the
        // number, the run's start day and the person's key, nothing else.
        val trainsFetcher = Sources.declaring("class TrainFetcher").text
        val trainHosts = Regex("https://([a-z0-9.]+)/").findAll(trainsFetcher).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("indianrailapi.com"), trainHosts)
        assertEquals(trainHosts.single(), com.zyke.message.domain.legal.LegalText.HOST_TRAINS)
        assertTrue("https://indianrailapi.com/api/v2/livetrainstatus/apikey/\$safeKey/trainnumber/\$digits/date/\$date/" in trainsFetcher)
        // The key is sent only over HTTPS: no clear-text address anywhere in the code, and no fallback to one.
        assertFalse(Regex("(?<![a-z])http://").containsMatchIn(listOf("class TrainFetcher", "class TrainService", "class TrainKeyStore").map { Sources.declaring(it) }.joinToString("\n") { f -> f.text.lines().filterNot { it.trim().startsWith("*") || it.trim().startsWith("//") || it.trim().startsWith("/**") }.joinToString("\n") }))
        assertTrue("instanceFollowRedirects = false" in trainsFetcher)
        assertFalse(Regex("CookieHandler|Authorization|ANDROID_ID|Settings\\.Secure|advertising", RegexOption.IGNORE_CASE).containsMatchIn(trainsFetcher))
        assertEquals(1, Sources.allMain().files.count { "TrainFetcher()" in it.text })
        assertTrue("TrainFetcher()" in Sources.declaring("class TrainService").text)
        val trainTracking = Sources.declaring("class TrainTrackingService").text + Sources.declaring("object TrainTrackingControl").text
        assertTrue("trains.refresh(" in trainTracking)
        assertFalse("TrainFetcher" in trainTracking || shared.any { "TrainFetcher" in it })
        // The train source probe and the unofficial source it was looking for are gone, with every host they used.
        val everything = Sources.allMain().files.joinToString("\n") { it.text }
        assertFalse("TrainProbe" in everything)
        for (gone in listOf("confirmtkt", "railyatri.in", "ixigo.com", "enquiry.indianrail.gov.in", "trainman.in", "runningstatus.in")) assertFalse("$gone must not be in the code", gone in everything)

        // The Spending map's pictures (opt-in, only while the map page or a payment's mini map is open) ask one host over HTTPS for one square at a time:
        // the zoom, column and row, nothing else, from the one place that builds the fetcher.
        val tileFetcher = Sources.declaring("class TileFetcher").text
        val tileHosts = Regex("https://([a-z0-9.]+)/").findAll(tileFetcher).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("tile.openstreetmap.org"), tileHosts)
        assertEquals(tileHosts.single(), com.zyke.message.domain.legal.LegalText.HOST_OSM_TILES)
        assertTrue("https://tile.openstreetmap.org/\${tile.z}/\${tile.x}/\${tile.y}.png" in tileFetcher)
        assertTrue("instanceFollowRedirects = false" in tileFetcher)
        assertTrue("User-Agent" in tileFetcher && "connectTimeout = TIMEOUT_MS" in tileFetcher && "TIMEOUT_MS = 5_000" in tileFetcher && "MAX_BYTES" in tileFetcher)
        assertFalse(Regex("CookieHandler|Cookie|Authorization|ANDROID_ID|Settings\\.Secure|advertising|Referer", RegexOption.IGNORE_CASE).containsMatchIn(tileFetcher.lines().filterNot { it.trim().startsWith("*") || it.trim().startsWith("//") }.joinToString("\n")))
        assertEquals(1, Sources.allMain().files.count { "TileFetcher()" in it.text })
        assertTrue("TileFetcher()" in Sources.declaring("class TileSource").text)

        // The Drive backup talks to Google's Drive API only, and only to the hidden app folder (scope drive.appdata).
        val drive = Sources.declaring("class DriveBackupClient").text
        val driveHosts = Regex("https://([a-z0-9.]+)/").findAll(drive).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("www.googleapis.com"), driveHosts)
        assertTrue("appDataFolder" in drive)
        val auth = Sources.declaring("class GmsDriveAuth").text
        val scopes = Regex("https://www\\.googleapis\\.com/auth/[a-z.]+").findAll(auth).map { it.value }.toList()
        assertEquals(listOf("https://www.googleapis.com/auth/drive.appdata"), scopes)
    }

    /**
     * Android's Auto Backup is switched on for exactly one purpose: carrying the one encrypted snapshot file the app
     * writes itself (see [backupRulesTakeOnlyTheEncryptedSnapshotFile]). Cleartext traffic stays off.
     */
    @Test
    fun autoBackupIsOn_andCleartextIsOff() {
        val application = manifest.getElementsByTagName("application").item(0) as Element
        assertEquals("true", application.getAttributeNS(android, "allowBackup"))
        assertEquals("false", application.getAttributeNS(android, "usesCleartextTraffic"))
        assertEquals("@xml/data_extraction_rules", application.getAttributeNS(android, "dataExtractionRules"))
        assertEquals("@xml/backup_rules", application.getAttributeNS(android, "fullBackupContent"))
    }

    @Test
    fun onlyTheLauncherActivityIsExported_andTheOnlyServiceIsTheSystemBoundRcsListener() {
        val activities = manifest.getElementsByTagName("activity")
        assertEquals(14, activities.length) // the suite's link door (below), the Recordings screen (RecordingPolicyTest), Zyke Phone's call screen (InCallPolicyTest pins it), the launcher activity, three helpers, the WhatsApp widget sheet, the compose entry (SmsDefaultPolicyTest pins that one), the three suite apps (SuitePolicyTest pins those) the calendar intent door (CalendarPolicyTest pins it) and the Phone app's tel: door (PhonePolicyTest pins it)
        val main = (0 until activities.length).map { activities.item(it) as Element }
            .single { it.getAttributeNS(android, "name") == ".presentation.MainActivity" }
        assertEquals("true", main.getAttributeNS(android, "exported"))

        // The launcher icon's "Share logs" shortcut: a static shortcut whose target is a screen-less activity that is
        // not exported and has no intent filter, so no other app can start it. It must stay out of the recents list.
        val shareLogs = (0 until activities.length).map { activities.item(it) as Element }
            .single { it.getAttributeNS(android, "name") == ".presentation.ShareLogsActivity" }
        assertEquals("false", shareLogs.getAttributeNS(android, "exported"))
        assertEquals("true", shareLogs.getAttributeNS(android, "excludeFromRecents"))
        assertEquals(0, shareLogs.getElementsByTagName("intent-filter").length)
        // The "Demo mode" shortcut's target is built the same way, and so is the helper that restarts the app in a fresh process
        // (its own ":restart" process, so the one being replaced can end at once): neither is exported or has a filter.
        for (name in listOf(".presentation.DemoActivity", ".presentation.RestartActivity")) {
            val helper = (0 until activities.length).map { activities.item(it) as Element }.single { it.getAttributeNS(android, "name") == name }
            assertEquals(name, "false", helper.getAttributeNS(android, "exported"))
            assertEquals(name, "true", helper.getAttributeNS(android, "excludeFromRecents"))
            assertEquals(name, 0, helper.getElementsByTagName("intent-filter").length)
        }
        // The link door between the four Zyke apps: exported only to holders of the suite's own permission, which is "signature" (only an app
        // signed with the same key gets it); no filter, no screen, out of Recents.
        val door = (0 until activities.length).map { activities.item(it) as Element }
            .single { it.getAttributeNS(android, "name") == ".presentation.suite.SuiteLinkActivity" }
        assertEquals("true", door.getAttributeNS(android, "exported"))
        assertEquals(SuitePackages.LINK_PERMISSION, door.getAttributeNS(android, "permission"))
        assertEquals(SuitePackages.LINK_DOOR, "com.zyke.message" + door.getAttributeNS(android, "name"))
        assertEquals(0, door.getElementsByTagName("intent-filter").length)
        assertEquals("true", door.getAttributeNS(android, "excludeFromRecents"))
        val declared = manifest.getElementsByTagName("permission").let { list -> (0 until list.length).map { list.item(it) as Element } }
        assertEquals(listOf(SuitePackages.LINK_PERMISSION), declared.map { it.getAttributeNS(android, "name") })
        assertEquals("signature", declared.single().getAttributeNS(android, "protectionLevel"))
        // The "Chat on WhatsApp" widget's sheet: a transparent activity in a task of its own, out of Recents, not exported and with no intent
        // filter (the widget starts it by class name), so no other app can open it.
        val dialer = (0 until activities.length).map { activities.item(it) as Element }
            .single { it.getAttributeNS(android, "name") == ".presentation.DialerSheetActivity" }
        assertEquals("false", dialer.getAttributeNS(android, "exported"))
        assertEquals("true", dialer.getAttributeNS(android, "excludeFromRecents"))
        assertEquals("singleTask", dialer.getAttributeNS(android, "launchMode"))
        assertTrue(dialer.hasAttributeNS(android, "taskAffinity") && dialer.getAttributeNS(android, "taskAffinity").isEmpty())
        assertEquals("@style/Theme.ZykeMessage.DialerSheet", dialer.getAttributeNS(android, "theme"))
        assertEquals(0, dialer.getElementsByTagName("intent-filter").length)
        assertEquals(":restart", (0 until activities.length).map { activities.item(it) as Element }
            .single { it.getAttributeNS(android, "name") == ".presentation.RestartActivity" }.getAttributeNS(android, "process"))
        // The launcher entry is an activity-alias per icon colour (see AppIconChoice); MainActivity itself has none.
        assertEquals(0, main.getElementsByTagName("intent-filter").length)
        // The three suite apps have aliases of their own (SuitePolicyTest); the icon colours are the aliases that target MainActivity.
        val aliases = manifest.getElementsByTagName("activity-alias").let { list -> (0 until list.length).map { list.item(it) as Element } }
            .filter { it.getAttributeNS(android, "targetActivity") == ".presentation.MainActivity" }
        assertEquals(AppIconChoice.entries.size, aliases.size)
        aliases.forEach { alias ->
            val name = alias.getAttributeNS(android, "name")
            assertEquals(name, ".presentation.MainActivity", alias.getAttributeNS(android, "targetActivity"))
            assertEquals(name, "true", alias.getAttributeNS(android, "exported"))
            // Only the default icon is enabled in the manifest; the others are switched on from Settings.
            assertEquals(name, if (name == ".IconDefault") "true" else "false", alias.getAttributeNS(android, "enabled"))
            val filter = alias.getElementsByTagName("intent-filter").item(0) as Element
            assertEquals(name, listOf("android.intent.action.MAIN"), filter.getElementsByTagName("action").names("name"))
            assertEquals(name, listOf("android.intent.category.LAUNCHER"), filter.getElementsByTagName("category").names("name"))
            assertTrue(name, alias.getAttributeNS(android, "icon").startsWith("@mipmap/"))
            // The long-press "Share logs" shortcut must work whichever alias is enabled.
            val meta = alias.getElementsByTagName("meta-data").let { list -> (0 until list.length).map { list.item(it) as Element } }
                .single { it.getAttributeNS(android, "name") == "android.app.shortcuts" }
            assertEquals(name, "@xml/shortcuts", meta.getAttributeNS(android, "resource"))
        }
        val shortcuts = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
            .parse(Sources.appFile("src/main/res/xml/shortcuts.xml")).documentElement
        val shortcutList = shortcuts.getElementsByTagName("shortcut").let { list -> (0 until list.length).map { list.item(it) as Element } }
        assertEquals(listOf("share_logs", "demo_mode"), shortcutList.map { it.getAttributeNS(android, "shortcutId") })
        val targets = mapOf(
            "share_logs" to ("com.zyke.message.presentation.ShareLogsActivity" to "ic_share_24"),
            "demo_mode" to ("com.zyke.message.presentation.DemoActivity" to "ic_shortcut_demo_24")
        )
        for (shortcut in shortcutList) {
            val id = shortcut.getAttributeNS(android, "shortcutId")
            val target = shortcut.getElementsByTagName("intent").item(0) as Element
            assertEquals("com.zyke.message", target.getAttributeNS(android, "targetPackage"))
            assertEquals(targets.getValue(id).first, target.getAttributeNS(android, "targetClass"))
            assertTrue(Sources.appFile("src/main/res/drawable/${targets.getValue(id).second}.xml").exists())
            assertTrue(id, shortcut.getAttributeNS(android, "shortcutShortLabel").startsWith("@string/"))
        }

        // That activity must keep working when the rest of the app cannot start: no container, stores, view models or Compose.
        val source = Sources.declaring("class ShareLogsActivity").text
        assertFalse("AppContainer" in source || "ViewModel" in source || "SharedPreferences" in source || "androidx.compose" in source)
        assertTrue(source.contains(": Activity()"))
        val demo = Sources.declaring("class DemoActivity").text
        assertFalse("AppContainer" in demo || "ViewModel" in demo || "androidx.compose" in demo || "container" in demo.substringAfter("class DemoActivity"))
        assertTrue(demo.contains(": Activity()"))

        // Receivers exist for the widget, the morning alarm, the restart, the copy button, live alerts and the sent report of a shared code and the refresh of balances before the digest.
        val receivers = manifest.getElementsByTagName("receiver")
        assertEquals(
            setOf(
                ".notifications.DaysAheadWidget", ".notifications.DigestReceiver", ".notifications.BootReceiver",
                ".notifications.CopyCodeReceiver", ".notifications.SmsReceiver", ".notifications.ReminderReceiver",
                ".notifications.WeeklyReceiver", ".notifications.QuickAddWidget", ".notifications.MarketCloseReceiver",
                ".notifications.CodeShareStatusReceiver", ".notifications.FlightAlarmReceiver", ".notifications.TrainAlarmReceiver",
                ".notifications.BalanceRefreshReceiver", ".notifications.SmsDeliverReceiver", ".notifications.MmsDeliverReceiver",
                ".notifications.MessageActionReceiver", ".notifications.SmsStatusReceiver", ".notifications.WhatsAppDialerWidget",
                ".notifications.InCallActionReceiver", ".notifications.CalendarAgendaWidget", ".notifications.MissedCallReceiver",
                ".notifications.VoicemailReceiver"
            ),
            receivers.names("name").toSet()
        )
        // Exported receivers: the three the phone's telephony service must reach, each guarded by the system-only permission that keeps every other
        // app from sending to it. SmsReceiver (SMS_RECEIVED, for the person who keeps another default app) is disabled until the person opts in;
        // SmsDeliverReceiver and MmsDeliverReceiver (the default-app role) get nothing from the system until Zyke holds the SMS role.
        val exported = (0 until receivers.length).map { receivers.item(it) as Element }
            .filter { it.getAttributeNS(android, "exported") == "true" }
        val guards = exported.associate { it.getAttributeNS(android, "name") to it.getAttributeNS(android, "permission") }
        assertEquals(
            mapOf(
                ".notifications.SmsReceiver" to "android.permission.BROADCAST_SMS",
                ".notifications.SmsDeliverReceiver" to "android.permission.BROADCAST_SMS",
                ".notifications.MmsDeliverReceiver" to "android.permission.BROADCAST_WAP_PUSH",
                // The phone's call service hands the missed-call notification to the default phone app, and holds no permission to guard it
                // with (the AOSP dialer's receiver is unguarded too); the receiver trusts nothing in the broadcast and reads the call log itself.
                ".notifications.MissedCallReceiver" to "",
                // The same for the voicemail notification: only the count is read, and the number to call is the phone's own.
                ".notifications.VoicemailReceiver" to ""
            ),
            guards
        )
        val missed = exported.single { it.getAttributeNS(android, "name") == ".notifications.MissedCallReceiver" }
        assertEquals(listOf("android.telecom.action.SHOW_MISSED_CALLS_NOTIFICATION"), missed.getElementsByTagName("action").names("name"))
        val voicemail = exported.single { it.getAttributeNS(android, "name") == ".notifications.VoicemailReceiver" }
        assertEquals(listOf("android.telephony.action.SHOW_VOICEMAIL_NOTIFICATION"), voicemail.getElementsByTagName("action").names("name"))
        assertEquals("false", exported.single { it.getAttributeNS(android, "name") == ".notifications.SmsReceiver" }.getAttributeNS(android, "enabled"))
        // The two buttons' receivers are reachable only through Zyke's own PendingIntents.
        for (name in listOf(".notifications.MessageActionReceiver", ".notifications.SmsStatusReceiver")) {
            val internal = (0 until receivers.length).map { receivers.item(it) as Element }.single { it.getAttributeNS(android, "name") == name }
            assertEquals(name, "false", internal.getAttributeNS(android, "exported"))
            assertEquals(name, 0, internal.getElementsByTagName("intent-filter").length)
        }

        val services = manifest.getElementsByTagName("service")
        assertEquals(9, services.length) // the eighth is Zyke Phone's call service (InCallPolicyTest pins it), the ninth the call recording service (RecordingPolicyTest)
        // The scheduled backup job: only the system's job scheduler can start it.
        val backupJob = (0 until services.length).map { services.item(it) as Element }
            .single { it.getAttributeNS(android, "name") == ".data.backup.BackupJobService" }
        assertEquals("false", backupJob.getAttributeNS(android, "exported"))
        assertEquals("android.permission.BIND_JOB_SERVICE", backupJob.getAttributeNS(android, "permission"))
        // The quick-settings tile is the one exported service: the system's quick-settings host must bind it, and
        // BIND_QUICK_SETTINGS_TILE keeps every other app from doing so. It only opens the entry sheet.
        val tile = (0 until services.length).map { services.item(it) as Element }
            .single { it.getAttributeNS(android, "name") == ".notifications.QuickAddTileService" }
        assertEquals("true", tile.getAttributeNS(android, "exported"))
        assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE", tile.getAttributeNS(android, "permission"))
        // Neither of the other two is exported: the second only runs while a large inbox is read, and stops by itself.
        val backfill = (0 until services.length).map { services.item(it) as Element }
            .single { it.getAttributeNS(android, "name") == ".notifications.BackfillService" }
        assertEquals("false", backfill.getAttributeNS(android, "exported"))
        assertEquals("dataSync", backfill.getAttributeNS(android, "foregroundServiceType"))
        // The flight tracking service: not exported, a data-sync foreground service (declared type + FOREGROUND_SERVICE_DATA_SYNC above),
        // started by the app or by the app's own alarm; it asks the network only through FlightService's one fetcher.
        val flightService = (0 until services.length).map { services.item(it) as Element }
            .single { it.getAttributeNS(android, "name") == ".notifications.FlightTrackingService" }
        assertEquals("false", flightService.getAttributeNS(android, "exported"))
        assertEquals("dataSync", flightService.getAttributeNS(android, "foregroundServiceType"))
        assertEquals(0, flightService.getElementsByTagName("intent-filter").length)
        assertEquals("", flightService.getAttributeNS(android, "permission"))
        val trainService = (0 until services.length).map { services.item(it) as Element }
            .single { it.getAttributeNS(android, "name") == ".notifications.TrainTrackingService" }
        assertEquals("false", trainService.getAttributeNS(android, "exported"))
        assertEquals("dataSync", trainService.getAttributeNS(android, "foregroundServiceType"))
        assertEquals(0, trainService.getElementsByTagName("intent-filter").length)
        assertEquals("", trainService.getAttributeNS(android, "permission"))
        val trainReceiver = (0 until receivers.length).map { receivers.item(it) as Element }
            .single { it.getAttributeNS(android, "name") == ".notifications.TrainAlarmReceiver" }
        assertEquals("false", trainReceiver.getAttributeNS(android, "exported"))
        assertEquals(0, trainReceiver.getElementsByTagName("intent-filter").length)
        val flightReceiver = (0 until receivers.length).map { receivers.item(it) as Element }
            .single { it.getAttributeNS(android, "name") == ".notifications.FlightAlarmReceiver" }
        assertEquals("false", flightReceiver.getAttributeNS(android, "exported"))
        assertEquals(0, flightReceiver.getElementsByTagName("intent-filter").length)
        val service = (0 until services.length).map { services.item(it) as Element }
            .single { it.getAttributeNS(android, "name") == ".data.sms.RcsNotificationListener" }
        assertEquals("false", service.getAttributeNS(android, "exported"))
        // Only the system can bind it, and only once the user has granted notification access.
        assertEquals("android.permission.BIND_NOTIFICATION_LISTENER_SERVICE", service.getAttributeNS(android, "permission"))
    }

    @Test
    fun theOnlyProviderIsAPrivateFileProvider() {
        val providers = manifest.getElementsByTagName("provider")
        assertEquals(1, providers.length)
        val provider = providers.item(0) as Element
        assertEquals("androidx.core.content.FileProvider", provider.getAttributeNS(android, "name"))
        assertEquals("false", provider.getAttributeNS(android, "exported"))
        assertEquals("true", provider.getAttributeNS(android, "grantUriPermissions"))

        // And it can only ever expose the reports and shared-logs folders of the private cache.
        val paths = Sources.appText("src/main/res/xml/file_paths.xml")
        assertTrue("""<cache-path name="reports" path="reports/" />""" in paths)
        assertTrue("""<cache-path name="shared_logs" path="shared_logs/" />""" in paths)
        assertTrue("""<cache-path name="shared_recordings" path="shared_recordings/" />""" in paths)
        assertEquals(3, Regex("<cache-path ").findAll(paths).count())
        assertFalse("<external" in paths || "<files-path" in paths || "<root-path" in paths)
    }

    /**
     * Auto Backup may take ONE file only: files/auto_backup/zyke-backup.bin, which is already encrypted with the
     * person's PIN. Preferences, databases, every other file (sender pictures, logs, the key store file, the
     * message-reading cache), external storage and the app root stay out, in the old and the new rules alike.
     */
    @Test
    fun backupRulesTakeOnlyTheEncryptedSnapshotFile() {
        val engine = Sources.declaring("class BackupEngine").text
        assertTrue("""const val DIR = "auto_backup"""" in engine && """const val NAME = "zyke-backup.bin"""" in engine)
        for (name in listOf("backup_rules.xml", "data_extraction_rules.xml")) {
            val root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(Sources.appFile("src/main/res/xml/$name")).documentElement
            val sections = if (name == "backup_rules.xml") listOf(root)
            else listOf("cloud-backup", "device-transfer").map { root.getElementsByTagName(it).item(0) as Element }
            assertEquals(name, if (name == "backup_rules.xml") 1 else 2, sections.size)
            for (section in sections) {
                val includes = section.getElementsByTagName("include")
                assertEquals(name, 1, includes.length)
                val include = includes.item(0) as Element
                assertEquals("file", include.getAttribute("domain"))
                assertEquals("auto_backup/zyke-backup.bin", include.getAttribute("path"))
                val excluded = section.getElementsByTagName("exclude").let { list ->
                    (0 until list.length).map { (list.item(it) as Element).getAttribute("domain") }
                }
                assertTrue(name, excluded.containsAll(listOf("sharedpref", "database", "external", "root")))
            }
        }
    }

    /** Every icon colour in the enum has its alias in the manifest and a launcher icon, and the manifest has no others. */
    @Test
    fun launcherAliasesMatchTheAppIconChoices() {
        val aliases = manifest.getElementsByTagName("activity-alias").let { list -> (0 until list.length).map { list.item(it) as Element } }
            .filter { it.getAttributeNS(android, "targetActivity") == ".presentation.MainActivity" }
            .map { "com.zyke.message" + it.getAttributeNS(android, "name") }
        assertEquals(AppIconChoice.entries.map { it.aliasName }.sorted(), aliases.sorted())
        assertEquals(1, AppIconChoice.entries.count { it.aliasName.endsWith(".IconDefault") })
        AppIconChoice.entries.forEach { choice ->
            val id = if (choice == AppIconChoice.DEFAULT) "ic_launcher" else "ic_launcher_${choice.id}"
            listOf(id, "${id}_round").forEach { icon ->
                val file = Sources.appFile("src/main/res/mipmap-anydpi-v26/$icon.xml")
                assertTrue("$icon has no monochrome layer", "<monochrome" in file.readText())
            }
        }
    }
}
