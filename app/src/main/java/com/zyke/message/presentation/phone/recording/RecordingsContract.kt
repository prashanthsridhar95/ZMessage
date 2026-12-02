package com.zyke.message.presentation.phone.recording

import com.zyke.message.domain.phone.recording.CallRecording
import com.zyke.message.domain.phone.recording.PlaybackState
import com.zyke.message.domain.phone.recording.RecordingRules

/** The Recordings screen: the list, search, the playback bar and the actions on one recording (rename, note, share, save a copy, delete with Undo). */
object RecordingsContract {
    data class State(
        val recordings: List<CallRecording> = emptyList(),
        val loaded: Boolean = false,
        val query: String = "",
        /** Only the recordings of this number (the History screen's per-number view), or null for all. */
        val number: String? = null,
        /** Deleted on screen, still kept until the Undo time has passed. */
        val pendingDelete: Set<String> = emptySet(),
        val playback: PlaybackState = PlaybackState(),
        val renaming: String? = null,
        val demo: Boolean = false,
        val notice: String? = null
    ) {
        val shown: List<CallRecording>
            get() = RecordingRules.search(recordings.filter { it.id !in pendingDelete }, query)

        val totalBytes: Long get() = RecordingRules.totalBytes(recordings.filter { it.id !in pendingDelete })

        /** The recording that is loaded in the playback bar, if it is still in the list. */
        val current: CallRecording? get() = playback.id?.let { id -> shown.firstOrNull { it.id == id } }
    }

    sealed interface Intent {
        data class Query(val text: String) : Intent
        data class Play(val id: String) : Intent
        data object TogglePlay : Intent
        data class Seek(val fraction: Float) : Intent
        data object CycleSpeed : Intent
        data object ClosePlayer : Intent
        data class Share(val id: String) : Intent

        /** The person chose where to save a copy (a document address from the system's file picker). */
        data class ExportTo(val id: String, val destination: String) : Intent
        data class AskExport(val id: String) : Intent
        data class Delete(val id: String) : Intent
        data object UndoDelete : Intent
        data class StartRename(val id: String) : Intent
        data object CancelRename : Intent
        data class Rename(val id: String, val title: String) : Intent
        data class SetNote(val id: String, val note: String) : Intent
        data object DismissNotice : Intent
    }

    sealed interface Effect {
        /** Show "Recording deleted" with Undo. */
        data object ShowUndo : Effect
        data class PickExportLocation(val id: String, val suggestedName: String) : Effect
    }
}
