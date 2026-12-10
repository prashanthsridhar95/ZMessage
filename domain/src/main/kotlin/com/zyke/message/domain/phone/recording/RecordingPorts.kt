package com.zyke.message.domain.phone.recording

import com.zyke.message.domain.contacts.AppContacts
import com.zyke.message.domain.demo.AppDemo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

/**
 * The saved recordings. Implemented in `data/phone/recording` over app-private files; the files are never in a backup and "Delete all my data"
 * deletes them. [observe] is the one door other screens use (Phone's History reads it for its "Recorded" filter).
 */
@Suppress("TooManyFunctions")
interface RecordingsRepository {
    /** Every recording, newest first; emits again when one is added, changed or deleted. */
    fun observe(): Flow<List<CallRecording>>

    suspend fun rename(id: String, title: String): Boolean
    suspend fun setNote(id: String, note: String): Boolean

    /** Deletes the recordings and their files. Returns how many were deleted. */
    suspend fun delete(ids: List<String>): Int

    /** Deletes every recording whose age passes [retention]. Returns how many. */
    suspend fun applyRetention(retention: RecordingRetention, now: Long): Int

    /** Where the audio is (a local path for the player), or null when it is gone. */
    fun audioPath(id: String): String?

    /** Opens the system share sheet for the recording. Returns false when it cannot. */
    suspend fun share(id: String): Boolean

    /** Copies the recording to [destination] (a document address the person chose in the system's file picker). */
    suspend fun exportTo(id: String, destination: String): Boolean

    /** The saved words of recording [id] (written by "Transcribe" in History), or null when it has none. */
    suspend fun transcript(id: String): String? = null

    /** Saves [text] as the words of recording [id], beside its audio; deleted with it. */
    suspend fun saveTranscript(id: String, text: String): Boolean = false

    suspend fun add(recording: CallRecording)
}

object NoRecordingsRepository : RecordingsRepository {
    override fun observe(): Flow<List<CallRecording>> = flowOf(emptyList())
    override suspend fun rename(id: String, title: String): Boolean = false
    override suspend fun setNote(id: String, note: String): Boolean = false
    override suspend fun delete(ids: List<String>): Int = 0
    override suspend fun applyRetention(retention: RecordingRetention, now: Long): Int = 0
    override fun audioPath(id: String): String? = null
    override suspend fun share(id: String): Boolean = false
    override suspend fun exportTo(id: String, destination: String): Boolean = false
    override suspend fun add(recording: CallRecording) = Unit
}

/** Captures the audio of a call. One recording at a time. Implemented in `data/phone/recording` over the microphone and a foreground service. */
interface CallRecorder {
    val status: StateFlow<RecorderStatus>

    /** Starts capturing; the answer arrives through [status] (the foreground service starts first). Refuses an emergency call whatever the caller says. */
    fun start(request: RecordRequest)

    /** Stops and saves; returns the saved recording, or null when nothing was recording or nothing could be kept. */
    suspend fun stop(): CallRecording?
}

object NoCallRecorder : CallRecorder {
    override val status: StateFlow<RecorderStatus> = MutableStateFlow(RecorderStatus.Idle)
    override fun start(request: RecordRequest) = Unit
    override suspend fun stop(): CallRecording? = null
}

/** The person's recording settings, saved on the phone. */
interface RecordingSettingsStore {
    val settings: StateFlow<RecordingSettings>
    fun update(transform: (RecordingSettings) -> RecordingSettings)
}

object NoRecordingSettingsStore : RecordingSettingsStore {
    override val settings: StateFlow<RecordingSettings> = MutableStateFlow(RecordingSettings())
    override fun update(transform: (RecordingSettings) -> RecordingSettings) = Unit
}

/** What the phone allows right now: the microphone permission. Asked just in time by the screen, never at start-up. */
fun interface RecordingAccess {
    fun micGranted(): Boolean
}

object NoRecordingAccess : RecordingAccess {
    override fun micGranted(): Boolean = false
}

/**
 * The recording parts of the process in one holder, installed by the `Application` (like `AppInCall`) because the call service has no container.
 * Until then everything is a null object. In Demo mode ([AppDemo]) every part answers as a made-up, in-memory pretend (no microphone, no file),
 * so a demo never reaches a real recording. The [coordinator] is the one door that starts a recording.
 */
object AppRecording {
    @Volatile private var installedRecorder: CallRecorder = NoCallRecorder

    @Volatile private var installedRecordings: RecordingsRepository = NoRecordingsRepository

    @Volatile private var installedSettings: RecordingSettingsStore = NoRecordingSettingsStore

    @Volatile private var installedAccess: RecordingAccess = NoRecordingAccess

    @Volatile private var installedCoordinator: RecordingCoordinator = build(
        NoCallRecorder, NoRecordingSettingsStore, NoRecordingAccess, NoRecordingsRepository
    ) { 0L }

    @Volatile private var clock: () -> Long = { 0L }

    private val demoRecordings: InMemoryRecordings by lazy { InMemoryRecordings(DemoRecordings.sample(clock())) }
    private val demoSettings: InMemoryRecordingSettings by lazy {
        InMemoryRecordingSettings(RecordingSettings(consented = true, consentVersion = RecordingCopy.CONSENT_VERSION))
    }
    private val demoRecorder: DemoCallRecorder by lazy { DemoCallRecorder(demoRecordings) { clock() } }
    private val demoCoordinator: RecordingCoordinator by lazy {
        build(demoRecorder, demoSettings, RecordingAccess { true }, demoRecordings) { clock() }
    }

    val recorder: CallRecorder get() = if (AppDemo.active) demoRecorder else installedRecorder
    val recordings: RecordingsRepository get() = if (AppDemo.active) demoRecordings else installedRecordings
    val settings: RecordingSettingsStore get() = if (AppDemo.active) demoSettings else installedSettings
    val access: RecordingAccess get() = if (AppDemo.active) RecordingAccess { true } else installedAccess
    val coordinator: RecordingCoordinator get() = if (AppDemo.active) demoCoordinator else installedCoordinator

    fun install(
        recorder: CallRecorder,
        recordings: RecordingsRepository,
        settings: RecordingSettingsStore,
        access: RecordingAccess,
        now: () -> Long
    ) {
        clock = now
        installedRecorder = recorder
        installedRecordings = recordings
        installedSettings = settings
        installedAccess = access
        installedCoordinator = build(recorder, settings, access, recordings, now)
    }

    private fun build(
        recorder: CallRecorder,
        settings: RecordingSettingsStore,
        access: RecordingAccess,
        recordings: RecordingsRepository,
        now: () -> Long
    ) = RecordingCoordinator(
        recorder, settings, access, recordings, { number -> AppContacts.findByNumber(number) != null }, now
    )
}
