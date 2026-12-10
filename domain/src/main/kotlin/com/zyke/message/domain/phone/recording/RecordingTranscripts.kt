package com.zyke.message.domain.phone.recording

import com.zyke.message.domain.demo.AppDemo
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.phone.RecentGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Which recording belongs to which call in History (docs/SUITE.md, "Call recording"). The call log and the recordings are kept apart, so a
 * recording is matched to a call by its number and its time: it started no earlier than [EARLY_MS] before the call was logged and no later
 * than the call's end plus [LATE_MS] (the log's time and the recorder's start never agree to the second). Pure.
 */
object RecordingLinks {
    const val EARLY_MS = 15_000L
    const val LATE_MS = 120_000L
    private const val MS_PER_S = 1_000L

    /** The recording made during [entry], if any (the newest when there are several). */
    fun of(entry: CallLogEntry, recordings: List<CallRecording>): CallRecording? {
        val key = RecordingRules.key(entry.number)
        val from = entry.dateMillis - EARLY_MS
        val to = entry.dateMillis + entry.durationSeconds.coerceAtLeast(0L) * MS_PER_S + LATE_MS
        return recordings.filter { RecordingRules.key(it.number) == key && it.startedAt in from..to }.maxByOrNull { it.startedAt }
    }

    /** The newest recording of any call in [group], so a row that folds several calls still says one was recorded. */
    fun of(group: RecentGroup, recordings: List<CallRecording>): CallRecording? =
        if (recordings.isEmpty()) null else group.entries.firstNotNullOfOrNull { of(it, recordings) }
}

/** Where transcribing a saved recording is. */
enum class FileTranscribeStatus {
    IDLE,
    WORKING,
    DONE,

    /** No on-device recogniser that can read a recording (needs Android 13 and an on-device recogniser). */
    UNSUPPORTED,
    NO_MODEL,
    MISSING,
    FAILED;

    val message: String?
        get() = when (this) {
            UNSUPPORTED -> "This phone's speech recogniser can't read a recording. It needs Android 13 or later and an on-device " +
                "recogniser (Speech Services by Google)."
            NO_MODEL -> "Your language isn't on this phone for offline speech yet. Let it download, then try again."
            MISSING -> "The audio file is missing."
            FAILED -> "Transcribing stopped. Try again."
            else -> null
        }
}

/**
 * The words of recording [id] as they are worked out: finished [lines], the words in progress ([partial]) and how far along
 * ([progress], 0 to 1).
 */
data class FileTranscript(
    val id: String? = null,
    val lines: List<String> = emptyList(),
    val partial: String = "",
    val status: FileTranscribeStatus = FileTranscribeStatus.IDLE,
    val progress: Float = 0f
) {
    val working: Boolean get() = status == FileTranscribeStatus.WORKING
    val text: String get() = lines.joinToString("\n")
}

/**
 * Writes down what a saved recording says, with the phone's on-device speech recogniser reading the file (nothing is sent anywhere, and the
 * microphone is never used). One recording at a time; [start] on another replaces it. The finished words are saved beside the recording by
 * whoever asked ([RecordingsRepository.saveTranscript]), so they go when the recording goes.
 */
interface RecordingTranscriber {
    val transcript: StateFlow<FileTranscript>
    fun supported(): Boolean
    fun start(id: String, path: String)
    fun stop()
}

object NoRecordingTranscriber : RecordingTranscriber {
    override val transcript: StateFlow<FileTranscript> = MutableStateFlow(FileTranscript())
    override fun supported(): Boolean = false
    override fun start(id: String, path: String) = Unit
    override fun stop() = Unit
}

/** Demo mode: made-up words at once, never a file. */
class DemoRecordingTranscriber : RecordingTranscriber {
    private val state = MutableStateFlow(FileTranscript())
    override val transcript: StateFlow<FileTranscript> get() = state
    override fun supported(): Boolean = true
    override fun start(id: String, path: String) {
        state.value = FileTranscript(id, DEMO_LINES, status = FileTranscribeStatus.DONE, progress = 1f)
    }

    override fun stop() = state.update { if (it.working) it.copy(status = FileTranscribeStatus.IDLE, partial = "") else it }

    private companion object {
        val DEMO_LINES = listOf("Hello, this is the bank calling about your card.", "Could you confirm the last four digits?")
    }
}

/** The recording transcriber of the process, installed by the `Application`; Demo mode answers with [DemoRecordingTranscriber]. */
object AppRecordingTranscriber {
    @Volatile private var installed: RecordingTranscriber = NoRecordingTranscriber
    private val demo by lazy { DemoRecordingTranscriber() }

    val transcriber: RecordingTranscriber get() = if (AppDemo.active) demo else installed

    fun install(transcriber: RecordingTranscriber) {
        installed = transcriber
    }
}
