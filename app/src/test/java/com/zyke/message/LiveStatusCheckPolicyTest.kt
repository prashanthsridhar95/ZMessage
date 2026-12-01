package com.zyke.message

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The developer's "Live status check" (Settings, Flights and trains): it must stay a developer-only tool that adds no network code, no
 * new host and no stored or logged reply, and the fetchers must stay safe on every Android version the app supports.
 */
class LiveStatusCheckPolicyTest {
    /** The text of the file that declares [symbol] (`"object LiveReplyMemo"`), wherever it lives. */
    private fun text(symbol: String) = Sources.declaring(symbol).text
    private val tools get() = text("fun LiveStatusChecks")
    private val memo get() = text("object LiveReplyMemo")
    /** What runs the checks for the tools: the contract holds the samples, the container-side checks ask the two services. */
    private val checks get() = text("object DevTools")
    private val samples get() = text("object DiagnosticsContract")
    private val runner get() = text("class DiagnosticsViewModel")

    @Test fun theToolsAreOnlyForDevelopersAndNeverInTheDemo() {
        val screen = text("fun SettingsRoute")
        assertTrue("if (developerOn) LiveStatusChecks()" in screen)
        assertTrue("AppDeveloper.developerMode.collectAsStateWithLifecycle()" in screen.substringBefore("if (developerOn) LiveStatusChecks()").takeLast(300))
        assertTrue("if (state.demo) return" in tools && "override val demo: Boolean get() = container.demo" in checks)
        for (service in listOf("class TrainService", "class FlightService")) {
            val diagnose = text(service).substringAfter("suspend fun diagnose(").substringBefore("withContext")
            assertTrue("$service must not ask in the demo", "if (demo) return null" in diagnose)
        }
    }

    @Test fun theToolsHaveNoNetworkCodeOfTheirOwn_andAskOnlyThroughTheTwoServices() {
        assertFalse(Regex("HttpURLConnection|openConnection|java\\.net|https?://|Fetcher").containsMatchIn(tools + memo + runner))
        assertTrue("container.trains.diagnose(" in checks && "container.flights.diagnose(" in checks)
        assertTrue("fetcher.diagnose(" in text("class TrainService") && "fetcher.diagnose(" in text("class FlightService"))
        // The samples are public numbers, not the person's trips.
        assertTrue("SAMPLE_TRAIN = \"12676\"" in samples && "SAMPLE_FLIGHT = \"6E 2345\"" in samples)
    }

    @Test fun onlyTheLatestRawReplyIsKept_inMemory_neverStoredOrLogged() {
        assertFalse(Regex("DevLog|BlackBox|Log\\.|println|File\\(|SharedPreferences|getSharedPreferences|writeText|openFileOutput|Context").containsMatchIn(memo))
        assertEquals(1, Regex("private var held").findAll(memo).count())
        assertTrue("@Volatile" in memo)
        // Nothing in the services or the tools logs or stores a reply or its body.
        for (f in listOf(tools, text("class TrainService"), text("class FlightService"))) {
            val logged = f.lines().filter { ("DevLog." in it || "AppLog." in it) }
            assertFalse(logged.any { Regex("body|report|raw", RegexOption.IGNORE_CASE).containsMatchIn(it.substringAfter("{", "")) })
        }
    }

    @Test fun theRawReplyIsSharedThroughTheReportSharingHelper_cutAt64Kb() {
        assertTrue("ReportSharing.share(" in tools)
        assertFalse("startActivity" in tools || "android.content.Intent" in tools)
        assertTrue("fun share(context: Context" in text("object ReportSharing"))
        assertTrue("LiveCheck.shareText(" in memo)
        val domain = Sources.declaring("class LiveCheckReport").text
        assertTrue("const val SHARE_MAX_BYTES = 64 * 1024" in domain)
        assertTrue("Public status reply only; no messages, PNR or personal data." in domain)
    }

    @Test fun theFetchersAreTolerantAndSafeOnOlderAndroid() {
        for (name in listOf("TrainFetcher", "FlightFetcher")) {
            val f = text("class $name")
            assertTrue("Accept-Language" in f && "\"Accept\"" in f)
            assertTrue("instanceFollowRedirects = false" in f)
            assertTrue("NetworkProblem.TIMEOUT) once(" in f)
            assertTrue("fun diagnose(" in f)
            // InputStream.readNBytes(int) needs Android 13; the app's minimum is Android 8.
            assertFalse("$name must not call readNBytes", "readNBytes(" in f.lines().filterNot { it.trim().startsWith("*") || it.trim().startsWith("//") || it.trim().startsWith("/**") }.joinToString("\n"))
        }
    }

