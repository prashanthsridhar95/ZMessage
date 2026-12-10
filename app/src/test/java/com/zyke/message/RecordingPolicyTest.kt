package com.zyke.message

import com.zyke.message.domain.phone.recording.RecordingCopy
import com.zyke.message.testsupport.Sources
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * Call recording (docs/SUITE.md, "Call recording"): what must hold however the screens grow. Nothing starts without the person's one-time yes and
 * the microphone permission, an emergency call is never recorded, recordings are private files that no backup takes and "Delete all my data"
 * removes, nothing is sent anywhere, and the log holds counts only.
 */
class RecordingPolicyTest {
    private val android = "http://schemas.android.com/apk/res/android"
    private val manifest: Element = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        .parse(Sources.appFile("src/main/AndroidManifest.xml")).documentElement

    private fun elements(tag: String): List<Element> =
        manifest.getElementsByTagName(tag).let { list -> (0 until list.length).map { list.item(it) as Element } }

    private val recordingCode: String
        get() = (Sources.data("phone/recording").files + Sources.presentation("phone/recording").files + Sources.domain("phone/recording").files)
            .joinToString("\n") { it.code }

    @Test
    fun theServiceIsPrivateAndOfTheMicrophoneType() {
        val service = elements("service").single { it.getAttributeNS(android, "name") == ".notifications.CallRecordingService" }
        assertEquals("false", service.getAttributeNS(android, "exported"))
        assertEquals("microphone", service.getAttributeNS(android, "foregroundServiceType"))
        assertEquals(0, service.getElementsByTagName("intent-filter").length)
        val permissions = elements("uses-permission").map { it.getAttributeNS(android, "name") }
        assertTrue("android.permission.RECORD_AUDIO" in permissions && "android.permission.FOREGROUND_SERVICE_MICROPHONE" in permissions)
        assertFalse("no storage permission: recordings are app-private", permissions.any { "EXTERNAL_STORAGE" in it || "MANAGE_" in it })
        val service2 = Sources.declaring("class CallRecordingService").code
        assertTrue("FOREGROUND_SERVICE_TYPE_MICROPHONE" in service2)
    }

    @Test
    fun theMicrophoneIsOpenedInOnePlaceAndTheCallSourceIsTriedFirst() {
        val openers = Sources.allMain().files.filter { Regex("""MediaRecorder|AudioRecord\b|AudioSource""").containsMatchIn(it.code) }.map { it.name }
        assertEquals(listOf("MediaCallRecorder.kt"), openers)
        val recorder = Sources.declaring("class MediaCallRecorder").code
        assertTrue(recorder.indexOf("AudioSource.VOICE_CALL") in 0 until recorder.indexOf("AudioSource.MIC"))
        assertFalse("VOICE_COMMUNICATION would echo-cancel the speaker out of the recording", "VOICE_COMMUNICATION" in recorder)
        val permission = Sources.allMain().files.filter { "RECORD_AUDIO" in it.code }.map { it.name }.toSet()
        assertEquals(setOf("RecordingPrefs.kt", "RecordingPermission.kt"), permission)
    }

    @Test
    fun anEmergencyCallIsNeverRecordedAtThreeLevels() {
        assertTrue("RecordDecision.EMERGENCY" in Sources.declaring("object RecordingRules").code)
        assertTrue("EmergencyNumbers.isEmergency" in Sources.declaring("class RecordingCoordinator").code)
        assertTrue("EmergencyNumbers.isEmergency" in Sources.declaring("class MediaCallRecorder").code)
        assertTrue("EmergencyNumbers.isEmergency" in Sources.declaring("class DemoCallRecorder").code)
        assertTrue("never recorded" in RecordingCopy.EMERGENCY_NOTE)
    }

    @Test
    fun aRecordingStartsOnlyFromTheCoordinator() {
        val starters = Sources.allMain().files.filter { Regex("""\.start\(RecordRequest\(|recorder\.start\(""").containsMatchIn(it.code) }.map { it.name }
        assertTrue("only the coordinator starts a recording: $starters", starters.isEmpty())
        val coordinator = Sources.declaring("class RecordingCoordinator").code
        assertEquals(1, Regex("""recorder\.start\(""").findAll(coordinator).count())
        val start = coordinator.substringAfter("private fun begin(")
        assertTrue("the consent and permission are decided before begin() in manualDecision/autoStarts", "manualDecision" in coordinator)
        assertTrue("begin refuses an emergency call itself", "isEmergency" in start)
        val rules = Sources.declaring("object RecordingRules").code
        assertTrue("!consentGiven(settings) -> RecordDecision.NEEDS_CONSENT" in rules)
        assertTrue("!micGranted -> RecordDecision.NEEDS_PERMISSION" in rules)
        val service = Sources.declaring("class ZykeInCallService").code
        assertFalse("the call service never reaches a recorder directly", Regex("""recorder\.|MediaCallRecorder""").containsMatchIn(service))
    }

