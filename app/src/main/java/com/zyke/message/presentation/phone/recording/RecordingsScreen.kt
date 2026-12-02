package com.zyke.message.presentation.phone.recording

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.R
import com.zyke.message.domain.phone.recording.CallRecording
import com.zyke.message.domain.phone.recording.PlaybackSpeeds
import com.zyke.message.domain.phone.recording.RecordingCopy
import com.zyke.message.domain.phone.recording.RecordingRules
import com.zyke.message.domain.phone.recording.RecordingSource
import com.zyke.message.presentation.common.SearchField
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.phone.recording.RecordingsContract.Effect
import com.zyke.message.presentation.phone.recording.RecordingsContract.Intent
import com.zyke.message.presentation.phone.recording.RecordingsContract.State
import com.zyke.message.presentation.suite.PebbleShape
import com.zyke.message.presentation.suite.SuiteActionChip
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteAvatar
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteExpand
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTopBar
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.rememberSuiteCollapse
import com.zyke.message.presentation.suite.rememberSuiteEntrance
import com.zyke.message.presentation.suite.suiteEnter
import com.zyke.message.presentation.suite.suiteTopInset
import com.zyke.message.presentation.theme.Spacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.launch

private val PlayButton = 56.dp
private val SeekHeight = 44.dp
private val BarWidth = 3.dp
private val BarGap = 2.dp
private const val SEED_BARS = 64
private const val MIN_BAR = 0.25f
private const val BAR_SPREAD = 0.75f
private const val BAR_MOD = 17

/** Hosts the Recordings screen: collects the state, shows Undo, and opens the system's "save a copy" picker when asked. */
@Composable
fun RecordingsRoute(viewModel: RecordingsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var exporting by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/mp4")) { uri ->
        exporting?.let { id -> if (uri != null) viewModel.onIntent(Intent.ExportTo(id, uri.toString())) }
        exporting = null
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                Effect.ShowUndo -> scope.launch {
                    val result = snackbar.showSnackbar(RecordingCopy.DELETED_SNACK, RecordingCopy.UNDO, duration = SnackbarDuration.Short)
                    if (result == SnackbarResult.ActionPerformed) viewModel.onIntent(Intent.UndoDelete)
                }
                is Effect.PickExportLocation -> {
                    exporting = effect.id
                    picker.launch(effect.suggestedName)
                }
            }
        }
    }
    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbar.showSnackbar(it)
            viewModel.onIntent(Intent.DismissNotice)
        }
    }
    RecordingsScreen(state, viewModel::onIntent, snackbar, onBack)
}

/** The Recordings screen, stateless: a large title, a search field, the list, and a playback bar that rises when one is opened. */
@Composable
fun RecordingsScreen(state: State, onIntent: (Intent) -> Unit, snackbar: SnackbarHostState,
    onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SuiteTheme.colors
    val list = rememberLazyListState()
    val gate = rememberSuiteEntrance()
    BackHandler(onBack = onBack)
    Box(modifier.fillMaxSize().background(colors.paper)) {
        LazyColumn(
            Modifier.fillMaxSize(), list,
            contentPadding = PaddingValues(
                top = suiteTopInset(), bottom = if (state.current != null) PlayerClearance else SuiteMetrics.contentBottom,
                start = SuiteMetrics.gutter, end = SuiteMetrics.gutter
            )
        ) {
            item(key = "search") {
                SearchField(
                    state.query, { onIntent(Intent.Query(it)) }, Modifier.padding(bottom = Spacing.md),
                    placeholder = "Search name, number or note", autoFocus = false
                )
            }
            item(key = "summary") {
                Text(summaryLine(state), Modifier.padding(bottom = Spacing.md), style = SuiteType.caption,
                    color = colors.muted, maxLines = 2)
            }
            if (state.loaded && state.shown.isEmpty()) {
                item(key = "empty") {
                    SuiteEmptyState(
                        if (state.query.isBlank()) RecordingCopy.EMPTY_TITLE else "Nothing matches",
                        if (state.query.isBlank()) RecordingCopy.EMPTY_BODY else "Try a name, a number or a word from a note",
                        SuiteArt.Calls
                    )
                }
            }
            items(state.shown, key = { it.id }) { recording ->
                val index = state.shown.indexOf(recording)
                Column(Modifier.suiteEnter(gate, index)) {
                    RecordingRow(recording, selected = state.playback.id == recording.id, onClick = { onIntent(Intent.Play(recording.id)) })
                    if (index < state.shown.lastIndex) SuiteLedger(inset = RowInset)
                }
            }
        }
        SuiteTopBar(RecordingCopy.TITLE_SCREEN, rememberSuiteCollapse(list), onBack = onBack)
        Box(Modifier.align(Alignment.BottomCenter)) {
            SuiteExpand(state.current != null) { state.current?.let { PlayerBar(state, it, onIntent) } }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = Spacing.lg))
        state.renaming?.let { id -> state.recordings.firstOrNull { it.id == id }?.let { RenameDialog(it, onIntent) } }
    }
}

private val RowInset = 60.dp
private val PlayerClearance = 280.dp

private fun summaryLine(state: State): String {
    val count = state.shown.size
    val noun = if (count == 1) "recording" else "recordings"
    val base = "$count $noun · ${RecordingRules.size(state.totalBytes)} · only on this phone"
    return if (state.demo) "$base · Demo data" else base
}

