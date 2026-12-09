package com.zyke.message.presentation.phone.incall

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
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
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.rememberMotion
import com.zyke.message.presentation.motion.screenEnter
import com.zyke.message.presentation.phone.LocalPhonePhotos
import com.zyke.message.presentation.phone.incall.InCallContract.Intent
import com.zyke.message.presentation.phone.incall.InCallContract.State
import com.zyke.message.presentation.suite.CallPhotoBackdrop
import com.zyke.message.presentation.suite.SuiteExpand
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteOnPhoto
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.rememberSuitePhoto
import com.zyke.message.presentation.theme.Spacing
import kotlinx.coroutines.delay

private const val TICK_MS = 1000L
private val TallScreen = 560.dp
private val RoomyScreen = 700.dp
private val BigAvatar = 144.dp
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
            val photo = rememberCallPhoto(state, call)
            if (photo != null) {
                CallPhotoBackdrop(photo) { photoBottom ->
                    SuiteOnPhoto(SuiteApps.PHONE) {
                        Box(Modifier.fillMaxSize().screenEnter()) { CallBody(state, call, onIntent, photoBottom) }
                    }
                }
            } else {
                Box(Modifier.fillMaxSize().callAmbience().screenEnter()) { CallBody(state, call, onIntent, null) }
            }
            CallPanels(state, call, onIntent)
        }
    }
}

/**
 * The caller's full picture for the whole screen: the contact's large photo (a Google contact's synced picture included), decoded for the
 * screen's width. Null when there is none, while it loads, or when the phone only has a small thumbnail, which would look blurred that big.
 */
@Composable
private fun rememberCallPhoto(state: State, call: CallInfo): ImageBitmap? {
    val person = state.personOf(call)
    val width = LocalConfiguration.current.screenWidthDp.dp
    val photo = rememberSuitePhoto(LocalPhonePhotos.current, person?.contactId, person?.hasPhoto == true, width, thumbnail = false)
    return photo?.takeIf { minOf(it.width, it.height) >= FULL_PHOTO_MIN_PX }
}

/** A picture smaller than this on its short side is a thumbnail: it stays round, it is not stretched over the screen. */
private const val FULL_PHOTO_MIN_PX = 320

/** How far the name rises into the picture's melting lower part. */
private val NAME_OVER_PHOTO = 64.dp

@Composable
private fun CallBody(state: State, call: CallInfo, onIntent: (Intent) -> Unit, photoBottom: Dp?) {
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.TopCenter) {
        if (maxHeight >= TallScreen) {
            TallCallBody(state, call, onIntent, if (maxHeight >= RoomyScreen) BigAvatar else SmallAvatar, photoBottom)
        } else {
            ShortCallBody(state, call, onIntent, maxHeight)
        }
    }
}

/**
 * A phone of ordinary height: the name and state at the top, the round picture centred in the space between them and the controls (so the
 * middle of the screen is never empty), and the controls in the thumb's reach at the bottom.
 */
/** The transcript on a short screen, which scrolls: a few lines, the rest scroll inside it. */
private val ShortTranscript = 240.dp

/** How much of the free height sits above the caller, against 1 below: the face, name and number read as one group in the upper third. */
private const val IDENTITY_ABOVE = 0.35f

/** The picture of a call in progress against a ringing one: a size smaller, so the controls own the screen once answered. */
private const val CONNECTED_SCALE = 0.84f

/** How far the new controls rise from, as a share of their height, when a ringing call is answered. */
private const val RISE_FRACTION = 4
private const val ENTER_DELAY_MS = 60

