package com.zyke.message.data.phone.recording

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import com.zyke.message.domain.diag.AppLog
import com.zyke.message.domain.phone.incall.EmergencyNumbers
import com.zyke.message.domain.phone.recording.CallRecorder
import com.zyke.message.domain.phone.recording.CallRecording
import com.zyke.message.domain.phone.recording.RecordFailure
import com.zyke.message.domain.phone.recording.RecordRequest
import com.zyke.message.domain.phone.recording.RecorderStatus
import com.zyke.message.domain.phone.recording.RecordingAccess
import com.zyke.message.domain.phone.recording.RecordingSource
import com.zyke.message.domain.phone.recording.RecordingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Records a call with the phone's microphone ([docs/SUITE.md], "Call recording"). Android keeps the other end of a call away from apps, so
 * the honest default is the microphone: it hears you, and the other person only as far as the speaker lets them reach it.
 *
 * Steps: [start] checks the hard rules once more (never an emergency call, never without the permission), asks the foreground [host] to start
 * and waits for [hostReady]; then it opens a [MediaRecorder] trying the call's own audio source first (it works only on phones that allow it
 * to an ordinary app, which is nearly none) and falling back to the microphone, and remembers which one worked as the [RecordingSource].
 * [stop] closes the file, drops it when it is empty or shorter than a second, and otherwise saves it through [recordings].
 *
 * Unverified on any phone: what each source captures, which phones silence the microphone during a call, and whether Android lets the service
 * start from the call service on Android 12 and later. Failures are noted by kind (counts only; never a number, a name or a sound).
 */
class MediaCallRecorder(
    context: Context,
    private val storage: RecordingStorage,
    private val recordings: RecordingsRepository,
    private val access: RecordingAccess,
    private val host: RecordingHost,
    private val now: () -> Long
) : CallRecorder, RecordingHostCallbacks {
    private val app: Context = context.applicationContext ?: context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val state = MutableStateFlow<RecorderStatus>(RecorderStatus.Idle)
    private var request: RecordRequest? = null
    private var recorder: MediaRecorder? = null
    private var id: String? = null
    private var began = 0L
    private var source = RecordingSource.YOUR_SIDE
    private var watchdog: Job? = null

    override val status: StateFlow<RecorderStatus> get() = state

    override fun start(request: RecordRequest) {
        when {
            state.value is RecorderStatus.Starting || state.value is RecorderStatus.Recording -> return
            EmergencyNumbers.isEmergency(request.number) -> fail(request, RecordFailure.EMERGENCY)
            !access.micGranted() -> fail(request, RecordFailure.NO_PERMISSION)
            else -> {
                this.request = request
                state.value = RecorderStatus.Starting(request.callId)
                if (!host.start()) fail(request, RecordFailure.SERVICE_REFUSED) else armWatchdog(request)
            }
        }
    }

    private fun armWatchdog(request: RecordRequest) {
        watchdog?.cancel()
        watchdog = scope.launch {
            delay(START_TIMEOUT_MS)
            if (state.value is RecorderStatus.Starting) {
                host.stop()
                fail(request, RecordFailure.SERVICE_REFUSED)
            }
        }
    }

    override fun hostReady() {
        val current = request ?: return
        if (state.value !is RecorderStatus.Starting) return
        watchdog?.cancel()
        val opened = open(current)
        if (opened == null) {
            host.stop()
            fail(current, RecordFailure.MIC_BUSY)
            return
        }
        began = now()
        source = opened
        state.value = RecorderStatus.Recording(current.callId, began, opened)
        AppLog.d("recording") { "started, from the ${if (opened == RecordingSource.BOTH_SIDES) "call" else "microphone"}" }
    }

    override fun hostFailed() {
        val current = request ?: return
        if (state.value is RecorderStatus.Starting) fail(current, RecordFailure.SERVICE_REFUSED)
    }

    /** Opens the recorder, call source first and the microphone after it. Returns the source that worked, or null. */
    private fun open(current: RecordRequest): RecordingSource? {
        val recordingId = storage.newId(current.startedAt)
        id = recordingId
        val file = storage.audio(recordingId)
        for ((audioSource, label) in SOURCES) {
            val made = runCatching { configured(audioSource, file.absolutePath) }.getOrNull()?.let { media ->
                if (runCatching { media.start() }.isSuccess) media else null.also { runCatching { media.release() } }
            }
            if (made != null) {
                recorder = made
                return label
            }
            file.delete()
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun configured(audioSource: Int, path: String): MediaRecorder {
        val media = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(app) else MediaRecorder()
        try {
            media.setAudioSource(audioSource)
            media.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            media.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            media.setAudioChannels(CHANNELS)
            media.setAudioSamplingRate(SAMPLE_RATE)
            media.setAudioEncodingBitRate(BIT_RATE)
            media.setOutputFile(path)
            media.prepare()
        } catch (failure: Exception) {
            runCatching { media.release() }
            throw failure
        }
        return media
    }

    override suspend fun stop(): CallRecording? {
        val current = request
        val media = recorder
        val recordingId = id
        if (current == null || media == null || recordingId == null) {
            if (state.value is RecorderStatus.Starting) {
                watchdog?.cancel()
                host.stop()
                state.value = RecorderStatus.Idle
                request = null
            }
            return null
        }
        recorder = null
        id = null
        request = null
        val saved = withContext(Dispatchers.IO) { finish(media, current, recordingId) }
        host.stop()
        state.value = RecorderStatus.Idle
        AppLog.d("recording") { "stopped, saved ${saved != null}" }
        return saved
    }

    private suspend fun finish(media: MediaRecorder, current: RecordRequest, recordingId: String): CallRecording? {
        val stopped = runCatching { media.stop() }.isSuccess
        runCatching { media.release() }
        val file = storage.audio(recordingId)
        val duration = now() - began
        if (!stopped || duration < MIN_KEEP_MS || file.length() == 0L) {
            storage.remove(recordingId)
            return null
        }
        val saved = CallRecording(
            id = recordingId, number = current.number, name = current.name, startedAt = began, durationMs = duration,
            sizeBytes = file.length(), source = source
        )
        runCatching { recordings.add(saved) }.onFailure {
            storage.remove(recordingId)
            return null
        }
        return saved
    }

    private fun fail(current: RecordRequest, reason: RecordFailure) {
        request = null
        state.value = RecorderStatus.Failed(current.callId, reason)
        AppLog.d("recording") { "not started, reason ${reason.ordinal}" }
    }

    private companion object {
        const val START_TIMEOUT_MS = 5_000L
        const val MIN_KEEP_MS = 1_000L
        const val CHANNELS = 1
        const val SAMPLE_RATE = 44_100
        const val BIT_RATE = 64_000

        /** In order: the call's own audio (needs a privilege almost no ordinary app has), then the microphone. */
        val SOURCES = listOf(
            MediaRecorder.AudioSource.VOICE_CALL to RecordingSource.BOTH_SIDES,
            MediaRecorder.AudioSource.MIC to RecordingSource.YOUR_SIDE
        )
    }
}
