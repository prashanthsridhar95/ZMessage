package com.zyke.message.data.phone.recording

import android.content.Context
import java.io.File

/**
 * Where recordings live: `filesDir/recordings`, in the app's private storage (never external, never the cache, never in a backup: the backup
 * rules take one file only, and name this folder as excluded as well). A recording is `<id>.m4a` (AAC in MPEG-4) and `<id>.json` beside it
 * with the facts the list shows, and `<id>.txt` with its words once it has been transcribed. "Delete all my data" deletes the whole files folder, this one with it.
 */
class RecordingStorage(context: Context) {
    private val app: Context = context.applicationContext ?: context

    /** The recordings folder, made when first asked. */
    val dir: File get() = File(app.filesDir, DIR).apply { mkdirs() }

    fun audio(id: String): File = File(dir, "$id.$AUDIO_EXTENSION")
    fun meta(id: String): File = File(dir, "$id.$META_EXTENSION")
    fun transcript(id: String): File = File(dir, "$id.$TRANSCRIPT_EXTENSION")

    /** A fresh id: the start time and a counter, so two recordings never share a name. */
    fun newId(startedAt: Long): String {
        var n = 0
        while (audio("rec-$startedAt-$n").exists()) n += 1
        return "rec-$startedAt-$n"
    }

    /** Every id that has a metadata file. */
    fun ids(): List<String> = dir.listFiles { f -> f.extension == META_EXTENSION }.orEmpty().map { it.nameWithoutExtension }

    /** Deletes everything of recording [id]. */
    fun remove(id: String) {
        audio(id).delete()
        meta(id).delete()
        transcript(id).delete()
    }

    companion object {
        const val DIR = "recordings"
        const val AUDIO_EXTENSION = "m4a"
        const val META_EXTENSION = "json"
        const val TRANSCRIPT_EXTENSION = "txt"
    }
}
