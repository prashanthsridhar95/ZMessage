package com.zyke.message.presentation.phone.incall

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.zyke.message.R
import com.zyke.message.domain.phone.incall.AudioRoutes
import com.zyke.message.domain.phone.incall.CallAudioRoute
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.CallText
import com.zyke.message.domain.phone.recording.RecordingCopy
import com.zyke.message.domain.phone.screening.TranscriptRules
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.motion.popIn
import com.zyke.message.presentation.phone.incall.InCallContract.Intent
import com.zyke.message.presentation.phone.incall.InCallContract.Panel
import com.zyke.message.presentation.phone.incall.InCallContract.State
import com.zyke.message.presentation.suite.SuiteAction
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionPair
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

/**
 * The controls of a ringing call, quiet to loud: Message, Silence and (on a phone that can) Transcribe as frosted round buttons, then the one two-way slide that answers
 * (right) or declines (left). Only a deliberate slide answers or declines, so nothing in a pocket does either by accident.
 */
@Composable
internal fun IncomingControls(state: State, call: CallInfo, onIntent: (Intent) -> Unit) {
    val actions = state.actions
    val who = CallText.title(call)
    Column(
        Modifier.fillMaxWidth().padding(top = Spacing.xl, bottom = Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xxxl)
    ) {
        Row(Modifier.fillMaxWidth().popIn(0), horizontalArrangement = Arrangement.SpaceEvenly) {
            CallQuietButton(
                "Message", R.drawable.baseline_message_24, { onIntent(Intent.OpenPanel(Panel.REPLIES)) },
                enabled = actions.declineWithMessage, description = "Decline $who with a message"
            )
            // Once quiet (here, by a volume key, a watch or silent mode) it says so and rests, dimmed.
            val quiet = state.snapshot.ringerSilenced
            CallQuietButton(
                if (quiet) "Silenced" else "Silence", R.drawable.ic_incall_silence_24, { onIntent(Intent.Silence) },
                enabled = actions.silence, description = if (quiet) "The ringer is silenced" else "Silence the ringer"
            )
            // Answer on the speaker and read what they say before deciding to talk or hang up; never for an emergency number.
            if (state.canTranscribe && TranscriptRules.offered(call.number)) {
                CallQuietButton(
                    TranscriptCopy.TRANSCRIBE, R.drawable.ic_incall_transcribe_24, { onIntent(Intent.AnswerAndTranscribe(call.id)) },
                    description = "${TranscriptCopy.TRANSCRIBE_HINT}: $who"
                )
            }
        }
        state.transcribeNotice?.let {
            Text(
                it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = SuiteType.caption, color = SuiteTheme.colors.muted,
                textAlign = TextAlign.Center
            )
        }
        AnswerOrDecline(
            who, onAnswer = { onIntent(Intent.Answer(call.id)) }, onDecline = { onIntent(Intent.Decline(call.id)) },
            modifier = Modifier.popIn(1)
        )
    }
}

/** The controls of a call that is going out or going on: the 3 by 2 grid, the held call behind it, the SIM choice, and End call. */
@Composable
internal fun OngoingControls(state: State, call: CallInfo, onIntent: (Intent) -> Unit) {
    val actions = state.actions
    Column(
        Modifier.fillMaxWidth().padding(top = Spacing.lg, bottom = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xxxl)
    ) {
        state.secondary?.takeIf { it.state == CallState.Holding }?.let { HeldRow(it, actions.swap, onIntent) }
        if (call.selectingAccount) {
            AccountChoices(call, onIntent)
        } else {
            CallControlGrid(state, call, onIntent)
        }
        if (actions.end) {
            CallEndButton(
                "End call", R.drawable.ic_incall_end_24, { onIntent(Intent.End(call.id)) },
                description = "End the call with ${CallText.title(call)}"
            )
        }
    }
}