    @Test fun theCardsSayBlockedApartFromUnreadable() {
        for (ui in listOf("class TrainsToday", "class FlightsToday")) {
            assertTrue("LiveCheck.cardLine(reason" in text(ui))
        }
        assertTrue("service blocked the request" in Sources.declaring("class LiveCheckReport").text)
    }

    @Test fun theTrainProbeIsGone() {
        assertFalse("TrainProbe" in tools || "Probe train sources" in tools || "probe" in tools.lowercase())
        assertTrue("no TrainProbe or TrainProbeMemo file is left anywhere", Sources.everything().files.none { it.name == "TrainProbe.kt" || it.name == "TrainProbeMemo.kt" })
        // The one equal-width pair of buttons the probe had is gone with it; the remaining buttons are full width.
        assertFalse("ResponsiveRow(" in tools)
    }

    @Test fun theTrainTestUsesTheKeyAndASampleForTodayButNeverShowsOrSharesTheKey() {
        val service = text("class TrainService")
        val diagnose = service.substringAfter("suspend fun diagnose(").substringBefore("/** One run's reply")
        // The key comes from the settings, never from the screen; the sample is today's run of train 12676.
        assertTrue("settings.key()" in diagnose && "LocalDate.now(Stations.ZONE)" in diagnose)
        assertTrue("SAMPLE_TRAIN = \"12676\"" in samples && "checks.trainStatus(DiagnosticsContract.SAMPLE_TRAIN)" in runner)
        // The request shown is the address with a placeholder; the reply and the provider's words are redacted before they are kept.
        assertTrue("TrainApi.redactedRequest(" in diagnose)
        assertTrue("LiveReplyMemo.put(report, TrainApi.redact(body.orEmpty(), key))" in diagnose)
        assertTrue("TrainApi.redact(it, key)" in diagnose)
        // The shared text is redacted once more, whatever put it together.
        val liveCheck = Sources.declaring("class LiveCheckReport").text
        assertTrue("return TrainApi.redact(head + truncate(body))" in liveCheck)
        assertFalse(Regex("settings\\.key\\(\\)|getKey|\\.maskedKey|api_key").containsMatchIn(tools + memo))
        // Nothing on this screen reads the key at all.
        assertFalse("key()" in tools)
    }

    @Test fun theTrainFetcherNeverLogsTheKeyNorPutsItInAnException() {
        val fetcher = text("class TrainFetcher")
        val code = fetcher.lines().filterNot { it.trim().startsWith("*") || it.trim().startsWith("//") || it.trim().startsWith("/**") }
        val logged = code.filter { ("DevLog." in it || "AppLog." in it) || "Log." in it || "println(" in it }
        assertTrue(logged.isNotEmpty())
        // Status codes and exception class names only: no address, no key, no message text.
        for (line in logged) {
            val body = line.substringAfter("{", "")
            assertFalse("log line may hold the address or key: $line", Regex("address|key|safeKey|\\.message|localizedMessage|stackTrace|body|toString").containsMatchIn(body))
        }
        assertFalse(Regex("\\b(e|it|error|t)\\.message\\b|localizedMessage|stackTraceToString|printStackTrace").containsMatchIn(code.joinToString("\n")))
        assertTrue("e.javaClass.simpleName" in fetcher)
        // HTTPS only: one address, and it is https; there is no second attempt on another scheme.
        assertEquals(1, Regex("\"https://").findAll(fetcher).count())
        assertFalse(Regex("(?<![a-z])http://").containsMatchIn(code.joinToString("\n")))
        assertTrue("instanceFollowRedirects = false" in fetcher)
        // The host is pinned in the address itself and is the one the legal text names.
        assertTrue("\"https://indianrailapi.com/api/v2/livetrainstatus/apikey/" in fetcher)
        assertEquals("indianrailapi.com", com.zyke.message.domain.legal.LegalText.HOST_TRAINS)
        // A key that cannot be one is not sent, and what is sent is percent-encoded.
        assertTrue("TrainApi.isValidKey(key)" in fetcher && "URLEncoder.encode(" in fetcher)
    }

    @Test fun aSecureConnectionFailureHasItsOwnCardLineAndNeverFallsBack() {
        assertTrue("Couldn’t make a secure connection" in Sources.declaring("class LiveCheckReport").text)
        assertTrue("is SSLException -> NetworkProblem.TLS" in text("class TrainFetcher"))
    }

    @Test fun theTrainCardNamesTheKeyAndTheLimitAndTheMissingStatus() {
        val domain = Sources.declaring("class LiveCheckReport").text
        for (line in listOf("Train data key was rejected", "Daily limit reached", "Live status unavailable right now", "No running status for this train on this day")) assertTrue(line, line in domain)
        assertTrue("LiveCheck.NO_STATUS_LINE" in text("class TrainsToday"))
        assertTrue("LiveCheck.classify(reply, keyed = true)" in text("class TrainService"))
    }
}
