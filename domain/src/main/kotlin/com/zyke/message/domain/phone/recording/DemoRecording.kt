package com.zyke.message.domain.phone.recording

import com.zyke.message.domain.phone.incall.EmergencyNumbers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Recordings held in memory: Demo mode, previews and tests. Nothing here touches a file or a microphone; there is no audio, so [audioPath] is null. */
class InMemoryRecordings(initial: List<CallRecording> = emptyList()) : RecordingsRepository {
    private val items = MutableStateFlow(initial.sortedByDescending { it.startedAt })

    override fun observe(): Flow<List<CallRecording>> = items

    override suspend fun rename(id: String, title: String): Boolean = change(id) { it.copy(title = title.trim()) }
    override suspend fun setNote(id: String, note: String): Boolean = change(id) { it.copy(note = note.trim()) }

    private fun change(id: String, transform: (CallRecording) -> CallRecording): Boolean {
        if (items.value.none { it.id == id }) return false
        items.update { list -> list.map { if (it.id == id) transform(it) else it } }
        return true
    }

    override suspend fun delete(ids: List<String>): Int {
        val before = items.value.size
        items.update { list -> list.filter { it.id !in ids } }
        return before - items.value.size
    }

    override suspend fun applyRetention(retention: RecordingRetention, now: Long): Int {
        val gone = items.value.filter { RecordingRules.expired(it, retention, now) }.map { it.id }
        return delete(gone)
    }

    override fun audioPath(id: String): String? = null
    override suspend fun share(id: String): Boolean = false
    override suspend fun exportTo(id: String, destination: String): Boolean = false

    override suspend fun add(recording: CallRecording) {
        items.update { list -> (list.filter { it.id != recording.id } + recording).sortedByDescending { it.startedAt } }
    }
}

/** Settings held in memory (Demo mode, previews, tests). */
class InMemoryRecordingSettings(initial: RecordingSettings = RecordingSettings()) : RecordingSettingsStore {
    private val state = MutableStateFlow(initial)
    override val settings: StateFlow<RecordingSettings> get() = state
    override fun update(transform: (RecordingSettings) -> RecordingSettings) = state.update(transform)
}

/**
 * A pretend recorder for Demo mode and tests: "recording" is only a status, and stopping it saves a made-up entry to [recordings] with no audio.
 * It never opens a microphone. [DemoRecordings.sample] gives the entries a demo list starts with.
 */
class DemoCallRecorder(private val recordings: RecordingsRepository, private val now: () -> Long) : CallRecorder {
    private val state = MutableStateFlow<RecorderStatus>(RecorderStatus.Idle)
    private var request: RecordRequest? = null
    private var counter = 0

    override val status: StateFlow<RecorderStatus> get() = state

    override fun start(request: RecordRequest) {
        if (EmergencyNumbers.isEmergency(request.number)) {
            state.value = RecorderStatus.Failed(request.callId, RecordFailure.EMERGENCY)
            return
        }
        this.request = request
        state.value = RecorderStatus.Recording(request.callId, now(), RecordingSource.YOUR_SIDE)
    }

    override suspend fun stop(): CallRecording? {
        val current = request ?: return null
        val began = (state.value as? RecorderStatus.Recording)?.startedAt ?: current.startedAt
        request = null
        state.value = RecorderStatus.Idle
        counter += 1
        val saved = CallRecording(
            id = "demo-rec-$counter", number = current.number, name = current.name, startedAt = began,
            durationMs = (now() - began).coerceAtLeast(MIN_DEMO_MS), sizeBytes = DEMO_BYTES, source = RecordingSource.YOUR_SIDE,
            note = RecordingCopy.DEMO_NOTE
        )
        recordings.add(saved)
        return saved
    }

    private companion object {
        const val MIN_DEMO_MS = 1_000L
        const val DEMO_BYTES = 48_000L
    }
}

/** The made-up recordings of Demo mode. Their people and numbers are invented. */
object DemoRecordings {
    private const val DAY = 86_400_000L
    private const val HOUR = 3_600_000L
    private const val NINE_DAYS = 9 * DAY
    private const val SAMPLE_A_MS = 312_000L
    private const val SAMPLE_B_MS = 95_000L
    private const val SAMPLE_C_MS = 41_000L
    private const val SAMPLE_A_BYTES = 2_400_000L
    private const val SAMPLE_B_BYTES = 760_000L
    private const val SAMPLE_C_BYTES = 330_000L

    fun sample(now: Long): List<CallRecording> = listOf(
        CallRecording(
            "demo-rec-a", "+91 98765 00001", "Asha (demo)", now - HOUR, SAMPLE_A_MS, SAMPLE_A_BYTES, RecordingSource.YOUR_SIDE,
            note = RecordingCopy.DEMO_NOTE
        ),
        CallRecording(
            "demo-rec-b", "+91 98765 00002", "Landlord (demo)", now - 2 * DAY, SAMPLE_B_MS, SAMPLE_B_BYTES, RecordingSource.BOTH_SIDES,
            title = "Rent agreement", note = RecordingCopy.DEMO_NOTE
        ),
        CallRecording(
            "demo-rec-c", "+91 98765 00003", null, now - NINE_DAYS, SAMPLE_C_MS, SAMPLE_C_BYTES, RecordingSource.YOUR_SIDE,
            note = RecordingCopy.DEMO_NOTE
        )
    )
}

/** Observes only the recordings of [number] (the History screen's per-number view). */
fun RecordingsRepository.observeFor(number: String): Flow<List<CallRecording>> {
    val key = RecordingRules.key(number)
    return observe().map { list -> if (key.isEmpty()) emptyList() else list.filter { RecordingRules.key(it.number) == key } }
}
