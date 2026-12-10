package com.zyke.message.presentation.phone.recording

import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.R
import com.zyke.message.domain.demo.AppDemo
import com.zyke.message.domain.phone.recording.AppRecording
import com.zyke.message.domain.phone.recording.AppRecordingPlayers
import com.zyke.message.domain.phone.recording.AppRecordingTranscriber
import com.zyke.message.domain.phone.recording.CallRecording
import com.zyke.message.domain.phone.recording.FileTranscribeStatus
import com.zyke.message.domain.phone.recording.FileTranscript
import com.zyke.message.domain.phone.recording.PlaybackState
import com.zyke.message.domain.phone.recording.RecordingPlayer
import com.zyke.message.domain.phone.recording.RecordingRules
import com.zyke.message.domain.phone.recording.RecordingTranscriber
import com.zyke.message.domain.phone.recording.RecordingsRepository
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.mvi.MviViewModel
import com.zyke.message.presentation.phone.recording.HistoryRecordingContract.Effect
import com.zyke.message.presentation.phone.recording.HistoryRecordingContract.Intent
import com.zyke.message.presentation.phone.recording.HistoryRecordingContract.State
import com.zyke.message.presentation.suite.PebbleShape
import com.zyke.message.presentation.suite.SuiteActionChip
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing
import kotlinx.coroutines.launch

/** A recorded call in History: play it where it is, and write down what it says (docs/SUITE.md, "Call recording"). */
object HistoryRecordingContract {
    data class State(
        val recordings: List<CallRecording> = emptyList(),
        val playback: PlaybackState = PlaybackState(),
        val working: FileTranscript = FileTranscript(),
        /** Saved words by recording id, read when a row opens. */
        val transcripts: Map<String, String> = emptyMap(),
        val canTranscribe: Boolean = false,
        val notice: Pair<String, String>? = null
    )

    sealed interface Intent {
        data class Open(val id: String) : Intent
        data class Play(val id: String) : Intent
        data class Seek(val fraction: Float) : Intent
        data class Transcribe(val id: String) : Intent
        data object StopTranscribing : Intent
    }

    sealed interface Effect
}

/**
 * The recordings for History's rows. It reads the recordings once for the whole list (a row asks [RecordingLinks] which one is its call's),
 * owns one player, and runs the recording transcriber; finished words are saved beside the recording so the next look needs no second
 * pass. Leaving the Phone app stops playing and transcribing. Nothing is logged here.
 */
class HistoryRecordingViewModel(
    private val recordings: RecordingsRepository,
    private val player: RecordingPlayer,
    private val transcriber: RecordingTranscriber,
    private val demo: Boolean
) : MviViewModel<State, Intent, Effect>(State()) {
    init {
        reduce { copy(canTranscribe = transcriber.supported()) }
        viewModelScope.launch { recordings.observe().collect { all -> reduce { copy(recordings = all) } } }
        viewModelScope.launch { player.state.collect { value -> reduce { copy(playback = value) } } }
        viewModelScope.launch { transcriber.transcript.collect { value -> worked(value) } }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.Open -> load(intent.id)
            is Intent.Play -> play(intent.id)
            is Intent.Seek -> player.seekTo(intent.fraction)
            is Intent.Transcribe -> transcribe(intent.id)
            Intent.StopTranscribing -> transcriber.stop()
        }
    }

    private fun load(id: String) {
        if (id in currentState().transcripts) return
        viewModelScope.launch {
            val saved = recordings.transcript(id) ?: return@launch
            reduce { copy(transcripts = transcripts + (id to saved)) }
        }
    }

    private fun play(id: String) {
        val playback = currentState().playback
        when {
            playback.id == id && playback.playing -> player.pause()
            playback.id == id -> player.resume()
            else -> {
                val path = recordings.audioPath(id)
                if (path == null) reduce { copy(notice = id to if (demo) DEMO_NOTE else MISSING) } else player.play(id, path)
            }
        }
    }

    private fun transcribe(id: String) {
        val path = recordings.audioPath(id) ?: if (demo) "" else null
        if (path == null) {
            reduce { copy(notice = id to MISSING) }
            return
        }
        reduce { copy(notice = null) }
        transcriber.start(id, path)
    }

    private fun worked(value: FileTranscript) {
        reduce { copy(working = value) }
        val id = value.id ?: return
        if (value.status != FileTranscribeStatus.DONE || value.lines.isEmpty() || currentState().transcripts[id] == value.text) return
        reduce { copy(transcripts = transcripts + (id to value.text)) }
        if (!demo) viewModelScope.launch { recordings.saveTranscript(id, value.text) }
    }

    override fun onCleared() {
        player.release()
        transcriber.stop()
        super.onCleared()
    }

    class Factory(
        private val recordings: RecordingsRepository,
        private val player: RecordingPlayer,
        private val transcriber: RecordingTranscriber,
        private val demo: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
            HistoryRecordingViewModel(recordings, player, transcriber, demo) as T
    }

    private companion object {
        const val MISSING = "The audio file is missing."
        const val DEMO_NOTE = "Demo recording: no audio."
    }
}

/** History's recordings model, in the activity's store (like the recording settings), or null outside an activity. */
@Composable
fun rememberHistoryRecordings(): HistoryRecordingViewModel? {
    val activity = generateSequence(LocalContext.current) { (it as? ContextWrapper)?.baseContext }
        .filterIsInstance<ComponentActivity>().firstOrNull() ?: return null
    return remember(activity) {
        ViewModelProvider(
            activity,
            HistoryRecordingViewModel.Factory(
                AppRecording.recordings, AppRecordingPlayers.create(), AppRecordingTranscriber.transcriber, AppDemo.active
            )
        )[HistoryRecordingViewModel::class.java]
    }
}

