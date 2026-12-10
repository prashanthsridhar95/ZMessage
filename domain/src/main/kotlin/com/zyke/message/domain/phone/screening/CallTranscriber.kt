package com.zyke.message.domain.phone.screening

import com.zyke.message.domain.demo.AppDemo
import com.zyke.message.domain.phone.incall.EmergencyNumbers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * "Answer & transcribe" (docs/SUITE.md, "Transcribe a call"): the call is answered on the speaker and the phone's own on-device speech
 * recogniser writes down what the caller says, live, so the person can read it and then talk or hang up. It hears the caller the same way a
 * recording does: through the microphone, from the speaker. Nothing is saved: the words live in memory for the call and are gone after it,
 * no audio is kept, and only an on-device recogniser is ever used (a phone without one says so instead of sending sound anywhere).
 */
enum class TranscribeStatus {
    IDLE,
    STARTING,
    LISTENING,

    /** The phone has no on-device recogniser (Android 11 and older, or none installed). */
    UNSUPPORTED,

    /** The recogniser is there but has no model for the phone's language yet. */
    NO_MODEL,
    NO_PERMISSION,
    EMERGENCY,
    FAILED;

    val message: String?
        get() = when (this) {
            UNSUPPORTED -> "No on-device speech recogniser on this phone. Install Speech Services by Google, with your language " +
                "downloaded for offline use."
            NO_MODEL -> "Your language isn't on this phone for offline speech yet. Let it download, then tap Transcribe again."
            NO_PERMISSION -> "Transcribing needs the microphone."
            EMERGENCY -> "Emergency calls are never transcribed."
            FAILED -> "Transcribing stopped. The call goes on."
            else -> null
        }
}

/**
 * What has been heard on [callId]: the finished [lines], oldest first, and the words still being heard ([partial]). [silent] says the
 * recogniser has been listening for a while and no sound at all has reached it (the microphone is silenced or taken by something else),
 * which is not the same as hearing sound it cannot make words of.
 */
data class CallTranscript(
    val callId: String? = null,
    val lines: List<String> = emptyList(),
    val partial: String = "",
    val status: TranscribeStatus = TranscribeStatus.IDLE,
    val silent: Boolean = false
) {
    val active: Boolean get() = status == TranscribeStatus.STARTING || status == TranscribeStatus.LISTENING
    val isEmpty: Boolean get() = lines.isEmpty() && partial.isBlank()
}

object TranscriptRules {
    /** Shown while listening when no sound has reached the recogniser at all. */
    const val SILENT = "No sound is reaching the transcriber. If this call is being recorded, stop recording, then Stop and Start again."

    /** Transcribe is offered for [number]: never an emergency number (it is answered as any call, by the slide). */
    fun offered(number: String): Boolean = !EmergencyNumbers.isEmergency(number)

    /** A long call keeps its latest lines; the oldest go first. */
    const val MAX_LINES = 120
    private const val MAX_LINE = 600

    /** [transcript] with [heard] as a finished line (blank or a repeat of the last line is dropped), and the partial words cleared. */
    fun append(transcript: CallTranscript, heard: String?): CallTranscript {
        val text = clean(heard)
        val repeat = text.isEmpty() || transcript.lines.lastOrNull() == text
        val lines = if (repeat) transcript.lines else (transcript.lines + text).takeLast(MAX_LINES)
        return transcript.copy(lines = lines, partial = "")
    }

    fun partial(transcript: CallTranscript, heard: String?): CallTranscript = transcript.copy(partial = clean(heard))

    private fun clean(heard: String?): String =
        heard.orEmpty().replace(Regex("""\s+"""), " ").trim().take(MAX_LINE).replaceFirstChar { it.uppercaseChar() }
}

/** Writes down what is said on a call, on the device. One call at a time. Implemented in `data/phone/screening`. */
interface CallTranscriber {
    val transcript: StateFlow<CallTranscript>

    /** The phone has an on-device recogniser to try (it may still lack a model for the language: [TranscribeStatus.NO_MODEL]). */
    fun available(): Boolean

    /**
     * Transcribe is offered at all: the Android version can do it (12 and later). The button shows then even when [available] is false,
     * so a phone without a recogniser says what to install instead of hiding the button.
     */
    fun supported(): Boolean = available()

    /** Starts listening for [callId]; refuses an emergency number and a missing microphone permission whatever the caller says. */
    fun start(callId: String, number: String)

    /** Stops listening; the lines stay readable until the next [start] or [clear]. */
    fun stop()

    fun clear()
}

object NoCallTranscriber : CallTranscriber {
    override val transcript: StateFlow<CallTranscript> = MutableStateFlow(CallTranscript())
    override fun available(): Boolean = false
    override fun start(callId: String, number: String) = Unit
    override fun stop() = Unit
    override fun clear() = Unit
}

/** "Test the call screen": made-up words, no microphone. */
class DemoCallTranscriber : CallTranscriber {
    private val state = MutableStateFlow(CallTranscript())
    override val transcript: StateFlow<CallTranscript> get() = state
    override fun available(): Boolean = true

    override fun start(callId: String, number: String) {
        val heard = DEMO_LINES.fold(CallTranscript(callId, status = TranscribeStatus.LISTENING), TranscriptRules::append)
        state.value = TranscriptRules.partial(heard, DEMO_PARTIAL)
    }

    override fun stop() = state.update { it.copy(status = TranscribeStatus.IDLE, partial = "") }
    override fun clear() {
        state.value = CallTranscript()
    }

    private companion object {
        val DEMO_LINES = listOf("Hi, this is Priya from the clinic.", "I'm calling about tomorrow's appointment at ten.")
        const val DEMO_PARTIAL = "could you call us back when"
    }
}

/** The process's transcriber, installed by the `Application` (like `AppRecording`); in Demo mode the made-up one. */
object AppTranscriber {
    @Volatile private var installed: CallTranscriber = NoCallTranscriber
    private val demo by lazy { DemoCallTranscriber() }

    val transcriber: CallTranscriber get() = if (AppDemo.active) demo else installed

    fun install(transcriber: CallTranscriber) {
        installed = transcriber
    }
}