@Composable
private fun TallCallBody(state: State, call: CallInfo, onIntent: (Intent) -> Unit, avatar: Dp, photoBottom: Dp?) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Column(
        Modifier.widthIn(max = CallContentWidth).fillMaxSize().padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (state.demo) CallDemoBadge()
        SuiteExpand(state.waiting != null) { state.waiting?.let { WaitingBanner(it, onIntent, state.canTranscribe) } }
        if (photoBottom != null) {
            // Over the caller's picture the state, name and number start in its melting lower part, together, below the face.
            Spacer(Modifier.height((photoBottom - statusBar - Spacing.lg - NAME_OVER_PHOTO).coerceAtLeast(0.dp)))
        } else {
            Spacer(Modifier.weight(IDENTITY_ABOVE))
            // Answered, the picture settles a size smaller with a small spring, as the controls rise under it.
            val ringing = InCallRules.phase(call) == CallPhase.INCOMING
            val motion = rememberMotion()
            val scale by animateFloatAsState(if (ringing) 1f else CONNECTED_SCALE, motion.lively(), label = "avatar-settle")
            Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) { CallAvatar(state, call, avatar) }
        }
        CallTitle(call, state.now, Modifier.padding(top = Spacing.sm, bottom = Spacing.md), saved = state.saved(call))
        val risk = state.riskOf(call)
        SuiteExpand(risk.title != null) { RiskBanner(risk, Modifier.padding(bottom = Spacing.md)) }
        val transcript = state.transcriptOf(call)
        if (transcript != null) {
            // Answered with Transcribe: the words take the middle of the screen, between the caller and the controls.
            TranscriptPanel(transcript, onIntent, Modifier.weight(1f).padding(vertical = Spacing.md))
        } else {
            // The extras take what is left and scroll inside it, so a long notice never squeezes the controls (or the end-call button).
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                CallExtras(state, call, onIntent)
            }
        }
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
            SuiteExpand(state.waiting != null) { state.waiting?.let { WaitingBanner(it, onIntent, state.canTranscribe) } }
            CallHeader(state, call, TinyAvatar, onIntent, showContext = false)
            val risk = state.riskOf(call)
            SuiteExpand(risk.title != null) { RiskBanner(risk) }
            state.transcriptOf(call)?.let { TranscriptPanel(it, onIntent, Modifier.height(ShortTranscript)) }
        }
        PhaseControls(state, call, onIntent)
    }
}

@Composable
private fun PhaseControls(state: State, call: CallInfo, onIntent: (Intent) -> Unit) {
    val shown = InCallRules.phase(call).takeIf { it == CallPhase.INCOMING || it == CallPhase.ENDED } ?: CallPhase.ONGOING
    val motion = rememberMotion()
    // Answering: the ringing controls drop away and the call's controls rise in with a soft spring, while the space they need grows,
    // so the caller above glides up instead of jumping (and each control then pops in, one after another: CallControl's enterIndex).
    AnimatedContent(
        shown,
        Modifier.fillMaxWidth(),
        transitionSpec = {
            if (motion.reduced) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                val enter = fadeIn(motion.tween(Motion.STANDARD_MS, delayMs = ENTER_DELAY_MS)) +
                    slideInVertically(motion.lively()) { it / RISE_FRACTION }
                val exit = fadeOut(motion.tween(Motion.QUICK_MS)) +
                    slideOutVertically(motion.tween(Motion.STANDARD_MS)) { it / (RISE_FRACTION * 2) }
                val grow = SizeTransform(clip = false) { _, _ -> motion.gentle() }
                enter togetherWith exit using grow
            }
        },
        contentAlignment = Alignment.BottomCenter,
        label = "call-phase"
    ) { phase ->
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

/** How strong the accent is at the top of the screen and in the glow behind the caller. */
private const val AMBIENT_TOP_ALPHA = 0.16f
private const val AMBIENT_GLOW_ALPHA = 0.14f
private const val AMBIENT_FADE_AT = 0.62f
private const val GLOW_CENTRE_Y = 0.3f
private const val GLOW_RADIUS = 0.8f

/**
 * The call screen's backdrop when there is no photo of the caller: the app's accent washes down from the top and glows softly behind the
 * caller, then gives way to the plain paper under the controls, so the screen has depth without a picture and the controls stay calm.
 */
@Composable
private fun Modifier.callAmbience(): Modifier {
    val accent = SuiteTheme.colors.accent
    return drawWithCache {
        val wash = Brush.verticalGradient(0f to accent.copy(alpha = AMBIENT_TOP_ALPHA), AMBIENT_FADE_AT to Color.Transparent)
        val glow = Brush.radialGradient(
            listOf(accent.copy(alpha = AMBIENT_GLOW_ALPHA), Color.Transparent),
            center = Offset(size.width / 2f, size.height * GLOW_CENTRE_Y), radius = size.width * GLOW_RADIUS
        )
        onDrawBehind {
            drawRect(wash)
            drawRect(glow)
        }
    }
}
