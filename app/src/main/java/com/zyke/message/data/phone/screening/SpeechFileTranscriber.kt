package com.zyke.message.data.phone.screening

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import com.zyke.message.domain.diag.AppLog
import com.zyke.message.domain.phone.recording.FileTranscribeStatus
import com.zyke.message.domain.phone.recording.FileTranscript
import com.zyke.message.domain.phone.recording.RecordingTranscriber
import com.zyke.message.domain.phone.screening.CallTranscript
import com.zyke.message.domain.phone.screening.TranscriptRules
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * "Transcribe" on a recording in History: the phone's on-device speech recogniser reads the saved file (Android 13 and later), never the
 * microphone and never a server. A [Feeder] thread decodes the audio to 16 kHz mono PCM and writes it into a pipe the recogniser reads
 * ([RecognizerIntent.EXTRA_AUDIO_SOURCE]) as one segmented session, so it carries on past pauses to the end of the file.
 *
 * A recogniser that ignores the pipe would open the microphone instead, so if it has not read the file after a few seconds the session is
 * ended and the phone is said to be unable. Nothing is written here: whoever asked saves the finished words. Logs hold counts only.
 */
class SpeechFileTranscriber(context: Context) : RecordingTranscriber {
    private val app: Context = context.applicationContext ?: context
    private val main = Handler(Looper.getMainLooper())
    private val state = MutableStateFlow(FileTranscript())
    private var recognizer: SpeechRecognizer? = null
    private var source: ParcelFileDescriptor? = null
    private var feeder: Feeder? = null
    private var running = false

    override val transcript: StateFlow<FileTranscript> get() = state

    override fun supported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(app) }.getOrDefault(false)

    override fun start(id: String, path: String) = onMain {
        stopNow()
        if (!supported()) {
            state.value = FileTranscript(id, status = FileTranscribeStatus.UNSUPPORTED)
            return@onMain
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) begin(id, path)
    }

    override fun stop() = onMain {
        stopNow()
        state.update { if (it.working) it.copy(status = FileTranscribeStatus.IDLE, partial = "") else it }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun begin(id: String, path: String) {
        val pipe = runCatching { ParcelFileDescriptor.createPipe() }.getOrNull()
        val made = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(app) }.getOrNull()
        if (pipe == null || made == null) {
            pipe?.forEach { runCatching { it.close() } }
            made?.let { runCatching { it.destroy() } }
            state.value = FileTranscript(id, status = if (made == null) FileTranscribeStatus.UNSUPPORTED else FileTranscribeStatus.FAILED)
            return
        }
        made.setRecognitionListener(Listener(id))
        recognizer = made
        source = pipe[0]
        running = true
        state.value = FileTranscript(id, status = FileTranscribeStatus.WORKING)
        val feed = Feeder(
            path, ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]),
            onProgress = { p -> main.post { if (running && state.value.id == id) state.update { it.copy(progress = p) } } },
            onEnd = { ok -> main.post { fed(id, ok) } }
        )
        feeder = feed
        if (runCatching { made.startListening(request(pipe[0])) }.isFailure) {
            end(FileTranscribeStatus.FAILED)
            return
        }
        feed.start()
        // A recogniser that does not read the pipe would be listening to the microphone: end it rather than write down the room.
        main.postDelayed({
            if (running && state.value.id == id && !feed.readBy()) {
                AppLog.d("transcribe-file") { "recogniser did not read the file" }
                end(FileTranscribeStatus.UNSUPPORTED)
            }
        }, READ_CHECK_MS)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun request(audio: ParcelFileDescriptor): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, audio)
        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, Feeder.RATE)
        .putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)

    /** The file has been read to its end (or could not be): the recogniser now finishes; if it says nothing more, what is there is it. */
    private fun fed(id: String, ok: Boolean) {
        if (!running || state.value.id != id) return
        if (!ok) {
            end(FileTranscribeStatus.FAILED)
            return
        }
        main.postDelayed({ if (running && state.value.id == id) finish() }, FINISH_GRACE_MS)
    }

    private fun finish() {
        val count = state.value.lines.size
        AppLog.d("transcribe-file") { "done, $count sentences" }
        stopNow()
        state.update { it.copy(status = FileTranscribeStatus.DONE, progress = 1f, partial = "") }
    }

    private fun end(status: FileTranscribeStatus) {
        AppLog.d("transcribe-file") { "stopped, reason ${status.ordinal}" }
        stopNow()
        state.update { it.copy(status = status, partial = "") }
    }

    private fun stopNow() {
        running = false
        main.removeCallbacksAndMessages(null)
        feeder?.cancelled = true
        feeder = null
        recognizer?.let { runCatching { it.cancel() }; runCatching { it.destroy() } }
        recognizer = null
        // Closing the read end also stops a feeder that is waiting to write.
        source?.let { runCatching { it.close() } }
        source = null
    }

    /** Android 13 and later can fetch the missing language for offline use; the phone shows its own download prompt. */
    private fun askForLanguage() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val audio = source ?: return
        recognizer?.let { r -> runCatching { r.triggerModelDownload(request(audio)) } }
    }

    private fun heard(results: Bundle?): String? = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

    private fun add(heard: String?) = state.update { now ->
        val merged = TranscriptRules.append(CallTranscript(lines = now.lines), heard)
        now.copy(lines = merged.lines, partial = "")
    }

    private inner class Listener(private val id: String) : RecognitionListener {
        private fun live() = running && state.value.id == id

        override fun onPartialResults(partialResults: Bundle?) {
            if (live()) state.update { it.copy(partial = heard(partialResults).orEmpty().trim()) }
        }

        override fun onSegmentResults(segmentResults: Bundle) {
            if (live()) add(heard(segmentResults))
        }

        override fun onEndOfSegmentedSession() {
            if (live()) finish()
        }

        override fun onResults(results: Bundle?) {
            if (!live()) return
            add(heard(results))
            finish()
        }

        override fun onError(error: Int) {
            if (!live()) return
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> finish()
                ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE -> {
                    askForLanguage()
                    end(FileTranscribeStatus.NO_MODEL)
                }
                else -> {
                    AppLog.d("transcribe-file") { "recogniser error $error" }
                    if (state.value.lines.isNotEmpty()) finish() else end(FileTranscribeStatus.FAILED)
                }
            }
        }

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private inline fun onMain(crossinline block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post { block() }
    }

    private companion object {
        const val READ_CHECK_MS = 10_000L
        const val FINISH_GRACE_MS = 20_000L

        /** SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED and ERROR_LANGUAGE_UNAVAILABLE (Android 12), by value. */
        const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
        const val ERROR_LANGUAGE_UNAVAILABLE = 13
    }
}

