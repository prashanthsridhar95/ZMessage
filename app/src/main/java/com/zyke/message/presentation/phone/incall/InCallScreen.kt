package com.zyke.message.presentation.phone.incall

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallPhase
import com.zyke.message.domain.phone.incall.DefaultPhoneCopy
import com.zyke.message.domain.phone.incall.InCallRules
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.phone.incall.InCallContract.Intent
import com.zyke.message.presentation.phone.incall.InCallContract.State
import com.zyke.message.presentation.motion.CrossfadeContent
import com.zyke.message.presentation.suite.SuiteExpand
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing
import kotlinx.coroutines.delay

private const val TICK_MS = 1000L
private val TallScreen = 560.dp
private val RoomyScreen = 700.dp
private val BigAvatar = 136.dp
private val SmallAvatar = 104.dp
private val TinyAvatar = 72.dp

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
            CrossfadeContent(state.panel) { CallPanels(state.copy(panel = it), call, onIntent) }
        }
    }
}

@Composable
private fun CallBody(state: State, call: CallInfo, onIntent: (Intent) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.TopCenter) {
        if (maxHeight >= TallScreen) {
            TallCallBody(state, call, onIntent, if (maxHeight >= RoomyScreen) BigAvatar else SmallAvatar)
        } else {
            ShortCallBody(state, call, onIntent, maxHeight)
        }
    }
}

/**
 * A phone of ordinary height: the name and state at the top, the round picture centred in the space between them and the controls (so the
 * middle of the screen is never empty), and the controls in the thumb's reach at the bottom.
 */
/** How much of the free height sits above the caller, against 1 below: the face, name and number read as one group in the upper third. */
private const val IDENTITY_ABOVE = 0.35f

@Composable
private fun TallCallBody(state: State, call: CallInfo, onIntent: (Intent) -> Unit, avatar: Dp) {
    Column(
        Modifier.widthIn(max = CallContentWidth).fillMaxSize().padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (state.demo) CallDemoBadge()
        SuiteExpand(state.waiting != null) { state.waiting?.let { WaitingBanner(it, onIntent) } }
        Spacer(Modifier.weight(IDENTITY_ABOVE))
        CallAvatar(state, call, avatar)
        CallTitle(call, state.now, Modifier.padding(top = Spacing.sm, bottom = Spacing.md))
        CallExtras(state, call, onIntent)
        Spacer(Modifier.weight(1f))
        PhaseControls(state, call, onIntent)
    }
}

/** A short screen (or very large text): everything in one column that scrolls, the picture smaller and the context lines left out. */
@Composable
private fun ShortCallBody(state: State, call: CallInfo, onIntent: (Intent) -> Unit, height: Dp) {
    Column(
        Modifier.widthIn(max = CallContentWidth).heightIn(min = height).verticalScroll(rememberScrollState())
            .padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.lg),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            if (state.demo) CallDemoBadge()
            SuiteExpand(state.waiting != null) { state.waiting?.let { WaitingBanner(it, onIntent) } }
            CallHeader(state, call, TinyAvatar, onIntent, showContext = false)
        }
        PhaseControls(state, call, onIntent)
    }
}

@Composable
private fun PhaseControls(state: State, call: CallInfo, onIntent: (Intent) -> Unit) {
    val shown = InCallRules.phase(call).takeIf { it == CallPhase.INCOMING || it == CallPhase.ENDED } ?: CallPhase.ONGOING
    CrossfadeContent(shown) { phase ->
        when (phase) {
            CallPhase.INCOMING -> IncomingControls(state, call, onIntent)
            CallPhase.ENDED -> EndedControls(state, call, onIntent)
            else -> OngoingControls(state, call, onIntent)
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
