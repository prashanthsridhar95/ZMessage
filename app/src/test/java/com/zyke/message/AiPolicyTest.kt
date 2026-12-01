package com.zyke.message

import com.zyke.message.domain.ai.AiSettings
import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The on-device AI (Gemini Nano through ML Kit GenAI) is optional and must stay contained: one file touches the library, nothing
 * runs unless the person switched it on, nothing runs in Demo mode or from the SMS receiver, nothing is logged, nothing leaves the
 * phone from our code, and its files are in no backup or export. These tests read the sources, so a change that breaks one fails the build.
 */
class AiPolicyTest {
    /** The text of the file that declares [symbol] (`"class AiHub"`), wherever it lives. */
    private fun text(symbol: String) = Sources.declaring(symbol).text
    private fun code(file: Sources.SourceFile) = file.text.lines().map { it.substringBefore("//") }.filter { !it.trimStart().startsWith("*") && !it.trimStart().startsWith("/*") }.joinToString("\n")

    /** The whole AI feature: its presentation, data and domain packages. */
    private val aiFiles get() = Sources.feature("ai").files

    @Test
    fun theLibraryIsImportedInOneFileOnly() {
        val users = Sources.everything().files.filter { "com.google.mlkit" in code(it) }.map { it.path }
        assertEquals(listOf(Sources.declaring("class GeminiNanoEngine").path), users)
        assertTrue(text("class GeminiNanoEngine").contains("class GeminiNanoEngine(private val evidence: ModelEvidenceStore) : OnDeviceAi"))
        val domain = Sources.domain("ai").files.joinToString("\n") { code(it) }
        assertFalse("the domain port knows no Android and no Google library", Regex("""import (android|com\.google|androidx)\.""").containsMatchIn(domain))
    }