/**
 * Decodes the recording at [path] to 16 kHz mono 16-bit PCM and writes it to [out], on its own thread, telling [onProgress] how far it is
 * and [onEnd] whether it reached the end. [cancelled] stops it at the next buffer; a closed pipe stops it at once.
 */
private class Feeder(
    private val path: String,
    private val out: OutputStream,
    private val onProgress: (Float) -> Unit,
    private val onEnd: (Boolean) -> Unit
) : Thread("transcribe-file") {
    @Volatile var cancelled = false

    @Volatile var finished = false

    @Volatile var written = 0L
    private var at = 0.0

    /** Whether something has been taking the audio: the file is done, or more has gone than the pipe could hold unread. */
    fun readBy(): Boolean = finished || written >= READ_PROOF_BYTES

    override fun run() {
        val ok = runCatching { decode() }.getOrDefault(false)
        runCatching { out.close() }
        finished = true
        if (!cancelled) onEnd(ok)
    }

    private fun decode(): Boolean {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(path)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return false
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return false
            val codec = MediaCodec.createDecoderByType(mime)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                return pump(extractor, codec, format)
            } finally {
                runCatching { codec.stop() }
                codec.release()
            }
        } finally {
            extractor.release()
        }
    }

    private fun pump(extractor: MediaExtractor, codec: MediaCodec, format: MediaFormat): Boolean {
        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
        var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        while (!cancelled) {
            if (!inputDone) inputDone = queueInput(extractor, codec)
            val index = codec.dequeueOutputBuffer(info, TIMEOUT_US)
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                rate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                channels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else if (index >= 0) {
                codec.getOutputBuffer(index)?.let { write(it, info, channels.coerceAtLeast(1), rate) }
                if (durationUs > 0) onProgress((info.presentationTimeUs.toFloat() / durationUs).coerceIn(0f, 1f))
                codec.releaseOutputBuffer(index, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
            }
        }
        return false
    }

    private fun write(buffer: ByteBuffer, info: MediaCodec.BufferInfo, channels: Int, rate: Int) {
        if (info.size <= 0) return
        buffer.position(info.offset)
        buffer.limit(info.offset + info.size)
        val samples = buffer.order(ByteOrder.nativeOrder()).asShortBuffer()
        val pcm = ShortArray(samples.remaining()).also { samples.get(it) }
        val bytes = resample(pcm, channels, rate)
        out.write(bytes)
        written += bytes.size
    }

    /** Feeds the decoder one compressed sample; true once the file has none left. */
    private fun queueInput(extractor: MediaExtractor, codec: MediaCodec): Boolean {
        val index = codec.dequeueInputBuffer(TIMEOUT_US)
        if (index < 0) return false
        val buffer = codec.getInputBuffer(index) ?: return false
        val size = extractor.readSampleData(buffer, 0)
        return if (size < 0) {
            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            true
        } else {
            codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
            extractor.advance()
            false
        }
    }

    /** Mixes to mono and steps down to [RATE] by straight-line interpolation, carrying the position across buffers. */
    private fun resample(pcm: ShortArray, channels: Int, rate: Int): ByteArray {
        val frames = pcm.size / channels
        val mono = FloatArray(frames) { i -> (0 until channels).sumOf { pcm[i * channels + it].toInt() }.toFloat() / channels }
        val step = rate.toDouble() / RATE
        val outFrames = ShortArray(((frames - at) / step).toInt().coerceAtLeast(0) + 2)
        var count = 0
        while (at < frames - 1 && count < outFrames.size) {
            val i = at.toInt()
            val f = (at - i).toFloat()
            outFrames[count++] = (mono[i] * (1f - f) + mono[i + 1] * f).toInt().toShort()
            at += step
        }
        at = (at - frames).coerceAtLeast(0.0)
        val bytes = ByteBuffer.allocate(count * 2).order(ByteOrder.LITTLE_ENDIAN)
        bytes.asShortBuffer().put(outFrames, 0, count)
        return bytes.array()
    }

    companion object {
        const val RATE = 16_000
        const val TIMEOUT_US = 10_000L

        /** Well past what a pipe holds unread (64 KB), and about five seconds of audio. */
        const val READ_PROOF_BYTES = 160_000L
    }
}
