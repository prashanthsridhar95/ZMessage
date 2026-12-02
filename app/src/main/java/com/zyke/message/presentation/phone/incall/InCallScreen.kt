package com.zyke.message.presentation.phone.incall

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallPhase
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.CallText
import com.zyke.message.domain.phone.incall.CallTimer
import com.zyke.message.domain.phone.incall.DefaultPhoneCopy
import com.zyke.message.domain.phone.incall.InCallRules
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.phone.PhoneAvatar
import com.zyke.message.presentation.phone.incall.InCallContract.Intent
import com.zyke.message.presentation.phone.incall.InCallContract.State
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing
import kotlinx.coroutines.delay

private const val TICK_MS = 1000L
private val TallScreen = 620.dp
private val BigAvatar = 144.dp
private val SmallAvatar = 96.dp

/** Hosts the in-call screen: collects the state, ticks the timer once a second while a call lives and the screen is visible. */
@Composable
fun InCallRoute(viewModel: InCallViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val live = state.snapshot.hasLive
    LaunchedEffect(live, lifecycle) {
        if (live) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    viewModel.onIntent(Intent.Tick(System.currentTimeMillis()))
                    delay(TICK_MS)
                }
            }
        }
    }
    InCallScreen(state, viewModel::onIntent)
}

/**
 * The call screen, stateless: [state] in, [onIntent] out. One lead (who is calling, and what is going on), the controls for the state the
 * call is in, panels over it (keypad, sound, replies, conference). It fills the height it is given and scrolls below it, so large text and a
 * 320 dp phone lose nothing.
 */
@Composable
fun InCallScreen(state: State, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    val call = state.primary
    Box(modifier.fillMaxSize().background(SuiteTheme.colors.paper)) {
        if (call != null) {
            CallBody(state, call, onIntent)
            CallPanels(state, call, onIntent)
        }
    }
}

@Composable
private fun CallBody(state: State, call: CallInfo, onIntent: (Intent) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.TopCenter) {
        val avatar = if (maxHeight < TallScreen) SmallAvatar else BigAvatar
        Column(
            Modifier.widthIn(max = CallContentWidth).heightIn(min = maxHeight).verticalScroll(rememberScrollState())
                .padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.lg),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                if (state.demo) CallDemoBadge()
                state.waiting?.let { WaitingBanner(it, onIntent) }
                CallHeader(state, call, avatar)
            }
            when (InCallRules.phase(call)) {
                CallPhase.INCOMING -> IncomingControls(state, call, onIntent)
                CallPhase.ENDED -> EndedControls(onIntent)
                else -> OngoingControls(state, call, onIntent)
            }
        }
    }
}

/** The line that says this is a made-up call: nothing is dialled, nothing is touched. */
@Composable
private fun CallDemoBadge() {
    val colors = SuiteTheme.colors
    Text(
        DefaultPhoneCopy.DEMO_LABEL,
        Modifier.clip(CircleShape).background(colors.washStrong).padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        style = SuiteType.label, color = colors.accentInk, maxLines = 2, textAlign = TextAlign.Center
    )
}

/** Who and what: the emergency label when it applies, the pebble, the name, the number under it and the state (the timer once answered). */
@Composable
private fun CallHeader(state: State, call: CallInfo, avatar: Dp) {
    val colors = SuiteTheme.colors
    val person = state.personOf(call)
    Column(
        Modifier.fillMaxWidth().padding(top = Spacing.lg), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        CallText.label(call)?.let { label ->
            Text(
                label, Modifier.clip(CircleShape).background(colors.washStrong).padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                style = SuiteType.overline, color = colors.accentInk, maxLines = 1
            )
        }
        PhoneAvatar(call.displayName, person?.contactId, person?.hasPhoto == true, size = avatar)
        Text(
            CallText.title(call), Modifier.fillMaxWidth().padding(top = Spacing.sm), style = SuiteType.display,
            textAlign = TextAlign.Center, maxLines = 3
        )
        CallText.subtitle(call)?.let { Text(it, style = SuiteType.body, color = colors.muted, textAlign = TextAlign.Center, maxLines = 2) }
        CallStatusLine(call, state.now)
    }
}

/**
 * The state in words, announced when it changes. While talking the line is the running timer, which is spoken as words when asked but not
 * announced every second.
 */
@Composable
private fun CallStatusLine(call: CallInfo, now: Long) {
    val talking = call.state == CallState.Active
    val spoken = if (talking) CallTimer.spoken(CallTimer.elapsedSeconds(call, now)) else CallText.spoken(call, now)
    Text(
        CallText.status(call, now),
        Modifier.semantics {
            contentDescription = spoken
            if (!talking) liveRegion = LiveRegionMode.Polite
        },
        style = SuiteType.number, color = SuiteTheme.colors.accentInk, textAlign = TextAlign.Center, maxLines = 2
    )
}
