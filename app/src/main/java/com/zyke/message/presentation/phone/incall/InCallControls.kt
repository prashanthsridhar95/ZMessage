package com.zyke.message.presentation.phone.incall

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.pressDip
import com.zyke.message.presentation.common.pressRipple
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.common.tappableTarget
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.popIn
import com.zyke.message.presentation.motion.popOnChange
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.motion.rememberMotion
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

private val BigButton = 72.dp
private val ControlButton = 64.dp
private val EndHeight = 64.dp
private val EndWidth = 168.dp
private val PillHeight = 52.dp
private const val DISABLED_ALPHA = 0.4f

/**
 * The big round button of a call (Decline): a label under it, a firm buzz when pressed, one 48 dp-plus target around both, and a spoken
 * [description] (what it does to which call).
 */
@Composable
internal fun CallPebbleButton(
    label: String,
    icon: Int,
    fill: Color,
    ink: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String = label
) {
    val haptics = rememberHaptics()
    val source = remember { MutableInteractionSource() }
    Column(
        modifier.tappableTarget(source, { haptics.reject(); onClick() }, onClickLabel = description)
            .clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Box(
            Modifier.pressDip(source).size(BigButton).clip(CircleShape).background(fill).pressRipple(source),
            contentAlignment = Alignment.Center
        ) {
            SuiteIcon(icon, tint = ink, size = 32.dp)
        }
        Text(label, style = SuiteType.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * One control of an ongoing call (Mute, Keypad, Speaker, Hold, Add call, Merge): a pebble with a glyph and a word under it. [on] fills it with
 * the app's accent and squares off its corners (muted, on hold, sound away from the earpiece). A control the call cannot use is dimmed and ignores taps but keeps its place, so the grid never shifts.
 */
@Composable
internal fun CallControl(
    label: String,
    icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    on: Boolean = false,
    enabled: Boolean = true,
    description: String = label,
    alert: Boolean = false,
    /** Its place in a group that arrives together (each pops in a little after the one before); -1 simply appears. */
    enterIndex: Int = -1
) {
    val colors = SuiteTheme.colors
    val motion = rememberMotion()
    val scheme = MaterialTheme.colorScheme
    // On is unmistakable, as on Google's Phone app: the app's accent fills the button and the circle squares off into a rounded tile.
    val onFill = if (alert) scheme.error else colors.accent
    val onInk = if (alert) scheme.onError else colors.onAccent
    val fill by animateColorAsState(
        if (on) onFill else scheme.surfaceContainerHighest, motion.tween(Motion.QUICK_MS), label = "control-fill"
    )
    val ink by animateColorAsState(if (on) onInk else scheme.onSurface, motion.tween(Motion.QUICK_MS), label = "control-ink")
    val corner by animateIntAsState(if (on) ON_CORNER_PERCENT else ROUND_PERCENT, motion.snappy(), label = "control-shape")
    val source = remember { MutableInteractionSource() }
    Column(
        modifier.alpha(if (enabled) 1f else DISABLED_ALPHA).heightIn(min = ControlButton)
            .tappableTarget(source, onClick, enabled = enabled, onClickLabel = description, tick = true)
            .clearAndSetSemantics { contentDescription = if (on) "$description, on" else description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Box(
            Modifier.then(if (enterIndex >= 0) Modifier.popIn(enterIndex) else Modifier)
                .pressDip(source).size(ControlButton).clip(RoundedCornerShape(percent = corner)).background(fill).pressRipple(source),
            contentAlignment = Alignment.Center
        ) {
            // The glyph answers a toggle with a short bounce, so a tap on Mute or Speaker is seen as well as felt.
            SuiteIcon(icon, Modifier.popOnChange(on), tint = ink, size = 26.dp)
        }
        Text(
            label, style = SuiteType.label, color = colors.ink, textAlign = TextAlign.Center, maxLines = 2,
            fontWeight = if (on) FontWeight.Bold else null,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * The panel the controls of a call sit on: one tonal surface with large corners, so the grid reads as a single instrument rather than six
 * loose circles on the background.
 */
@Composable
internal fun CallControlDeck(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(DeckCorner)).background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(vertical = Spacing.xl, horizontal = Spacing.sm)
    ) { content() }
}

/**
 * A quiet action of a ringing call (Message, Silence): a pill with a glyph and a word, equal in width to its neighbour. A disabled one is
 * dimmed and ignores taps.
 */
@Composable
internal fun CallPillButton(
    label: String,
    icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    description: String = label
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.alpha(if (enabled) 1f else DISABLED_ALPHA).heightIn(min = PillHeight).clip(CircleShape)
            .background(scheme.surfaceContainerHighest)
            .tappable(onClick, enabled = enabled, onClickLabel = description, tick = true)
            .clearAndSetSemantics { contentDescription = description }
            .padding(horizontal = Spacing.lg),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        SuiteIcon(icon, tint = scheme.onSurface, size = 20.dp)
        Text(
            label, Modifier.padding(start = Spacing.sm), style = SuiteType.label, fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/** The red End call bar, centred under the controls: a wide pill with the hang-up glyph, felt as a firm buzz. */
@Composable
internal fun CallEndButton(label: String, icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier, description: String = label) {
    val haptics = rememberHaptics()
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.popIn(END_ENTER_INDEX).size(EndWidth, EndHeight).clip(CircleShape).background(MaterialTheme.colorScheme.error)
                .tappable({ haptics.reject(); onClick() }, onClickLabel = description)
                .clearAndSetSemantics { contentDescription = "$label. $description" },
            contentAlignment = Alignment.Center
        ) {
            SuiteIcon(icon, tint = MaterialTheme.colorScheme.onError, size = 32.dp)
        }
    }
}

/** A row of controls; each child takes an equal share with `Modifier.weight(1f)`. */
@Composable
internal fun ControlRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top,
        content = content
    )
}

private val DeckCorner = 32.dp
private const val ROUND_PERCENT = 50
private const val ON_CORNER_PERCENT = 30

/** The width a panel or a row of the call screen may take on a wide screen. */
internal val CallContentWidth: Dp = 480.dp

/** The End call button arrives after the six controls of the grid. */
private const val END_ENTER_INDEX = 6