    @Test
    fun recordingsArePrivateFilesOutsideEveryBackupAndDeletedWithAllData() {
        val storage = Sources.declaring("class RecordingStorage").code
        assertTrue("filesDir" in storage)
        assertFalse(Regex("""getExternal|Environment\.|MediaStore""").containsMatchIn(recordingCode))
        val cacheUsers = Sources.data("phone/recording").files.filter { "cacheDir" in it.code }.map { it.name }
        assertEquals("only the share copy touches the cache", listOf("FileRecordingsRepository.kt"), cacheUsers)
        for (name in listOf("backup_rules.xml", "data_extraction_rules.xml")) {
            val text = Sources.appText("src/main/res/xml/$name")
            assertTrue("$name excludes the recordings folder", """<exclude domain="file" path="recordings/" />""" in text)
        }
        assertTrue("Delete all my data clears the whole files folder", "app.filesDir.listFiles()?.forEach { it.deleteRecursively() }" in Sources.declaring("object DataWipe").code)
        val backup = Sources.domain("backup").code + Sources.data("backup").code
        assertFalse("no backup option mentions recordings", Regex("""(?i)recording""").containsMatchIn(backup))
    }

    @Test
    fun nothingIsSentAndTheLogHoldsCountsOnly() {
        assertFalse(Regex("""java\.net|HttpURLConnection|OkHttp|Socket|FirebaseAnalytics|\.upload""").containsMatchIn(recordingCode))
        val logLines = (Sources.data("phone/recording").files).flatMap { f -> f.text.lines().filter { "AppLog." in it } }
        assertTrue(logLines.isNotEmpty())
        logLines.forEach { line ->
            assertFalse("a log line names no number, name or sound: $line", Regex("""number|\bname\b|displayName|title|note|request\.|path""").containsMatchIn(line))
        }
        assertFalse(Regex("""(?<!App)Log\.[dwive]\(|Toast|println\(|printStackTrace""").containsMatchIn(recordingCode))
    }

    @Test
    fun theExplainerStatesTheLimitsAndTheLaw() {
        assertTrue("microphone" in RecordingCopy.EXPLAINER && "speaker" in RecordingCopy.EXPLAINER)
        assertTrue("the law is said once, in the explainer", "laws vary" in RecordingCopy.EXPLAINER.lowercase() && "tell them" in RecordingCopy.EXPLAINER)
        assertTrue("the explainer stays short: two sentences", RecordingCopy.EXPLAINER.count { it == '.' } <= 2 && RecordingCopy.EXPLAINER.length <= 140)
        assertTrue("not uploaded" in RecordingCopy.PRIVACY)
        assertTrue("Both sides" in com.zyke.message.domain.phone.recording.RecordingSource.BOTH_SIDES.label)
    }

    @Test
    fun aCallIsTranscribedOnTheDeviceOnlyAndNothingIsKept() {
        val users = Sources.allMain().files.filter { "SpeechRecognizer" in it.code }.map { it.name }.toSet()
        assertEquals("a call's words, and a recording's", setOf("SpeechCallTranscriber.kt", "SpeechFileTranscriber.kt"), users)
        val transcriber = Sources.declaring("class SpeechCallTranscriber").code
        assertTrue("EmergencyNumbers.isEmergency" in transcriber)
        assertTrue("access.micGranted()" in transcriber)
        for (code in listOf(transcriber, Sources.declaring("class SpeechFileTranscriber").code)) {
            assertTrue("createOnDeviceSpeechRecognizer" in code)
            assertFalse("never a recogniser that may send sound to a server", Regex("""\bcreateSpeechRecognizer\(""").containsMatchIn(code))
            assertFalse(
                "the transcriber itself writes nothing anywhere",
                Regex("""SharedPreferences|filesDir|File\(|openFileOutput|Room|java\.net|HttpURLConnection|OkHttp""").containsMatchIn(code)
            )
            assertFalse("no word heard is logged", Regex("""AppLog\.[a-z]\([^)]*\)\s*\{[^}]*(heard|lines|partial|number|text)""").containsMatchIn(code))
        }
        val file = Sources.declaring("class SpeechFileTranscriber").code
        assertTrue("a recording is read from its file, never the microphone", "EXTRA_AUDIO_SOURCE" in file && "readBy()" in file)
        assertTrue("its words go with the recording", "transcript(id).delete()" in Sources.declaring("class RecordingStorage").code)
        val model = Sources.declaring("class InCallViewModel").code
        fun body(name: String) = model.substringAfter("private fun $name(").substringBefore("private fun ")
        assertTrue("Transcribe refuses an emergency call on the screen too", "TranscriptRules.offered" in body("readyToTranscribe"))
        listOf("answerAndTranscribe", "startTranscribing").forEach { assertTrue("$it checks first", "readyToTranscribe(" in body(it)) }
        assertTrue("EmergencyNumbers.isEmergency" in Sources.declaring("object TranscriptRules").code)
    }
}