/**
 * The recording of a call, inside its open History row: play or pause and a seek bar, the length and which voices it holds, and the call's
 * words (Transcribe, worked out on the phone from the file, then kept with the recording), with a way to every recording of the number.
 */
@Composable
fun HistoryRecordingStrip(recording: CallRecording, state: State, onIntent: (Intent) -> Unit, onAll: () -> Unit) {
    val colors = SuiteTheme.colors
    LaunchedEffect(recording.id) { onIntent(Intent.Open(recording.id)) }
    var shown by rememberSaveable(recording.id) { mutableStateOf(false) }
    val playback = state.playback.takeIf { it.id == recording.id }
    val saved = state.transcripts[recording.id]
    val working = state.working.takeIf { it.id == recording.id }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.md).padding(bottom = Spacing.md).clip(StripShape)
            .background(colors.washStrong.copy(alpha = WASH_ALPHA)).padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            val playing = playback?.playing == true
            Box(
                Modifier.size(PlayButton).clip(PebbleShape).background(colors.accent)
                    .tappable({ onIntent(Intent.Play(recording.id)) }, onClickLabel = if (playing) "Pause recording" else "Play recording"),
                contentAlignment = Alignment.Center
            ) {
                SuiteIcon(if (playing) R.drawable.ic_incall_pause_24 else R.drawable.ic_incall_play_24, tint = colors.onAccent)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                val at = playback?.positionMs?.takeIf { it > 0 }?.let { RecordingRules.length(it) + " / " } ?: ""
                Text(
                    "Recorded · $at${RecordingRules.length(recording.durationMs)} · ${recording.source.label}",
                    style = SuiteType.caption, color = colors.ink, maxLines = 1
                )
                SeekBar(recording.id, playback?.fraction ?: 0f, recording.durationMs) { fraction ->
                    if (playback == null) onIntent(Intent.Play(recording.id)) else onIntent(Intent.Seek(fraction))
                }
            }
        }
        state.notice?.takeIf { it.first == recording.id }?.let { Text(it.second, style = SuiteType.caption, color = colors.muted) }
        TranscriptPart(recording, state, working, saved, shown, onIntent) { shown = it }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            TranscriptButton(recording, state, working, saved, shown, onIntent) { shown = it }
            SuiteActionChip("All recordings", SuiteIcons.Recents, onAll, description = "All recordings of this number")
        }
    }
}

@Composable
private fun TranscriptButton(
    recording: CallRecording,
    state: State,
    working: FileTranscript?,
    saved: String?,
    shown: Boolean,
    onIntent: (Intent) -> Unit,
    onShown: (Boolean) -> Unit
) {
    when {
        working?.working == true ->
            SuiteActionChip("Stop", R.drawable.baseline_close_24, { onIntent(Intent.StopTranscribing) }, description = "Stop transcribing")
        saved != null -> SuiteActionChip(
            if (shown) "Hide words" else "Show words", R.drawable.ic_incall_transcribe_24, { onShown(!shown) },
            description = if (shown) "Hide the transcript" else "Show the transcript"
        )
        state.canTranscribe -> SuiteActionChip(
            "Transcribe", R.drawable.ic_incall_transcribe_24, {
                onShown(true)
                onIntent(Intent.Transcribe(recording.id))
            }, description = "Write down what this recording says"
        )
    }
}

@Composable
private fun TranscriptPart(
    recording: CallRecording,
    state: State,
    working: FileTranscript?,
    saved: String?,
    shown: Boolean,
    onIntent: (Intent) -> Unit,
    onShown: (Boolean) -> Unit
) {
    val colors = SuiteTheme.colors
    if (!state.canTranscribe && saved == null) {
        Text(FileTranscribeStatus.UNSUPPORTED.message.orEmpty(), style = SuiteType.caption, color = colors.muted, maxLines = 3)
        return
    }
    val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    when {
        working?.working == true -> {
            val percent = (working.progress * PERCENT).toInt()
            Text("Transcribing on this phone… $percent%", live, style = SuiteType.caption, color = colors.muted)
            (working.lines + listOfNotNull(working.partial.takeIf { it.isNotBlank() })).takeLast(LIVE_LINES)
                .forEach { Text(it, style = SuiteType.body, maxLines = 3) }
        }
        working?.status?.message != null -> {
            Text(working.status.message.orEmpty(), live, style = SuiteType.caption, color = colors.muted, maxLines = 3)
            if (working.status != FileTranscribeStatus.MISSING) {
                Text(
                    "Try again",
                    Modifier.clip(CircleShape).tappable({ onIntent(Intent.Transcribe(recording.id)) }, onClickLabel = "Transcribe again")
                        .padding(vertical = Spacing.xs),
                    style = SuiteType.label, color = colors.accentInk
                )
            }
        }
        working?.status == FileTranscribeStatus.DONE && working.lines.isEmpty() && saved == null ->
            Text("No words were made out in this recording.", live, style = SuiteType.caption, color = colors.muted)
        saved != null && shown -> {
            Text(saved, style = SuiteType.body, color = colors.ink)
            Text("Written on this phone from the recording; deleted with it.", style = SuiteType.caption, color = colors.muted)
        }
        saved != null -> Text(
            saved.lineSequence().first(), Modifier.tappable({ onShown(true) }, onClickLabel = "Show the transcript"),
            style = SuiteType.body, color = colors.muted, maxLines = 1
        )
    }
}

private val StripShape = RoundedCornerShape(16.dp)
private val PlayButton = 44.dp
private const val WASH_ALPHA = 0.6f
private const val PERCENT = 100
private const val LIVE_LINES = 4
