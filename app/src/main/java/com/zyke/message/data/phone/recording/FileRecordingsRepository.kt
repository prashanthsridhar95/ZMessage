package com.zyke.message.data.phone.recording

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.zyke.message.domain.phone.recording.CallRecording
import com.zyke.message.domain.phone.recording.RecordingRetention
import com.zyke.message.domain.phone.recording.RecordingRules
import com.zyke.message.domain.phone.recording.RecordingSource
import com.zyke.message.domain.phone.recording.RecordingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * The saved recordings, read from [RecordingStorage]. The list is read once, off the main thread, when the first collector arrives and is
 * kept in memory after that; every change writes the small metadata file first. Sharing copies the audio into the cache folder the file provider
 * exposes (`shared_recordings`), so the private folder itself is never exposed. Nothing is logged but counts, and nothing is sent anywhere.
 */
@Suppress("TooManyFunctions")
class FileRecordingsRepository(
    context: Context,
    private val storage: RecordingStorage,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : RecordingsRepository {
    private val app: Context = context.applicationContext ?: context
    private val items = MutableStateFlow<List<CallRecording>>(emptyList())
    private val lock = Any()
    private var loaded = false

    override fun observe(): Flow<List<CallRecording>> = items.onStart { load() }

    private suspend fun load() = withContext(io) {
        synchronized(lock) {
            if (loaded) return@synchronized
            loaded = true
            items.value = storage.ids().mapNotNull { read(it) }.sortedByDescending { it.startedAt }
        }
    }

    private fun read(id: String): CallRecording? {
        val audio = storage.audio(id).takeIf { it.exists() } ?: return null
        return runCatching {
            val json = JSONObject(storage.meta(id).readText())
            CallRecording(
                id = id, number = json.optString(K_NUMBER), name = json.optString(K_NAME).ifBlank { null },
                startedAt = json.optLong(K_STARTED), durationMs = json.optLong(K_DURATION).coerceAtLeast(0L), sizeBytes = audio.length(),
                source = runCatching { RecordingSource.valueOf(json.optString(K_SOURCE)) }.getOrDefault(RecordingSource.YOUR_SIDE),
                title = json.optString(K_TITLE), note = json.optString(K_NOTE)
            )
        }.getOrNull()
    }

    private fun write(r: CallRecording) {
        val json = JSONObject().put(K_NUMBER, r.number).put(K_NAME, r.name ?: "").put(K_STARTED, r.startedAt)
            .put(K_DURATION, r.durationMs).put(K_SOURCE, r.source.name).put(K_TITLE, r.title).put(K_NOTE, r.note)
        storage.meta(r.id).writeText(json.toString())
    }

    override suspend fun add(recording: CallRecording) = withContext(io) {
        load()
        write(recording)
        items.update { list -> (list.filter { it.id != recording.id } + recording).sortedByDescending { it.startedAt } }
    }

    override suspend fun rename(id: String, title: String): Boolean = change(id) { it.copy(title = title.trim().take(MAX_TEXT)) }

    override suspend fun setNote(id: String, note: String): Boolean = change(id) { it.copy(note = note.trim().take(MAX_NOTE)) }

    private suspend fun change(id: String, transform: (CallRecording) -> CallRecording): Boolean = withContext(io) {
        load()
        val current = items.value.firstOrNull { it.id == id } ?: return@withContext false
        val next = transform(current)
        runCatching { write(next) }.onFailure { return@withContext false }
        items.update { list -> list.map { if (it.id == id) next else it } }
        true
    }

    override suspend fun delete(ids: List<String>): Int = withContext(io) {
        load()
        val gone = items.value.filter { it.id in ids }.map { it.id }
        gone.forEach { storage.remove(it) }
        items.update { list -> list.filter { it.id !in gone } }
        gone.size
    }

    override suspend fun transcript(id: String): String? = withContext(io) {
        runCatching { storage.transcript(id).takeIf { it.exists() }?.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    override suspend fun saveTranscript(id: String, text: String): Boolean = withContext(io) {
        storage.audio(id).exists() && runCatching { storage.transcript(id).writeText(text.take(MAX_TRANSCRIPT)) }.isSuccess
    }

    override suspend fun applyRetention(retention: RecordingRetention, now: Long): Int {
        load()
        val old = items.value.filter { RecordingRules.expired(it, retention, now) }.map { it.id }
        return if (old.isEmpty()) 0 else delete(old)
    }

    override fun audioPath(id: String): String? = storage.audio(id).takeIf { it.exists() }?.absolutePath

    override suspend fun share(id: String): Boolean = withContext(io) {
        val source = storage.audio(id).takeIf { it.exists() } ?: return@withContext false
        val recording = items.value.firstOrNull { it.id == id }
        runCatching {
            val out = File(app.cacheDir, SHARED_DIR).apply { mkdirs() }
            out.listFiles()?.forEach { it.delete() }
            val copy = File(out, "$id.${RecordingStorage.AUDIO_EXTENSION}")
            source.copyTo(copy, overwrite = true)
            val uri = FileProvider.getUriForFile(app, app.packageName + AUTHORITY_SUFFIX, copy)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = MIME_AUDIO
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, recording?.displayTitle ?: "Call recording")
                clipData = ClipData.newRawUri(copy.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            app.startActivity(Intent.createChooser(send, "Share recording").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
    }

    override suspend fun exportTo(id: String, destination: String): Boolean = withContext(io) {
        val source = storage.audio(id).takeIf { it.exists() } ?: return@withContext false
        runCatching {
            app.contentResolver.openOutputStream(Uri.parse(destination))?.use { out -> source.inputStream().use { it.copyTo(out) } } != null
        }.getOrDefault(false)
    }

    private companion object {
        const val K_NUMBER = "number"
        const val K_NAME = "name"
        const val K_STARTED = "startedAt"
        const val K_DURATION = "durationMs"
        const val K_SOURCE = "source"
        const val K_TITLE = "title"
        const val K_NOTE = "note"
        const val MAX_TEXT = 80
        const val MAX_NOTE = 1000
        const val MAX_TRANSCRIPT = 200_000
        const val SHARED_DIR = "shared_recordings"
        const val AUTHORITY_SUFFIX = ".fileprovider"
        const val MIME_AUDIO = "audio/mp4"
    }
}
