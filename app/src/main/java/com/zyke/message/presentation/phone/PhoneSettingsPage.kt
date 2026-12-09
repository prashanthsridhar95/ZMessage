package com.zyke.message.presentation.phone

import android.content.Context
import android.content.Intent as AndroidIntent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.zyke.message.domain.phone.CallSims
import com.zyke.message.domain.phone.incall.DefaultPhoneCopy
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.recording.RecordingSettingsContent
import com.zyke.message.presentation.phone.recording.RecordingsActivity
import com.zyke.message.presentation.suite.SuiteChip
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTopBar
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.rememberSuiteCollapse
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.suite.suiteTopInset
import com.zyke.message.presentation.theme.Spacing

/**
 * Zyke Phone's own settings, from the "more" menu: the default phone app, the recorded calls, call recording itself (the same controls as in
 * Zyke Message's settings) and clearing the call history. Each app of the suite has its own page; nothing here is shared with the others.
 */
@Composable
internal fun PhoneSettingsOverlay(state: PhoneContract.State, onIntent: (Intent) -> Unit, onBack: () -> Unit) {
    val scroll = rememberScrollState()
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    Box(Modifier.fillMaxSize().background(SuiteTheme.colors.paper)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll)
                .padding(top = suiteTopInset(), bottom = suiteBottomInset(), start = SuiteMetrics.gutter, end = SuiteMetrics.gutter),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            SuiteTray(title = "Calls") {
                SettingsRow(DefaultPhoneCopy.MENU_ENTRY, "Ring, answer and talk in Zyke Phone") { onIntent(Intent.OpenDefaultPhone) }
                SuiteLedger(inset = Spacing.lg)
                SettingsRow("Recorded calls", "Listen to, share or delete your recordings") { openRecordings(context) }
                if (!state.demo) HeadphonesSetting()
            }
            SimTray(state, onIntent)
            if (!state.demo) VoicemailTray(onIntent)
            com.zyke.message.presentation.suite.SuiteColourTray()
            TranscribeSettingTray()
            RecordingSettingsContent()
            SuiteTray(title = "Call history") {
                SettingsRow("Clear call history", "Removes every call from this phone's log") { onIntent(Intent.AskClear) }
            }
        }
        SuiteTopBar("Settings", rememberSuiteCollapse(scroll), onBack = onBack)
    }
}

/**
 * SIM for calls: with two SIMs, a choice of the phone's own choice or one SIM for every call (the keypad still shows a button for each). Without
 * the permission to list SIMs, one row asks for it; with one SIM, nothing to choose.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SimTray(state: PhoneContract.State, onIntent: (Intent) -> Unit) {
    if (state.demo) return
    val colors = SuiteTheme.colors
    SuiteTray(title = "SIM for calls") {
        when {
            state.access.telephony && state.sims.isEmpty() ->
                SettingsRow("Show my SIMs", "Pick the SIM that places your calls, and get a Call button per SIM") {
                    onIntent(Intent.AllowSims)
                }
            !CallSims.several(state.sims) -> Text(
                "This phone has one SIM for calls: ${state.sims.firstOrNull()?.let(CallSims::name) ?: "none"}",
                Modifier.padding(Spacing.lg), style = SuiteType.caption, color = colors.muted, maxLines = 2
            )
            else -> {
                val chosen = CallSims.chosen(state.sims, state.callSim)
                Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(
                        "Calls from your contacts, history and links go out on this SIM. The keypad shows a Call button for each.",
                        style = SuiteType.caption, color = colors.muted, maxLines = 3
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        SuiteChip(CallSims.PHONE_CHOICE, chosen == null, { onIntent(Intent.ChooseSim(null)) })
                        state.sims.forEach { sim ->
                            SuiteChip(CallSims.name(sim), chosen?.id == sim.id, { onIntent(Intent.ChooseSim(sim.id)) })
                        }
                    }
                }
            }
        }
    }
}

/** A row that opens something: its name, one line on what it does, and a chevron. */
@Composable
private fun SettingsRow(title: String, hint: String, onClick: () -> Unit) {
    val colors = SuiteTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.tallRow).tappable(onClick, onClickLabel = title, tick = true)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = SuiteType.title, maxLines = 1)
            Text(hint, style = SuiteType.caption, color = colors.muted, maxLines = 2)
        }
        SuiteIcon(SuiteIcons.Chevron, tint = colors.muted)
    }
}

internal fun openRecordings(context: Context) {
    runCatching { context.startActivity(RecordingsActivity.intent(context).addFlags(AndroidIntent.FLAG_ACTIVITY_NEW_TASK)) }
}