@Composable
private fun CallControlGrid(state: State, call: CallInfo, onIntent: (Intent) -> Unit) {
    val actions = state.actions
    val audio = state.snapshot.audio
    val holding = call.state == CallState.Holding
    val third = ThirdControl.of(actions.manage, actions.merge, actions.swap)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxl)) {
            ControlRow {
                CallControl(
                    if (audio.muted) "Unmute" else "Mute",
                    if (audio.muted) R.drawable.ic_incall_mic_off_24 else R.drawable.ic_incall_mic_24,
                    { onIntent(Intent.ToggleMute) }, Modifier.weight(1f), on = audio.muted, enabled = actions.mute,
                    description = if (audio.muted) "Unmute the microphone" else "Mute the microphone", enterIndex = 0
                )
                CallControl(
                    "Keypad", SuiteIcons.Keypad, { onIntent(Intent.OpenPanel(Panel.KEYPAD)) }, Modifier.weight(1f),
                    enabled = actions.keypad, description = "Open the keypad", enterIndex = 1
                )
                val chooser = AudioRoutes.needsChooser(audio)
                CallControl(
                    routeLabel(audio.route, chooser), routeButtonIcon(audio.route, chooser),
                    { onIntent(if (chooser) Intent.OpenPanel(Panel.AUDIO) else Intent.ToggleSpeaker) },
                    // Lit whenever the sound is not in the earpiece: on the speaker, a Bluetooth device or a headset, as Google's Phone does.
                    Modifier.weight(1f), on = audio.route != CallAudioRoute.Earpiece, enabled = actions.audio,
                    description = "Sound output, now ${AudioRoutes.label(audio.route)}", enterIndex = 2
                )
            }
            ControlRow {
                CallControl(
                    "Add call", SuiteIcons.Add, { onIntent(Intent.AddCall) }, Modifier.weight(1f), enabled = actions.addCall, enterIndex = 3
                )
                CallControl(
                    if (holding) "Resume" else "Hold", if (holding) R.drawable.ic_incall_play_24 else R.drawable.ic_incall_pause_24,
                    { onIntent(Intent.ToggleHold(call.id)) }, Modifier.weight(1f), on = holding, enabled = actions.hold || actions.resume,
                    description = if (holding) "Resume the call" else "Put the call on hold", enterIndex = 4
                )
                RecordControl(state, call, actions.keypad, onIntent, Modifier.weight(1f).popIn(RECORD_ENTER_INDEX))
            }
            if (third != null) MergeRow(third, state, call, onIntent)
    }
}

/** The row only a second call or a conference needs: Manage or Merge, Swap, and a message to the number. */
@Composable
private fun MergeRow(third: ThirdControl, state: State, call: CallInfo, onIntent: (Intent) -> Unit) {
    val actions = state.actions
    ControlRow {
        when (third) {
            ThirdControl.MANAGE -> CallControl(
                "Manage", SuiteIcons.People, { onIntent(Intent.OpenPanel(Panel.CONFERENCE)) }, Modifier.weight(1f),
                description = "Manage the conference call"
            )
            ThirdControl.MERGE -> CallControl(
                "Merge", R.drawable.ic_incall_merge_24, { onIntent(Intent.Merge) }, Modifier.weight(1f), enabled = actions.merge,
                description = "Merge the calls"
            )
        }
        CallControl(
            "Swap", R.drawable.ic_incall_swap_24, { onIntent(Intent.Swap) }, Modifier.weight(1f), enabled = actions.swap,
            description = "Swap to the other call"
        )
        CallControl(
            "Message", R.drawable.baseline_message_24, { onIntent(Intent.MessageNumber(call.number)) }, Modifier.weight(1f),
            enabled = call.number.isNotBlank(), description = "Send ${CallText.title(call)} a message"
        )
    }
}

/** Record: off it says Record, on it is the red pebble that says Stop. Dimmed (never hidden) while the call cannot be recorded. */
@Composable
private fun RecordControl(state: State, call: CallInfo, usable: Boolean, onIntent: (Intent) -> Unit, modifier: Modifier) {
    val on = state.recording
    CallControl(
        if (on) RecordingCopy.STOP else RecordingCopy.RECORD, if (on) R.drawable.ic_incall_stop_24 else R.drawable.ic_incall_record_24,
        { onIntent(Intent.ToggleRecord) }, modifier, on = on, enabled = (usable && call.state == CallState.Active) || on, alert = true,
        description = if (on) RecordingCopy.CONTROL_ON_HINT else RecordingCopy.CONTROL_OFF_HINT
    )
}

/** What the third row of the grid starts with: the conference list or merging two calls. With neither (one plain call) there is no third row. */
private enum class ThirdControl {
    MANAGE, MERGE;

    companion object {
        fun of(manage: Boolean, merge: Boolean, swap: Boolean): ThirdControl? = when {
            manage -> MANAGE
            merge || swap -> MERGE
            else -> null
        }
    }
}

/** The glyph of a place the sound can go: the phone's earpiece, the speaker, a Bluetooth device or a headset. */
internal fun routeIcon(route: CallAudioRoute): Int = when (route) {
    CallAudioRoute.Earpiece -> R.drawable.ic_phone_call_24
    CallAudioRoute.Speaker -> R.drawable.ic_incall_speaker_24
    is CallAudioRoute.Bluetooth -> R.drawable.ic_incall_bluetooth_24
    CallAudioRoute.Wired -> R.drawable.ic_incall_headset_24
}

/** The sound button's glyph: a plain Speaker toggle shows the speaker; with a list to choose from, where the sound is now. */
internal fun routeButtonIcon(route: CallAudioRoute, chooser: Boolean): Int =
    if (!chooser && route == CallAudioRoute.Earpiece) R.drawable.ic_incall_speaker_24 else routeIcon(route)

/** The sound button's word: Speaker for the plain toggle; with a list to choose from, where the sound is now (Phone, Speaker, the device). */
internal fun routeLabel(route: CallAudioRoute, chooser: Boolean): String =
    if (!chooser && route == CallAudioRoute.Earpiece) "Speaker" else AudioRoutes.label(route)

