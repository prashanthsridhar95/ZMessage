package com.zyke.message.presentation.phone.recording

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent as AndroidIntent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.R
import com.zyke.message.domain.phone.recording.AppRecording
import com.zyke.message.domain.phone.recording.AutoRecordMode
import com.zyke.message.domain.phone.recording.RecordingCopy
import com.zyke.message.domain.phone.recording.RecordingRetention
import com.zyke.message.domain.phone.recording.RecordingRules
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.common.toggleRow
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.phone.recording.RecordingSettingsContract.Intent
import com.zyke.message.presentation.phone.recording.RecordingSettingsContract.State
import com.zyke.message.presentation.suite.SuiteAction
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionPair
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

private const val DISABLED_ALPHA = 0.4f

/**
 * The page's body for Settings (Zyke suite, Call recording): its view model needs only the recording ports the Application installed, so it is
 * made here, in the activity's store, and no container is involved.
 */
@Composable
fun RecordingSettingsContent() {
    val activity = generateSequence(LocalContext.current) { (it as? ContextWrapper)?.baseContext }
        .filterIsInstance<ComponentActivity>().firstOrNull()
    if (activity == null) return
    val viewModel = remember(activity) {
        ViewModelProvider(
            activity,
            RecordingSettingsViewModel.Factory(
                AppRecording.settings, AppRecording.recordings, AppRecording.access, AppRecording.coordinator,
                com.zyke.message.domain.demo.AppDemo.active
            )
        )[RecordingSettingsViewModel::class.java]
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onIntent(Intent.Refresh) }
    val ask = rememberMicrophoneRequest { viewModel.onIntent(Intent.MicrophoneAnswered(it)) }
    RecordingSettingsPage(state, viewModel::onIntent, ask)
}

