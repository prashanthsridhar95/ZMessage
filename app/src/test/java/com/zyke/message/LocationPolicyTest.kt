package com.zyke.message

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Remember where I spend" asks the phone where it is, so the doors to that are pinned here: who may ask, from where, that a
 * position is rounded, never logged, never backed up unless the person opted in, never taken in the demo, and that no map picture
 * is requested before the person agreed.
 */
class LocationPolicyTest {
    private fun kotlinFiles() = Sources.allMain().files
    /** The text of the file that declares [symbol] (`"object PlaceCapturer"`), wherever it lives. */
    private fun text(symbol: String) = Sources.declaring(symbol).text
    private fun code(file: Sources.SourceFile) = file.text.lines().filter { !it.trim().startsWith("//") && !it.trim().startsWith("*") && !it.trim().startsWith("/*") }

    @Test fun onlyTheCaptureClassAsksThePhoneForAPosition() {
        val api = Regex("""LocationManager|getCurrentLocation|getLastKnownLocation|requestLocationUpdates|requestSingleUpdate|android\.location\.Location\b|LocationListener|LocationCallback|FusedLocation|LocationServices|GnssStatus|addProximityAlert|GeofencingClient""")
        val offenders = kotlinFiles().filter { f -> code(f).any { !it.startsWith("import ") && api.containsMatchIn(it) } }.map { it.name }
        assertEquals(listOf(Sources.declaring("object PlaceCapturer").name), offenders)
        // One fix per message: no repeating updates, no long-lived listener, no service of its own.
        val capturer = text("object PlaceCapturer")
        assertFalse(Regex("""requestLocationUpdates|requestSingleUpdate|addProximityAlert|startForeground|\bService\b""").containsMatchIn(code(Sources.declaring("object PlaceCapturer")).joinToString("\n")))
        assertTrue("the fix is a getCurrentLocation call (API 30) with a time limit", capturer.contains("getCurrentLocation(provider, signal") && capturer.contains("withTimeoutOrNull(FIX_TIMEOUT_MS)"))
        assertTrue("and falls back to a last known position under two minutes old", capturer.contains("FRESH_MS = 120_000L") && capturer.contains("getLastKnownLocation"))
        assertTrue("network first, then GPS", capturer.indexOf("NETWORK_PROVIDER") < capturer.indexOf("GPS_PROVIDER"))
        assertTrue("API 30 call is guarded", capturer.contains("Build.VERSION.SDK_INT >= Build.VERSION_CODES.R") && capturer.contains("RequiresApi(Build.VERSION_CODES.R)"))
    }

    @Test fun noPlayServicesLocationAndNoNewLibrary() {
        for ((label, text) in listOf("libs.versions.toml" to Sources.text("gradle/libs.versions.toml"), "build.gradle.kts" to Sources.appText("build.gradle.kts"))) {
            assertFalse("$label must not depend on a location library", Regex("""play-services-location|play-services-maps|osmdroid|maplibre|mapbox|google.maps|maps-compose""", RegexOption.IGNORE_CASE).containsMatchIn(text))
        }
        assertFalse(kotlinFiles().any { f -> code(f).any { Regex("""com\.google\.android\.gms\.(location|maps)""").containsMatchIn(it) } })
    }

    @Test fun theCaptureIsCalledOnlyFromTheLiveReceiver_afterClassification_whenThePersonOptedIn() {
        val callers = kotlinFiles().filter { f -> code(f).any { it.contains("PlaceCapturer.onPurchaseText(") } }.map { it.name }
        assertEquals(listOf(Sources.declaring("object IncomingTexts").name), callers)
        val receiver = text("object IncomingTexts")
        assertTrue(receiver.indexOf("messageClassifier.classify") in 0 until receiver.indexOf("PlaceCapturer.onPurchaseText("))
        assertTrue("the rule is the tested domain one", receiver.contains("PlaceCapture.decide(classified"))
        assertTrue("only with the switch on", receiver.contains("container.spendPlaces.state.value.settings.enabled"))
        assertTrue("never with reading paused", receiver.contains("&& !settings.readingPaused"))
        assertTrue("never in the demo", receiver.contains("DemoMode.active"))
        val capturer = text("object PlaceCapturer")
        assertTrue(capturer.substringAfter("suspend fun onPurchaseText").substringBefore("private suspend fun capture").contains("DemoMode.active) return"))
        assertTrue(capturer.contains("!settings.enabled || app.settings.value.readingPaused"))
        // The receiver is still off in the manifest until a switch turns it on, and the switch of places is one of them.
        assertTrue(Sources.appText("src/main/AndroidManifest.xml").substringAfter("notifications.SmsReceiver").substringBefore("</receiver>").contains("android:enabled=\"false\""))
        assertTrue(text("object LiveAlerts").contains("container.spendPlaces.state.value.settings.enabled"))
    }

