package com.zyke.message.data.phone.screening

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import com.zyke.message.domain.diag.AppLog
import com.zyke.message.domain.phone.incall.EmergencyNumbers
import com.zyke.message.domain.phone.recording.RecordingAccess
import com.zyke.message.domain.phone.screening.CallTranscriber
import com.zyke.message.domain.phone.screening.CallTranscript
import com.zyke.message.domain.phone.screening.TranscribeStatus
import com.zyke.message.domain.phone.screening.TranscriptRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * "Answer & transcribe" over Android's on-device speech recogniser (Android 12 and later). The call is on the speaker, so the recogniser,
 * listening on the microphone, hears the caller the way a recording does. Only [SpeechRecognizer.createOnDeviceSpeechRecognizer] is used:
 * a phone without one is told so, and no sound is ever sent to a server. Nothing is written anywhere; the words live in [transcript].
 *
 * A recogniser stops after each pause, so every finished sentence starts the next round (on the main thread, as Android requires) until
 * [stop]. Unverified on most phones: which ones let the recogniser hear the microphone during a call, and how well it hears the speaker.
 * Failures are logged by kind only (never a word heard, a number or a name).
 */
class SpeechCallTranscriber(context: Context, private val access: RecordingAccess) : CallTranscriber {
    private val app: Context = context.applicationContext ?: context
    private val main = Handler(Looper.getMainLooper())
    private val state = MutableStateFlow(CallTranscript())
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var failures = 0
    private var soundReached = false

    override val transcript: StateFlow<CallTranscript> get() = state

    override fun supported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    override fun available(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(app) }.getOrDefault(false)

    override fun start(callId: String, number: String) = onMain {
        if (listening && state.value.callId == callId) return@onMain
        stopNow()
        val refused = when {
            EmergencyNumbers.isEmergency(number) -> TranscribeStatus.EMERGENCY
            !access.micGranted() -> TranscribeStatus.NO_PERMISSION
            !available() -> TranscribeStatus.UNSUPPORTED
            else -> null
        }
        if (refused != null) {
            state.value = CallTranscript(callId, status = refused)
            AppLog.d("transcribe") { "not started, reason ${refused.ordinal}" }
            return@onMain
        }
        state.value = CallTranscript(callId, status = TranscribeStatus.STARTING)
        listening = true
        failures = 0
        soundReached = false
        // No sound at all after a while: say so, rather than "listening" forever over a silenced microphone.
        main.postDelayed({ if (listening && !soundReached) state.update { it.copy(silent = true) } }, SILENCE_MS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) listen()
    }

    override fun stop() = onMain {
        if (listening) {
            val count = state.value.lines.size
            AppLog.d("transcribe") { "stopped, sound ${if (soundReached) "reached" else "never reached"}, $count sentences" }
        }
        stopNow()
        state.update { it.copy(status = if (it.active) TranscribeStatus.IDLE else it.status, partial = "") }
    }

    override fun clear() = onMain {
        stopNow()
        state.value = CallTranscript()
    }

    private fun stopNow() {
        listening = false
        main.removeCallbacksAndMessages(null)
        recognizer?.let { runCatching { it.cancel() }; runCatching { it.destroy() } }
        recognizer = null
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun listen() {
        if (!listening) return
        val made = recognizer ?: runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(app) }.getOrNull()?.also {
            it.setRecognitionListener(Listener())
            recognizer = it
        }
        if (made == null) {
            end(TranscribeStatus.UNSUPPORTED)
            return
        }
        runCatching { made.startListening(request()) }.onFailure { retry() }
    }

    private fun request(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, PAUSE_MS)
        .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, PAUSE_MS)

    private fun again(delayMs: Long) {
        if (!listening || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        main.postDelayed({ if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) listen() }, delayMs)
    }

    private fun retry() {
        failures++
        if (failures > MAX_FAILURES) end(TranscribeStatus.FAILED) else again(RETRY_MS * failures)
    }

    private fun end(status: TranscribeStatus) {
        stopNow()
        state.update { it.copy(status = status, partial = "") }
        AppLog.d("transcribe") { "stopped, reason ${status.ordinal}" }
    }

    private fun heard(results: Bundle?): String? = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

    private inner class Listener : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (listening) state.update { it.copy(status = TranscribeStatus.LISTENING) }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (listening) state.update { TranscriptRules.partial(it, heard(partialResults)) }
        }

        override fun onResults(results: Bundle?) {
            if (!listening) return
            failures = 0
            state.update { TranscriptRules.append(it, heard(results)) }
            again(0L)
        }

        override fun onError(error: Int) {
            if (!listening) return
            state.update { TranscriptRules.append(it, it.partial) }
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> again(0L)
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> end(TranscribeStatus.NO_PERMISSION)
                ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE -> {
                    // Android 13 and later can fetch the language for offline use; the phone shows its own download prompt.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        recognizer?.let { r -> runCatching { r.triggerModelDownload(request()) } }
                    }
                    end(TranscribeStatus.NO_MODEL)
                }
                else -> {
                    AppLog.d("transcribe") { "recogniser error $error" }
                    // A busy or broken recogniser is made afresh on the next round.
                    recognizer?.let { runCatching { it.destroy() } }
                    recognizer = null
                    retry()
                }
            }
        }

        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) {
            if (!listening || soundReached || rmsdB < SOUND_DB) return
            soundReached = true
            state.update { it.copy(silent = false) }
        }
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private inline fun onMain(crossinline block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post { block() }
    }

    private companion object {
        const val PAUSE_MS = 1_500L
        const val RETRY_MS = 400L
        const val MAX_FAILURES = 5

        /** How long the recogniser may hear nothing at all before the screen says so. */
        const val SILENCE_MS = 6_000L

        /** A level above the recogniser's floor for silence: some sound is reaching it. */
        const val SOUND_DB = 1f

        /** SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED and ERROR_LANGUAGE_UNAVAILABLE (Android 12), by value. */
        const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
        const val ERROR_LANGUAGE_UNAVAILABLE = 13
    }
}
