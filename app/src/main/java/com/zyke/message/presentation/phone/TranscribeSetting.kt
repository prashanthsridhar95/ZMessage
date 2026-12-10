package com.zyke.message.presentation.phone

import android.content.Context
import android.content.Intent as AndroidIntent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.R
import com.zyke.message.domain.phone.recording.AppRecording
import com.zyke.message.domain.phone.screening.AppTranscriber
import com.zyke.message.domain.phone.screening.CallTranscript
import com.zyke.message.domain.phone.screening.TranscribeStatus
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.phone.recording.rememberMicrophoneRequest
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing
import kotlinx.coroutines.delay

/**
 * Settings, Transcribe calls: three checks that say plainly whether Transcribe can work on this phone (Android version, an on-device speech
 * recogniser, the microphone), and a test that listens on the microphone for a short while and writes what it hears, live, so the person
 * can see it work before a call needs it. Uses the same transcriber as a call; nothing is saved, and leaving the page ends the test.
 */
@Composable
internal fun TranscribeSettingTray() {
    val context = LocalContext.current
    val transcriber = AppTranscriber.transcriber
    var refresh by remember { mutableIntStateOf(0) }
    var mic by remember { mutableStateOf(AppRecording.access.micGranted()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        mic = AppRecording.access.micGranted()
        refresh++
    }
    val supported = remember(refresh) { transcriber.supported() }
    val available = remember(refresh) { transcriber.available() }
    val heard by transcriber.transcript.collectAsStateWithLifecycle()
    val test = heard.takeIf { it.callId == TEST_ID }
    var startAfterMic by remember { mutableStateOf(false) }
    val askMic = rememberMicrophoneRequest { granted ->
        mic = granted
        if (granted && startAfterMic) transcriber.start(TEST_ID, "")
        startAfterMic = false
    }
    DisposableEffect(transcriber) {
        onDispose { if (transcriber.transcript.value.callId == TEST_ID) transcriber.clear() }
    }
    // A test ends by itself, so the microphone is never left open.
    LaunchedEffect(test?.active) {
        if (test?.active == true) {
            delay(TEST_MS)
            if (transcriber.transcript.value.callId == TEST_ID) transcriber.stop()
        }
    }
    SuiteTray(title = "Transcribe calls") {
        Column(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                "Answers on the speaker and writes what the caller says, on this phone only. Nothing is saved.",
                style = SuiteType.caption, color = SuiteTheme.colors.muted, maxLines = 3
            )
            Check("Android 12 or later", supported, if (supported) "Android ${Build.VERSION.RELEASE}" else "Transcribe needs Android 12")
            Check(
                "On-device speech recogniser", available,
                if (available) "Found. Sound never leaves the phone." else "Not found. Install Speech Services by Google, with your " +
                    "language downloaded for offline use."
            )
            Check("Microphone", mic, if (mic) "Allowed" else "Not allowed yet. The test below asks for it.")
        }
        SuiteLedger(inset = Spacing.lg)
        Column(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            TestResult(test)
            if (test?.active == true) {
                SuiteActionButton("Stop test", { transcriber.stop() }, Modifier.fillMaxWidth(), style = SuiteActionStyle.Quiet)
            } else {
                SuiteActionButton(
                    "Test transcription", {
                        if (mic) {
                            transcriber.start(TEST_ID, "")
                        } else {
                            startAfterMic = true
                            askMic()
                        }
                    },
                    Modifier.fillMaxWidth(), enabled = supported
                )
            }
            SuiteActionButton("Speech settings", { openSpeechSettings(context) }, Modifier.fillMaxWidth(), style = SuiteActionStyle.Quiet)
        }
    }
}

@Composable
private fun Check(title: String, ok: Boolean, detail: String) {
    val colors = SuiteTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top) {
        SuiteIcon(
            if (ok) R.drawable.baseline_check_24 else R.drawable.baseline_close_24,
            tint = if (ok) colors.accentInk else colors.danger
        )
        Column(Modifier.weight(1f)) {
            Text(title, style = SuiteType.title, maxLines = 1)
            Text(detail, style = SuiteType.caption, color = colors.muted, maxLines = 3)
        }
    }
}

/** What the test heard, or why it stopped: the same words and messages a call would show. */
@Composable
private fun TestResult(test: CallTranscript?) {
    val colors = SuiteTheme.colors
    val status = when (test?.status) {
        null -> "Tap the test, then say a sentence. It listens for ${TEST_MS / MS_PER_S} seconds."
        TranscribeStatus.STARTING -> "Getting ready to listen…"
        TranscribeStatus.LISTENING -> if (test.silent) SILENT_TEST else "Listening. Say a sentence."
        TranscribeStatus.IDLE -> when {
            test.lines.isNotEmpty() -> "It works."
            test.silent -> SILENT_TEST
            else -> "Sound reached it, but no words were made out. Try again a little closer to the phone."
        }
        else -> test.status.message ?: "Stopped."
    }
    Text(status, style = SuiteType.body, maxLines = 4)
    test?.lines?.takeLast(SHOWN_LINES)?.forEach { Text(it, style = SuiteType.title, maxLines = 3) }
    if (test != null && test.partial.isNotBlank()) Text(test.partial, style = SuiteType.title, color = colors.muted, maxLines = 3)
}

private fun openSpeechSettings(context: Context) {
    val opened = runCatching {
        context.startActivity(AndroidIntent(Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(AndroidIntent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
    if (!opened) {
        runCatching { context.startActivity(AndroidIntent(Settings.ACTION_SETTINGS).addFlags(AndroidIntent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

private const val TEST_ID = "settings-test"
private const val SILENT_TEST =
    "No sound is reaching the transcriber. Close other apps using the microphone (or a recording) and test again."
private const val TEST_MS = 20_000L
private const val MS_PER_S = 1_000L
private const val SHOWN_LINES = 4