/** The call on hold behind the one in front, with Swap when the phone allows it. */
@Composable
private fun HeldRow(held: CallInfo, canSwap: Boolean, onIntent: (Intent) -> Unit) {
    val colors = SuiteTheme.colors
    SuiteTray {
        Row(
            Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.tallRow).padding(horizontal = Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Column(Modifier.weight(1f)) {
                Text(CallText.title(held), style = SuiteType.title, maxLines = 1)
                Text(CallText.HOLDING, style = SuiteType.caption, color = colors.muted, maxLines = 1)
            }
            if (canSwap) {
                SuiteActionButton(
                    "Swap", { onIntent(Intent.Swap) }, icon = R.drawable.ic_incall_swap_24, style = SuiteActionStyle.Secondary,
                    description = "Swap to ${CallText.title(held)}"
                )
            }
        }
    }
}

/** A second call is ringing while one is going on: who, and Answer (the first call is put on hold) or Decline. */
@Composable
internal fun WaitingBanner(waiting: CallInfo, onIntent: (Intent) -> Unit, canTranscribe: Boolean = false) {
    val who = CallText.title(waiting)
    SuiteTray(title = CallText.WAITING) {
        Column(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(who, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = SuiteType.title, maxLines = 2)
            SuiteActionPair(
                SuiteAction(
                    "Answer", { onIntent(Intent.Answer(waiting.id)) }, description = "Answer the waiting call from $who and hold the first"
                ),
                SuiteAction("Decline", { onIntent(Intent.Decline(waiting.id)) }, description = "Decline the waiting call from $who")
            )
            // Hold the first call, answer this one on the speaker and read what they say.
            if (canTranscribe && TranscriptRules.offered(waiting.number)) {
                SuiteActionButton(
                    TranscriptCopy.TRANSCRIBE, { onIntent(Intent.AnswerAndTranscribe(waiting.id)) }, Modifier.fillMaxWidth(),
                    icon = R.drawable.ic_incall_transcribe_24, style = SuiteActionStyle.Quiet,
                    description = "${TranscriptCopy.TRANSCRIBE_HINT}: $who, holding the first call"
                )
            }
        }
    }
}

/** When the phone asks which SIM to call on: one row for each, tap to place the call. */
@Composable
private fun AccountChoices(call: CallInfo, onIntent: (Intent) -> Unit) {
    SuiteTray(title = "Call with which SIM") {
        if (call.accountChoices.isEmpty()) {
            Text(
                "Zyke cannot list your SIMs. End the call and dial from your phone's own dial pad.",
                Modifier.padding(Spacing.lg), style = SuiteType.body, maxLines = 5
            )
        }
        call.accountChoices.forEach { account ->
            Text(
                account.label,
                Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.tallRow)
                    .tappable(
                        { onIntent(Intent.ChooseAccount(call.id, account.id)) }, onClickLabel = "Call with ${account.label}", tick = true
                    )
                    .padding(horizontal = Spacing.lg, vertical = Spacing.lg),
                style = SuiteType.title, maxLines = 1
            )
        }
    }
}

/**
 * What stays under a call that has ended: how long it lasted, a saved recording, and the next steps (Call back, Message, Save contact for a
 * number that is nobody's, and Always record this number after a recording). A quiet Close; the screen closes by itself after a while.
 */
@Composable
internal fun EndedControls(state: State, call: CallInfo, onIntent: (Intent) -> Unit) {
    val colors = SuiteTheme.colors
    val known = state.saved(call)
    val number = call.number.trim()
    Column(
        Modifier.fillMaxWidth().padding(top = Spacing.xl), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        if (state.recordedThisCall && !state.recording) {
            Text(RecordingCopy.SAVED_SNACK, style = SuiteType.label, color = colors.accentInk, textAlign = TextAlign.Center)
        }
        if (number.isNotEmpty()) {
            SuiteActionPair(
                SuiteAction("Call back", { onIntent(Intent.CallBack(number)) }, description = "Call ${CallText.title(call)} back"),
                SuiteAction("Message", { onIntent(Intent.MessageNumber(number)) }, description = "Send ${CallText.title(call)} a message")
            )
            if (!known) {
                SuiteActionButton(
                    "Save contact", { onIntent(Intent.SaveContact(number)) }, Modifier.fillMaxWidth(), style = SuiteActionStyle.Secondary,
                    icon = SuiteIcons.AddPerson, description = "Save $number as a contact"
                )
            }
            if (state.recordedThisCall && !state.recording) {
                SuiteActionButton(
                    RecordingCopy.ALWAYS_RECORD, { onIntent(Intent.AlwaysRecord(number)) }, Modifier.fillMaxWidth(),
                    style = SuiteActionStyle.Quiet, description = "Record every call with $number from now on"
                )
            }
        }
        SuiteActionButton(
            "Close", { onIntent(Intent.Close) }, Modifier.fillMaxWidth(), style = SuiteActionStyle.Quiet,
            description = "Close the call screen"
        )
    }
}

/** Record is the sixth control of the grid to arrive. */
private const val RECORD_ENTER_INDEX = 5
