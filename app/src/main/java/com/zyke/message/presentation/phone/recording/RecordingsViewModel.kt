package com.zyke.message.presentation.phone.recording

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.phone.recording.RecordingCoordinator
import com.zyke.message.domain.phone.recording.RecordingPlayer
import com.zyke.message.domain.phone.recording.RecordingsRepository
import com.zyke.message.domain.phone.recording.PlaybackSpeeds
import com.zyke.message.domain.phone.recording.RecordingRules
import com.zyke.message.presentation.mvi.MviViewModel
import com.zyke.message.presentation.phone.recording.RecordingsContract.Effect
import com.zyke.message.presentation.phone.recording.RecordingsContract.Intent
import com.zyke.message.presentation.phone.recording.RecordingsContract.State
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The Recordings screen's model. It lists [recordings] (newest first, optionally only one number's), plays one at a time through [player], and
 * deletes with Undo: a deleted recording disappears at once but its file is removed only after [undoMs] (or when the screen is left), so Undo
 * brings it back whole. The retention sweep runs once when the screen opens. Nothing here logs a number, a name or a title.
 */
class RecordingsViewModel(
    private val recordings: RecordingsRepository,
    private val coordinator: RecordingCoordinator,
    private val player: RecordingPlayer,
    number: String?,
    demo: Boolean,
    private val undoMs: Long = UNDO_MS
) : MviViewModel<State, Intent, Effect>(State(number = number, demo = demo)) {
    private var commit: Job? = null

    init {
        viewModelScope.launch {
            runCatching { coordinator.sweep() }
            recordings.observe().collect { all ->
                val key = currentState().number?.let(RecordingRules::key)
                val only = if (key == null) all else all.filter { RecordingRules.key(it.number) == key }
                reduce { copy(recordings = only, loaded = true) }
            }
        }
        viewModelScope.launch { player.state.collect { value -> reduce { copy(playback = value) } } }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.Query -> reduce { copy(query = intent.text.take(MAX_QUERY)) }
            is Intent.Play -> play(intent.id)
            Intent.TogglePlay -> if (currentState().playback.playing) player.pause() else player.resume()
            is Intent.Seek -> player.seekTo(intent.fraction)
            Intent.CycleSpeed -> player.setSpeed(PlaybackSpeeds.next(currentState().playback.speed))
            Intent.ClosePlayer -> {
                player.pause()
                reduce { copy(playback = playback.copy(id = null)) }
            }
            is Intent.Share -> viewModelScope.launch { if (!recordings.share(intent.id)) reduce { copy(notice = NOT_SHARED) } }
            is Intent.AskExport -> recordingOf(intent.id)?.let { emitEffect(Effect.PickExportLocation(it.id, "${it.id}.m4a")) }
            is Intent.ExportTo -> export(intent)
            is Intent.Delete -> delete(intent.id)
            Intent.UndoDelete -> undo()
            is Intent.StartRename -> reduce { copy(renaming = intent.id) }
            Intent.CancelRename -> reduce { copy(renaming = null) }
            is Intent.Rename -> viewModelScope.launch {
                recordings.rename(intent.id, intent.title)
                reduce { copy(renaming = null) }
            }
            is Intent.SetNote -> viewModelScope.launch { recordings.setNote(intent.id, intent.note) }
            Intent.DismissNotice -> reduce { copy(notice = null) }
        }
    }

    private fun recordingOf(id: String) = currentState().recordings.firstOrNull { it.id == id }

    private fun play(id: String) {
        val path = recordings.audioPath(id)
        if (path == null) {
            reduce { copy(notice = if (currentState().demo) DEMO_NOTE else MISSING) }
            return
        }
        if (currentState().playback.id == id) player.resume() else player.play(id, path)
    }

    private fun export(intent: Intent.ExportTo) {
        viewModelScope.launch {
            val ok = recordings.exportTo(intent.id, intent.destination)
            reduce { copy(notice = if (ok) SAVED_COPY else NOT_SHARED) }
        }
    }

    private fun delete(id: String) {
        if (currentState().playback.id == id) player.pause()
        reduce { copy(pendingDelete = pendingDelete + id, playback = if (playback.id == id) playback.copy(id = null) else playback) }
        emitEffect(Effect.ShowUndo)
        commit?.cancel()
        commit = viewModelScope.launch {
            delay(undoMs)
            commitDeletes()
        }
    }

    private fun undo() {
        commit?.cancel()
        reduce { copy(pendingDelete = emptySet()) }
    }

    private suspend fun commitDeletes() {
        val ids = currentState().pendingDelete.toList()
        if (ids.isEmpty()) return
        recordings.delete(ids)
        reduce { copy(pendingDelete = pendingDelete - ids.toSet()) }
    }

    override fun onCleared() {
        player.release()
        val ids = currentState().pendingDelete.toList()
        if (ids.isNotEmpty()) CoroutineScope(SupervisorJob() + Dispatchers.IO).launch(NonCancellable) { recordings.delete(ids) }
        super.onCleared()
    }

    class Factory(
        private val recordings: RecordingsRepository,
        private val coordinator: RecordingCoordinator,
        private val player: RecordingPlayer,
        private val number: String?,
        private val demo: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
            RecordingsViewModel(recordings, coordinator, player, number, demo) as T
    }

    private companion object {
        const val UNDO_MS = 5_000L
        const val MAX_QUERY = 60
        const val NOT_SHARED = "That did not work. Try again."
        const val SAVED_COPY = "Copy saved"
        const val MISSING = "The audio file is missing."
        const val DEMO_NOTE = "Demo recording: there is no audio to play."
    }
}