    @Test fun aStoredPositionIsRoundedAndNeverLogged() {
        assertTrue(text("object PlaceCapturer").contains("SpendPlace.make(PlaceKey.of(message.message), fix.latitude, fix.longitude"))
        val domain = Sources.declaring("class SpendPlace").text
        assertTrue(domain.contains("Math.round(degrees * 10_000.0) / 10_000.0"))
        // Only SpendPlace.make builds a place from a fix: nobody constructs one from raw coordinates outside the repository's loader and the demo.
        val builders = kotlinFiles().filter { f -> code(f).any { Regex("""(?<![\w.])SpendPlace\(""").containsMatchIn(it) } }.map { it.name }.sorted()
        assertEquals(listOf(Sources.declaring("class SpendPlaceRepositoryImpl").name), builders)
        val risky = Regex("""\blat\b|\blon\b|latitude|longitude|coordinates|\.lat\b|\.lon\b|amount|payee|\.body\b|\.address\b""", RegexOption.IGNORE_CASE)
        val logging = Regex("""(?:DevLog|AppLog)\.|Log\.[dievw]\(|println|BlackBox|Timber""")
        val files = listOf("object PlaceCapturer", "object PlaceNamer", "object PlaceRetention", "class TileFetcher", "class TileSource", "class TileCache",
            "class SpendPlaceRepositoryImpl", "fun SpendPlaceSection", "fun SpendMapPage", "fun SlippyMap", "fun PlacesSettingsContent")
        for (name in files) for (line in code(Sources.declaring(name))) {
            if (logging.containsMatchIn(line)) assertFalse("$name logs something that may hold a position, amount or name: ${line.trim()}", risky.containsMatchIn(line.substringAfter("DevLog.d(")))
        }
        // Exceptions are logged by class only.
        for (name in files) assertFalse(name, code(Sources.declaring(name)).filter { !it.startsWith("import ") }.any { Regex("""\b(e|it|error|t)\.message\b|localizedMessage|stackTraceToString""").containsMatchIn(it) })
    }