    @Test
    fun theDependencyIsDeclaredOnceWithTheAppsMinSdk() {
        val toml = Sources.text("gradle/libs.versions.toml")
        assertTrue("""mlkit-genai-prompt = { group = "com.google.mlkit", name = "genai-prompt"""" in toml)
        val gradle = Sources.appText("build.gradle.kts")
        assertTrue("implementation(libs.mlkit.genai.prompt)" in gradle)
        assertTrue("the library needs API 26", (Regex("""minSdk = (\d+)""").find(gradle)?.groupValues?.get(1)?.toInt() ?: 0) >= 26)
        assertFalse("no cloud fallback library", listOf("firebase", "generativeai", "vertexai").any { it in toml.lowercase() + gradle.lowercase() })
    }

    @Test
    fun nothingRunsFromTheSmsReceiverOrTheBackgroundComponents() {
        // The one exception is the morning digest reading a line prepared earlier through a read-only object (AiExtrasPolicyTest pins that it never asks).
        val offenders = (Sources.layer("notifications") + Sources.data("sms")).files.filter {
            Regex("""\bAiHub\b|domain\.ai\b|data\.ai\b|\.container\.ai\b|presentation\.ai\b""").containsMatchIn(code(it).replace("com.zyke.message.data.ai.DigestNarrativeStore", ""))
        }.map { it.name }
        assertEquals("no AI in receivers, services, widgets or readers", emptyList<String>(), offenders)
    }

    @Test
    fun everythingIsOffUntilTheMasterSwitchAndTheExplanation() {
        val s = AiSettings()
        assertFalse(s.master); assertFalse(s.explained); assertTrue(s.enabled.isEmpty())
        com.zyke.message.domain.ai.AiFeature.entries.forEach { assertFalse(it.name, s.isOn(it)) }
        val repo = text("class AiSettingsRepositoryImpl")
        assertTrue("getBoolean(KEY_MASTER, false)" in repo && "getBoolean(KEY_EXPLAINED, false)" in repo)
        val gate = Sources.declaring("class AiSettings").text
        assertTrue("fun isOn(feature: AiFeature): Boolean = master && explained && feature in enabled" in gate)
    }

    @Test
    fun theDemoNeverBuildsOrCallsTheModel() {
        val hub = text("class AiHub")
        assertTrue("if (demo) NoOnDeviceAi else GeminiNanoEngine(ModelEvidenceStore(context))" in hub)
        assertTrue("if (demo) InMemoryAiSettings() else AiSettingsRepositoryImpl(context)" in hub)
        assertTrue("if (demo) InMemoryAiCache() else PrefsAiCache(context)" in hub)
        assertTrue("AiHub(context, demo, appScope)" in diWiring())
        val gate = Sources.declaring("class AiSettings").text
        assertTrue("!context.demo && settings.isOn(feature) && (availability.canGenerate || context.modelWorked)" in gate)
        assertTrue("!context.demo && settings.isOn(feature) && (availability !is AiAvailability.Unsupported || context.modelWorked)" in gate)
        // The only place the engine is built is behind that check.
        assertEquals(1, Sources.allMain().files.sumOf { Regex("""(?<!class )GeminiNanoEngine\(""").findAll(code(it)).count() })
    }

    @Test
    fun everySurfaceAsksTheGateBeforeShowing() {
        val surfaces = mapOf(
            "fun AskEntry" to "rememberAiVisible(AiFeature.ASK)",
            "fun MonthSentenceCard" to "vm.knownMonthSentence",
            "fun AiSuggestionSheet" to "rememberAiVisible(AiFeature.UNDERSTAND)",
            "fun DashboardScreen" to "rememberAiVisible(com.zyke.message.domain.ai.AiFeature.MONTH)"
        )
        surfaces.forEach { (file, needle) -> assertTrue("$file must check its gate", needle in text(file)) }
        val hub = text("class AiHub")
        for (feature in listOf("UNDERSTAND", "CATEGORIES", "ASK", "MONTH")) assertTrue("AiHub gates $feature", "allowed(AiFeature.$feature)" in hub)
        assertTrue("summaries are background work and respect lite mode", "AiGate.backgroundAllowed(AiFeature.SUMMARIES" in hub)
        assertTrue("the batch respects lite mode and the charger", "AiGate.batchAllowed(" in hub)
    }

    @Test
    fun noPromptOrAnswerIsLogged() {
        val offenders = aiFiles.flatMap { f ->
            code(f).lines().mapIndexedNotNull { i, line ->
                if (Regex("""\b(Log\.[dviwe]\(|DevLog|AppLog|DiagLog|BlackBox|println\(|Timber|printStackTrace|Toast)""").containsMatchIn(line)) "${f.name}:${i + 1}: ${line.trim()}" else null
            }
        }
        assertEquals("no logging, toasts or traces in the AI code:\n" + offenders.joinToString("\n"), emptyList<String>(), offenders)
    }

    @Test
    fun ourCodeMakesNoNetworkCallForIt() {
        val offenders = aiFiles.filter { Regex("""java\.net|HttpURLConnection|okhttp|https?://|URL\(|WebView""").containsMatchIn(code(it)) }.map { it.name }
        assertEquals(emptyList<String>(), offenders)
    }

    @Test
    fun itsFilesAreInNoBackupAndNoExport() {
        val backup = text("object PrefsBackup")
        val excluded = Regex("""EXCLUDED = setOf\(([^)]*)\)""").find(backup)!!.groupValues[1]
        assertEquals("ai_settings", Regex("""const val FILE = "([^"]+)"""").find(text("class AiSettingsRepositoryImpl"))!!.groupValues[1])
        assertEquals("ai_cache", Regex("""const val FILE = "([^"]+)"""").find(text("class PrefsAiCache"))!!.groupValues[1])
        assertTrue("\"ai_settings\"" in excluded && "\"ai_cache\"" in excluded)
        // Nothing that builds an export, a report, a log or a backup (other than the exclusion above) knows the AI.
        val prefsBackup = Sources.declaring("object PrefsBackup").path
        val spots = (Sources.data("export") + Sources.data("backup") + Sources.data("diag") + Sources.domain("diagnostics") +
            Sources.domain("export") + Sources.domain("backup")).files.filter { it.path != prefsBackup }
        val offenders = spots.filter { Regex("""domain\.ai\b|data\.ai\b|AiHub|PrefsAiCache|ai_cache""").containsMatchIn(code(it)) }.map { it.name }
        assertEquals(emptyList<String>(), offenders)
        assertTrue("Delete all my data removes every preference file", "deleteSharedPreferences" in text("object DataWipe"))
    }

    @Test
    fun theOldUnaskedPathStaysUnwired() {
        val container = diWiring()
        assertFalse("ModelTransactionParser(" in container)
        val observe = Sources.declaring("class ObserveMessagesUseCase").text
        assertTrue("ModelTransactionParser(NoModel)" in observe)
    }

    @Test
    fun theSettingsPageIsEqualWidthAndExplainsItself() {
        val page = text("fun AiSettingsContent")
        assertTrue("paired buttons stack on a narrow phone", page.split("ResponsiveRow").size >= 4 && ".cell()" in page)
        assertTrue("the one-time explanation", "Before you switch it on" in page && "no cloud fallback" in page && "can be wrong" in page && "Google's AI Core" in page)
        assertTrue("Demo mode shows labelled examples", "Made-up example" in page && "never uses the AI" in page)
        assertTrue("the actions the page promises", listOf("ModelWatch.downloadLabel", "Clear AI suggestions cache", "Try it", "Check my review pile").all { it in page })
        assertFalse("no looping progress", "CircularProgressIndicator" in page || "LinearProgressIndicator" in page)
        assertTrue("the page is a Settings page", "SettingsGroup.AI -> com.zyke.message.presentation.ai.AiSettingsContent()" in text("fun SettingsRoute"))
    }

    @Test
    fun theTextsNameTheNewDependencyAndWhatItDoes() {
        val privacy = Sources.text("docs/PRIVACY.md")
        for (needle in listOf("On-device AI", "Gemini Nano", "AI Core", "genai-prompt", "GeminiNanoEngine", "ai_cache", "no cloud fallback")) assertTrue("PRIVACY.md lacks $needle", needle.lowercase() in privacy.lowercase())
        assertTrue("com.google.mlkit:genai-prompt" in com.zyke.message.domain.legal.OpenSourceNotices.coveredCoordinates)
        val legal = com.zyke.message.domain.legal.LegalText.fullText()
        assertTrue("On-device AI" in legal && "Gemini Nano" in legal && "AI Core" in legal)
        assertTrue("ML Kit" in Sources.text("NOTICE"))
        assertTrue("genai" in Sources.text("docs/LEGAL_NOTES.md").lowercase() || "ML Kit GenAI" in Sources.text("docs/LEGAL_NOTES.md"))
    }

    @Test
    fun prefsAreReadNullSafely() {
        val repo = text("class AiSettingsRepositoryImpl")
        assertTrue("getStringSet(KEY_FEATURES, null).orEmpty()" in repo)
        assertTrue("substringBefore('|').toLongOrNull()" in text("class PrefsAiCache"))
    }

    @Test
    fun theModelCardNeverLeavesBothButtonsOffAndTryItIgnoresTheStatus() {
        val page = text("fun AiSettingsContent")
        assertTrue("ModelWatch.canDownload(availability, report)" in page)
        assertFalse("Check again must not depend on the status", Regex("""Check again[^\n]*enabled""").containsMatchIn(page))
        assertTrue("repeatOnLifecycle(Lifecycle.State.STARTED)" in page && "ModelWatch.POLL_MS" in page)
        assertTrue("TryItCard()" in page && "canTry" !in page)
        val hub = text("class AiHub")
        assertTrue("ignoreStatus = true" in hub && "availability.value.canGenerate" !in hub.substringAfter("suspend fun tryIt").substringBefore("fun clearCache"))
        val engine = text("class GeminiNanoEngine")
        assertTrue("ModelWatch.afterSuccessfulAnswer" in engine)
    }

    @Test
    fun aRecentAnswerBeatsTheStatusWordAndNothingStaysDownloadingForever() {
        val engine = text("class GeminiNanoEngine")
        assertTrue("the engine keeps the proof and applies it", "evidence.save(at, took)" in engine && "ModelWatch.effective(" in engine)
        assertTrue("the stream-less cap is enforced", "ModelWatch.streamlessExpired(" in engine && "ModelWatch.STREAMLESS_CAP_MS" in engine)
        assertTrue("only a withdrawn model forgets the proof", "AiFailure.UNAVAILABLE) forgetProof()" in engine)
        val store = text("class ModelEvidenceStore")
        assertTrue("the proof is two numbers in the ai_settings file", "AiSettingsRepositoryImpl.FILE" in store && "putLong(KEY_AT, atMs)" in store)
        val gateway = Sources.declaring("class AiGateway").text
        assertTrue("features try when it answered recently", "ModelWatch.worked(engine.report.value" in gateway)
        val hub = text("class AiHub")
        assertTrue("the context carries the proof", "modelWorked = ModelWatch.worked(report.value" in hub)
    }

    @Test
    fun theWarmUpIsOptionalQuietAndGated() {
        val hub = text("class AiHub")
        val warm = hub.substringAfter("fun warmUp()").substringBefore("fun cancelWarmUp")
        assertTrue("ModelWatch.shouldWarmUp(" in warm && "quiet = true" in warm && "WARM_TOKENS" in warm)
        assertTrue("const val WARM_TOKENS = 2" in hub)
        val rule = Sources.declaring("class ModelReport").text
        assertTrue("on && !context.demo && !context.lite" in rule)
        val page = text("fun AiSettingsContent")
        val model = text("class AiViewModel")
        assertTrue("ai.warmUp()" in model && "ai.cancelWarmUp()" in model && "Warming up the model" in page)
    }

    @Test
    fun askZykeIsOnePageWithOneParserAndOneExecutorAndStaysBehindTheGate() {
        val ui = text("fun AskEntry")
        val page = text("fun AskZykePage")
        val bubbles = text("class ChatActions")
        val chat = text("class AskChatViewModel")
        val replies = text("object AskChatContract")
        assertFalse("the old sheet is gone", Sources.presentation("ai").files.any { it.name == "AskHomeSheet.kt" } || "AskResultPane" in ui + page + chat || "AskMoneySheet" in ui + page + chat)
        assertTrue("visible only through the same gate as Search's Ask (master and feature on, not Demo); Demo shows labelled examples", "rememberAiVisible(AiFeature.ASK)" in ui && "visible || ai.demo" in ui)
        assertTrue("one parser and one executor, both in the chat holder", "asking.ask(" in chat && "AskExecutor.run(" in chat && "ai.ask(" !in page + bubbles + ui && "asking.ask(" !in page + bubbles + ui && "AskExecutor" !in page + bubbles + ui)
        assertTrue("the answer text and figures come from the app", "AskAnswer.of(" in chat)
        assertTrue("a plain way out", "Use normal search" in bubbles && "Set up on-device AI" in bubbles && "Search messages for" in bubbles)
        assertTrue("the request before is passed so a follow-up can change part of it", "asking.ask(question, payees, today, previous)" in chat)
        assertTrue("Home and Search both open the page, Home only behind the gate", "askOpen && askShown" in text("fun HomeScreen") && "AskZykePage(" in text("fun HomeScreen") && "AskZykePage(" in ui)
        assertTrue("the field says Ask Zyke and the page is not saved", "\"Ask Zyke\"" in page && "Chats are not saved" in page)
        assertFalse("no library in the chat", "com.google.mlkit" in ui + page + bubbles + chat)
    }

    @Test
    fun theChatIsKeptInMemoryOnlyAndTheDemoNeverAsksTheModel() {
        val chat = code(Sources.declaring("class AskChatViewModel")) + code(Sources.declaring("object AskChatContract"))
        val screens = code(Sources.declaring("fun AskZykePage")) + code(Sources.declaring("class ChatActions")) + code(Sources.declaring("fun AskEntry"))
        val storage = Regex("""SharedPreferences|getSharedPreferences|openFileOutput|FileWriter|File\(|Room|DataStore|PrefsAiCache|AiCache|cache\.put|Serializable|savedState|rememberSaveable\([^)]*entries""")
        assertFalse("conversation text is never written to disk", storage.containsMatchIn(chat))
        assertFalse("the screens save no conversation either", Regex("""SharedPreferences|openFileOutput|DataStore|AiCache""").containsMatchIn(screens))
        assertTrue("the holder is in memory and Clear chat empties it", "val entries: List<ChatEntry> = emptyList()" in chat && "reduce { State() }" in chat && "private fun clear()" in chat)
        assertTrue("in Demo the chat holds only made-up examples and sends nothing", "if (question.isEmpty() || currentState().thinking || showingExamples) return" in chat && "AskExamples.build(" in chat)
        assertTrue("the examples say they are made up", "example = true" in chat && "Example only: made up, not from your messages." in text("class ChatActions"))
        assertTrue("nothing is logged", !Regex("""Log\.|println\(|Toast|Timber""").containsMatchIn(chat + screens))
        assertTrue("a request is the holder's and stops on Stop or Clear", "job?.cancel()" in chat && "private fun stop()" in chat)
    }

    @Test
    fun askZykeFollowsTheHouseRules() {
        val files = listOf("fun AskEntry", "class AskChatViewModel", "object AskChatContract", "class ChatActions", "fun AskZykePage").associateWith { code(Sources.declaring(it)) }
        files.forEach { (name, c) ->
            assertFalse("$name: no labelled return in a composable lambda (D8)", Regex("""return@""").containsMatchIn(c))
            assertFalse("$name: Material's Text would not hide amounts", "androidx.compose.material3.Text" in c)
            assertFalse("$name: no tour anchor, the tour anchors stay once each", "tourAnchor" in c)
            assertFalse("$name: no spinner or looping bar", Regex("""CircularProgressIndicator|LinearProgressIndicator|rememberInfiniteTransition|infiniteRepeatable""").containsMatchIn(c))
        }
        val page = files.getValue("fun AskZykePage")
        assertTrue("it is an AppPage, so Back and Escape close it and it rises with the keyboard", "AppPage(" in page && "scrollable = false" in page)
        assertTrue("haptics go through the funnel on send", "rememberHaptics()" in page && "haptics.tick()" in page && "performHapticFeedback" !in page)
        assertTrue("send is off while empty and becomes stop while thinking", "val canSend = draft.isNotBlank() && !thinking && !demo" in page && "if (thinking) \"Stop\" else \"Send\"" in page)
        assertTrue("single line growing to four", "MAX_INPUT_LINES = 4" in page && "ImeAction.Send" in page)
        assertTrue("the avatar is the Z of the wordmark, not the notification bubble", "R.drawable.zyke_mark" in files.getValue("class ChatActions") && "zyke_icon" !in files.getValue("class ChatActions"))
        assertTrue("the suggestions wrap or scroll above the box, and the empty state shrinks while the keyboard is up", "FlowRow(" in page && "horizontalScroll(" in page && "WindowInsets.ime.getBottom(" in page)
        assertTrue("the page applies the keyboard inset once: no second ime or navigation padding in the chat", "imePadding" !in page + files.getValue("class ChatActions") && "navigationBarsPadding" !in page)
        assertTrue("the calm title is the ordinary text colour", "calm = true" in page)
        assertTrue("the activity resizes for the keyboard explicitly, so the system never pans on top of imePadding", "android:windowSoftInputMode=\"adjustResize\"" in Sources.appText("src/main/AndroidManifest.xml"))
    }
}