@Composable
private fun RecordingRow(recording: CallRecording, selected: Boolean, onClick: () -> Unit) {
    val colors = SuiteTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.tallRow).tappable(onClick,
            onClickLabel = "Play ${recording.displayTitle}", tick = true)
            .padding(vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically
    ) {
        SuiteAvatar(recording.name ?: recording.displayTitle.takeIf { recording.number.isNotBlank() }, size = 44.dp)
        Column(Modifier.weight(1f)) {
            Text(
                recording.displayTitle, style = SuiteType.title, color = if (selected) colors.accentInk else colors.ink, maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                listOf(
                    whenText(recording.startedAt), RecordingRules.length(recording.durationMs), RecordingRules.size(recording.sizeBytes)
                ).joinToString(" \u00B7 "),
                style = SuiteType.caption, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        SourceBadge(recording.source)
    }
}

/** "Both sides" or "Your side": which voices the file holds, so nobody expects the other person on a file that has only the microphone. */
@Composable
private fun SourceBadge(source: RecordingSource) {
    val colors = SuiteTheme.colors
    Text(
        source.label, Modifier.clip(CircleShape).background(colors.washStrong).padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        style = SuiteType.overline, color = colors.accentInk, maxLines = 1
    )
}

private fun whenText(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT))

/** The bar at the bottom: the title, a seek bar, the time, play or pause, the speed, and what can be done with the file. */
@Composable
private fun PlayerBar(state: State, recording: CallRecording, onIntent: (Intent) -> Unit) {
    val colors = SuiteTheme.colors
    val play = state.playback
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(colors.tray).navigationBarsPadding()
            .padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Column(Modifier.weight(1f)) {
                Text(recording.displayTitle, style = SuiteType.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(recording.source.detail, style = SuiteType.caption, color = colors.muted, maxLines = 2)
            }
            Text(
                PlaybackSpeeds.label(play.speed),
                Modifier.clip(CircleShape).background(colors.washStrong).tappable(
                    { onIntent(Intent.CycleSpeed) }, onClickLabel = "Change speed, now ${PlaybackSpeeds.label(play.speed)}", tick = true
                ).heightIn(min = SuiteMetrics.target).padding(horizontal = Spacing.lg, vertical = Spacing.md),
                style = SuiteType.label, color = colors.accentInk, maxLines = 1
            )
        }
        SeekBar(recording.id, play.fraction, play.durationMs, { onIntent(Intent.Seek(it)) })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(RecordingRules.length(play.positionMs), style = SuiteType.caption, color = colors.muted, modifier = Modifier.weight(1f))
            Box(
                Modifier.size(PlayButton).clip(PebbleShape).background(colors.accent)
                    .tappable({ onIntent(Intent.TogglePlay) }, onClickLabel = if (play.playing) "Pause" else "Play", tick = true),
                contentAlignment = Alignment.Center
            ) {
                SuiteIcon(
                    if (play.playing) R.drawable.ic_incall_pause_24 else R.drawable.ic_incall_play_24, tint = colors.onAccent
                )
            }
            Text(
                RecordingRules.length(play.durationMs), style = SuiteType.caption, color = colors.muted,
                modifier = Modifier.weight(1f), textAlign = TextAlign.End
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            SuiteActionChip("Rename", SuiteIcons.Edit, { onIntent(Intent.StartRename(recording.id)) },
                description = "Rename this recording")
            SuiteActionChip("Share", SuiteIcons.Share, { onIntent(Intent.Share(recording.id)) }, description = "Share this recording")
            SuiteActionChip("Save copy", SuiteIcons.Link, { onIntent(Intent.AskExport(recording.id)) },
                description = "Save a copy of this recording")
            SuiteActionChip("Delete", SuiteIcons.Delete, { onIntent(Intent.Delete(recording.id)) }, description = "Delete this recording")
        }
    }
}

/**
 * The seek bar: bars whose heights come from the recording's id (a picture, not the audio's loudness) in the accent up to the position and
 * the wash after it. A tap or a drag seeks; a screen reader gets a slider with the position in words.
 */
@Composable
private fun SeekBar(id: String, fraction: Float, durationMs: Long, onSeek: (Float) -> Unit) {
    val colors = SuiteTheme.colors
    val spoken = "Position ${RecordingRules.length((durationMs * fraction).toLong())} of ${RecordingRules.length(durationMs)}"
    Canvas(
        Modifier.fillMaxWidth().height(SeekHeight)
            .pointerInput(Unit) { detectTapGestures { onSeek((it.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> onSeek((change.position.x / size.width).coerceIn(0f, 1f)) } }
            .semantics {
                contentDescription = spoken
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                setProgress { value -> onSeek(value.coerceIn(0f, 1f)); true }
            }
    ) {
        val bar = BarWidth.toPx()
        val gap = BarGap.toPx()
        val count = (size.width / (bar + gap)).toInt().coerceAtLeast(1)
        for (i in 0 until count) {
            val seed = ((id.hashCode() + i * BAR_MOD) and SEED_BARS.dec()) / SEED_BARS.toFloat()
            val high = size.height * (MIN_BAR + BAR_SPREAD * seed)
            val x = i * (bar + gap)
            val played = i.toFloat() / count < fraction
            drawRoundRect(
                if (played) colors.accent else colors.washStrong, Offset(x, (size.height - high) / 2f),
                    Size(bar, high), CornerRadius(bar / 2f)
            )
        }
    }
}

@Composable
private fun RenameDialog(recording: CallRecording, onIntent: (Intent) -> Unit) {
    var text by remember(recording.id) { mutableStateOf(recording.title) }
    AlertDialog(
        onDismissRequest = { onIntent(Intent.CancelRename) },
        title = { Text("Rename recording") },
        text = {
            OutlinedTextField(text, { text = it.take(MAX_TITLE) }, singleLine = true, placeholder = { Text(recording.displayTitle) })
        },
        confirmButton = { TextButton({ onIntent(Intent.Rename(recording.id, text)) }) { Text("Save") } },
        dismissButton = { TextButton({ onIntent(Intent.CancelRename) }) { Text("Cancel") } }
    )
}

private const val MAX_TITLE = 80