/** Stateless: [state] in, [onIntent] out; [onAllowMicrophone] opens Android's own microphone dialog. */
@Composable
fun RecordingSettingsPage(state: State, onIntent: (Intent) -> Unit, onAllowMicrophone: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SuiteTheme.colors
    val context = LocalContext.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SuiteMetrics.blockGap)) {
        SuiteTray(title = RecordingCopy.EXPLAINER_TITLE) {
            Column(Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.md), Arrangement.spacedBy(Spacing.sm)) {
                Text(RecordingCopy.EXPLAINER, style = SuiteType.title)
                Text(RecordingCopy.PRIVACY, style = SuiteType.caption, color = colors.muted)
                if (state.consented) {
                    SuiteActionButton("Withdraw", { onIntent(Intent.Withdraw) },
                        Modifier.fillMaxWidth(), style = SuiteActionStyle.Quiet)
                } else {
                    SuiteActionButton(RecordingCopy.AGREE, { onIntent(Intent.Agree) }, Modifier.fillMaxWidth())
                }
            }
        }
        SuiteTray(title = "Record automatically") {
            Column(Modifier.alpha(if (state.consented) 1f else DISABLED_ALPHA)) {
                AutoRecordMode.entries.forEachIndexed { index, mode ->
                    ChoiceRow(mode.label, mode.hint, state.settings.autoMode == mode, state.consented) { onIntent(Intent.SetAuto(mode)) }
                    if (index < AutoRecordMode.entries.lastIndex) SuiteLedger(inset = Spacing.xl)
                }
            }
            if (!state.consented) {
                Text("Allow recording above first.", Modifier.padding(Spacing.xl),
                    style = SuiteType.caption, color = colors.muted)
            }
        }
        if (state.settings.autoMode == AutoRecordMode.SELECTED || state.settings.selected.isNotEmpty()) {
            SuiteTray(title = "Selected numbers") {
                if (state.settings.selected.isEmpty()) {
                    Text(
                        "None yet. After a call, tap \"${RecordingCopy.ALWAYS_RECORD}\" on its summary.", Modifier.padding(Spacing.xl),
                        style = SuiteType.body, color = colors.muted
                    )
                }
                state.settings.selected.sorted().forEach { key ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.tallRow).padding(horizontal = Spacing.xl),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("•••• ${key.takeLast(MASK_DIGITS)}", Modifier.weight(1f), style = SuiteType.title)
                        SuiteActionButton("Remove", { onIntent(Intent.RemoveSelected(key)) }, style = SuiteActionStyle.Quiet)
                    }
                }
            }
        }
        SuiteTray(title = "Both sides") {
            BothSidesRow(state.settings.bothSides) { onIntent(Intent.SetBothSides(it)) }
        }
        SuiteTray(title = "Microphone") {
            Column(Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.md), Arrangement.spacedBy(Spacing.md)) {
                Text(
                    if (state.micGranted) "Allowed. Only used when you record." else RecordingCopy.PERMISSION_BODY,
                    style = SuiteType.body
                )
                if (!state.micGranted && state.consented) {
                    SuiteActionButton(RecordingCopy.PERMISSION_TITLE, onAllowMicrophone,
                        Modifier.fillMaxWidth(), style = SuiteActionStyle.Secondary)
                }
            }
        }
        SuiteTray(title = "Keep recordings") {
            RecordingRetention.entries.forEachIndexed { index, option ->
                ChoiceRow(option.label, null, state.settings.retention == option, true) { onIntent(Intent.SetRetention(option)) }
                if (index < RecordingRetention.entries.lastIndex) SuiteLedger(inset = Spacing.xl)
            }
        }
        SuiteTray(title = "Your recordings") {
            Column(Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.md), Arrangement.spacedBy(Spacing.md)) {
                val noun = if (state.count == 1) "recording" else "recordings"
                Text("${state.count} $noun · ${RecordingRules.size(state.bytes)}", style = SuiteType.title)
                Text("On this phone only, not backed up.",
                    style = SuiteType.caption, color = colors.muted)
                if (state.demo) Text(RecordingCopy.DEMO_NOTE, style = SuiteType.caption, color = colors.muted)
                SuiteActionPair(
                    SuiteAction("Open recordings", { openRecordings(context) }),
                    SuiteAction(RecordingCopy.DELETE_ALL, { onIntent(Intent.AskDeleteAll) }, enabled = state.count > 0)
                )
            }
        }
    }
    if (state.confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { onIntent(Intent.CancelDeleteAll) },
            title = { Text(RecordingCopy.DELETE_ALL) },
            text = { Text("Delete all ${state.count} recordings? This cannot be undone.") },
            confirmButton = { TextButton({ onIntent(Intent.ConfirmDeleteAll) }) { Text("Delete") } },
            dismissButton = { TextButton({ onIntent(Intent.CancelDeleteAll) }) { Text("Cancel") } }
        )
    }
}

private const val MASK_DIGITS = 5

/** "Record both sides (uses the speaker)": the one way the other person's voice reaches a recording on most phones. */
@Composable
private fun BothSidesRow(on: Boolean, onChange: (Boolean) -> Unit) {
    val haptics = rememberHaptics()
    Row(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.tallRow).toggleRow(on, Role.Switch) { haptics.tick(); onChange(it) }
            .padding(horizontal = Spacing.xl, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        Column(Modifier.weight(1f)) {
            Text(RecordingCopy.BOTH_SIDES_TITLE, style = SuiteType.title)
            Text(RecordingCopy.BOTH_SIDES_HINT, style = SuiteType.caption, color = SuiteTheme.colors.muted)
        }
        Switch(checked = on, onCheckedChange = null)
    }
}

private fun openRecordings(context: Context) {
    runCatching { context.startActivity(RecordingsActivity.intent(context).addFlags(AndroidIntent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
private fun ChoiceRow(label: String, hint: String?, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = SuiteTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.tallRow)
            .tappable(onClick, enabled = enabled, role = Role.RadioButton, onClickLabel = label, tick = true)
            .padding(horizontal = Spacing.xl, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = SuiteType.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (hint != null) Text(hint, style = SuiteType.caption, color = colors.muted, maxLines = 2)
        }
        if (selected) SuiteIcon(R.drawable.baseline_check_24, tint = colors.accentInk)
    }
}