    @Test fun placesAreLeftOutOfBackupsUnlessTheyOptedIn() {
        val backup = text("object PrefsBackup")
        assertTrue(Regex("""EXCLUDED = setOf\([^)]*"spend_places_settings"""").containsMatchIn(backup))
        assertFalse("the places file is not in the always-excluded list: it is opt-in", Regex("""EXCLUDED = setOf\([^)]*"spend_places"[,)]""").containsMatchIn(backup))
        assertTrue(backup.contains("""OPT_IN = setOf("spend_places")"""))
        assertTrue(backup.contains("""SETTINGS_FILE = "spend_places_settings"""") && backup.contains("""BACKUP_FLAG = "backup""""))
        assertTrue("a snapshot is made from opted-in files only", backup.contains("includesForCapture(context, it)") && backup.contains("placesOptedIn(context)"))
        val repo = text("class SpendPlaceRepositoryImpl")
        assertTrue(repo.contains("""PLACES_FILE = "spend_places"""") && repo.contains("""SETTINGS_FILE = "spend_places_settings"""") && repo.contains(""".putBoolean("backup", c.includeInBackup)"""))
        val defaults = Sources.declaring("class SpendPlace").text
        assertTrue(defaults.contains("val enabled: Boolean = false") && defaults.contains("val includeInBackup: Boolean = false") && defaults.contains("val mapPictures: Boolean = false") && defaults.contains("DEFAULT_KEEP_MONTHS = 24"))
        assertTrue(Sources.appText("src/main/res/xml/backup_rules.xml").contains("""<exclude domain="sharedpref" path="." />"""))
    }

    @Test fun theDemoNeverTouchesLocationOrTheMapServer() {
        val container = diWiring()
        assertTrue(container.contains("if (demo) com.zyke.message.domain.places.SpendPlaceStore() else com.zyke.message.data.repository.SpendPlaceRepositoryImpl(context)"))
        val page = text("fun SpendMapPage")
        assertTrue(page.contains("val showPictures = settings.mapPictures && !demo"))
        assertTrue(page.contains("Map pictures are off in demo"))
        val thumb = text("fun SpendPlaceSection")
        assertTrue(thumb.contains("if (pictures && !demo) TileImageSource(provider.open())") && thumb.contains("Map pictures are off in demo"))
        val seeder = text("object DemoSeeder")
        assertTrue(seeder.contains("DemoPlaces.place(") && !seeder.contains("PlaceCapturer"))
        assertTrue(text("object PlaceRetention").contains("DemoMode.active) return"))
    }

    @Test fun mapPicturesAreAskedForOnlyWhenTheMapIsShown_andOnlyAfterTheyAgreed() {
        val constructors = kotlinFiles().filter { f -> code(f).any { Regex("""(?<![\w.])TileImageSource\(""").containsMatchIn(it) && !it.contains("class TileImageSource") } }.map { it.name }.sorted()
        assertEquals("only the two map pages open a picture source", listOf(Sources.declaring("fun SpendPlaceSection").name, Sources.declaring("fun SpendMapPage").name), constructors)
        val sources = kotlinFiles().filter { f -> code(f).any { Regex("""(?<![\w.])TileSource\(""").containsMatchIn(it) && !it.contains("class TileSource") } }.map { it.name }.sorted()
        assertEquals("the data layer builds the one source, only through the provider", listOf(Sources.declaring("class MapTileProviderImpl").name), sources)
        assertTrue("presentation reaches the pictures through the domain port, never data.maps", kotlinFiles().filter { "presentation/places" in it.path.replace('\\', '/') }.none { "data.maps" in code(it).joinToString("\n") })
        val fetchers = kotlinFiles().filter { f -> code(f).any { it.contains("TileFetcher") } }.map { it.name }.sorted()
        assertEquals(listOf(Sources.declaring("class TileFetcher").name, Sources.declaring("class TileSource").name), fetchers)
        val page = text("fun SpendMapPage")
        assertTrue(page.contains("Map pictures come from OpenStreetMap; only the tile coordinates being viewed are requested."))
        assertTrue(page.contains("DisposableEffect(tiles) { onDispose { tiles?.close() } }"))
        // Tiles are only requested for what is on screen, two at a time, and the attribution is always shown with them.
        val source = text("class TileSource")
        assertTrue(source.contains("MAX_CONCURRENT = 2") && source.contains("tiles.take(MAX_VISIBLE)") || source.contains("for (t in tiles.take(MAX_VISIBLE))"))
        assertTrue(page.contains("© OpenStreetMap contributors") && text("fun SpendPlaceSection").contains("© OpenStreetMap contributors"))
        assertTrue(text("class TileCache").contains("TTL_MS = 30L * 24 * 3_600_000L") && text("class TileCache").contains("MAX_BYTES = 40L * 1024 * 1024"))
        assertTrue(text("class TileCache").contains("File(cacheDir, \"map_tiles\")"))
    }

    @Test fun theLocationPermissionsAreAskedForOnlyOnTheSettingsPage_andDeletingAsksFirst() {
        val askers = kotlinFiles().filter { f -> code(f).any { it.contains("permission.ACCESS_") && !it.startsWith("import ") } }.map { it.name }.sorted()
        assertEquals(listOf(Sources.declaring("object PlaceCapturer").name, "PlacesPrompt.kt", Sources.declaring("fun PlacesSettingsContent").name), askers)
        val settings = text("fun PlacesSettingsContent")
        assertTrue(settings.contains("Manifest.permission.ACCESS_BACKGROUND_LOCATION") && settings.contains("Build.VERSION_CODES.Q"))
        assertTrue("Android 11 and later: the system settings page", settings.contains("else openAppSettings()"))
        assertTrue(settings.substringAfter("if (deleting)").contains("ConfirmDialog(") && settings.contains("PlacesIntent.DeleteAll") && text("class PlacesViewModel").contains("Intent.DeleteAll -> repository.clearAll()"))
        assertTrue(settings.contains("Delete all places") && settings.contains("PlaceHealth.problem(facts)"))
        assertTrue("the switch explains itself once before asking", settings.contains("else if (!s.explained) explaining = true"))
        val manifest = Sources.appText("src/main/AndroidManifest.xml")
        assertFalse("no location foreground service", Regex("""foregroundServiceType="[^"]*location""").containsMatchIn(manifest))
    }

    @Test fun theGeocoderIsGuarded_andNamesCanBeSwitchedOff() {
        val namer = text("object PlaceNamer")
        assertTrue(namer.contains("Geocoder.isPresent()") && namer.contains("Build.VERSION_CODES.TIRAMISU") && namer.contains("withTimeoutOrNull(TIMEOUT_MS)") && namer.contains("@Suppress(\"DEPRECATION\")"))
        assertTrue(text("fun SpendPlaceSection").contains("geocode -> AppPlaces.system.nameOf(") && text("class PlacesSystemAdapter").contains("PlaceNamer.name(app, lat, lon)"))
        assertTrue(text("fun PlacesSettingsContent").contains("often asks a remote service") || text("fun PlacesSettingsContent").contains("asks a remote service"))
    }

    @Test fun theOnboardingAndUpdatePrompt_neverEnablesBeforeConsent_andIsNeverShownInDemo() {
        val prompt = text("fun PlacesPromptHost")
        // Turn on only leads to the consent page; only its Continue switches capture on, then the system is asked.
        assertTrue(prompt.contains("onPrimary = { phase = PlacesPromptPhase.CONSENT.ordinal }"))
        assertTrue(prompt.contains("onPrimary = { agree() }"))
        // The prompt itself never says "enabled = true": the one intent sent by agree() is the only way it is switched on, and the
        // view model saves it (once for the prompt) before the system is asked.
        val model = text("class PlacesViewModel")
        assertEquals("the prompt never switches anything on itself", 0, Regex("""enabled = true""").findAll(prompt).count())
        assertEquals("PromptAgreed is sent once, in agree()", 1, Regex("""PlacesIntent\.PromptAgreed""").findAll(prompt).count())
        assertTrue(model.contains("Intent.PromptAgreed -> {") && model.contains("it.copy(enabled = true, explained = true, prompted = true)"))
        assertTrue(prompt.indexOf("PlacesIntent.PromptAgreed") < prompt.indexOf("askLocation.launch(arrayOf("))
        assertTrue("a refusal puts the switch back off", prompt.contains("!fine -> { viewModel.onIntent(PlacesIntent.PromptRefused); onDone() }") && model.contains("repository.update { it.copy(enabled = false) }"))
        assertTrue("Not now and back remember the answer", prompt.contains("fun notNow() { answered(); onDone() }") && model.contains("it.copy(prompted = true)"))
        assertTrue("Android 10 dialog, Android 11+ settings", prompt.contains("Build.VERSION_CODES.Q") && prompt.contains("ACTION_APPLICATION_DETAILS_SETTINGS"))
        val activity = text("class MainActivity")
        assertTrue("after the notification steps, never before the lock screen", activity.contains("3 -> {") && activity.contains("PlacesPromptHost(") && activity.contains("&& !locked && !welcomePending"))
        assertTrue("demo asks nothing at all", activity.contains("demo = com.zyke.message.domain.demo.AppDemo.active"))
        val domain = Sources.declaring("class PlacesPromptKind").text
        assertTrue(domain.contains("demo || blocked || answered(settings) -> PlacesPromptKind.NONE"))
        assertTrue("the answered flag lives in the never-backed-up settings file", text("class SpendPlaceRepositoryImpl").contains(".putBoolean(\"prompted\", c.prompted)"))
    }

    @Test fun theMapIsClippedToItsOwnArea() {
        // Tiles moved or zoomed past the map's edge drew over the title bar and the status bar.
        assertTrue(text("fun SlippyMap").contains("BoxWithConstraints(modifier.fillMaxSize().clipToBounds())"))
        assertTrue(text("fun SpendMapPage").contains("Box(Modifier.weight(1f).fillMaxWidth().clipToBounds())"))
    }
}
