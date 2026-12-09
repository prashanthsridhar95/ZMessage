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
import androidx.compose.ui.draw.drawBehind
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
import com.zyke.message.presentation.common.tappableTarget
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.popIn
import com.zyke.message.presentation.motion.popOnChange
import com.zyke.message.presentation.motion.rememberBoundedPulse
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.motion.rememberMotion
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

/** The two buttons that decide a ringing call, and End call: the largest targets on the screen. */
private val PrimaryButton = 76.dp
private val PrimaryIcon = 34.dp

/** The six controls of a call in progress. */
private val ControlButton = 72.dp
private val ControlIcon = 28.dp

/** Message and Silence above a ringing call's two buttons: present, but a step quieter. */
private val QuietButton = 56.dp
private val QuietIcon = 24.dp

/** How far the Answer button's halo reaches past its edge while the call rings. */
private val HaloReach = 22.dp

private const val DISABLED_ALPHA = 0.38f
private const val HALO_ALPHA = 0.45f

/**
 * The quiet fill of a control that is off: the text colour at a low strength, so over the caller's picture, the soft backdrop or the
 * plain paper it reads as frosted glass rather than a coloured disc.
 */
private const val GLASS_ALPHA = 0.09f

@Composable
internal fun glass(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = GLASS_ALPHA)

/**
 * One of the two big round buttons that decide a call (Decline in red, Answer in the accent): a word under it, a firm buzz when pressed,
 * one 48 dp-plus target around both, and a spoken [description] (what it does to which call). [halo] draws the soft rings that grow from
 * it a few times while the call rings, to say where to tap.
 */
@Composable
internal fun CallPebbleButton(
    label: String,
    icon: Int,
    fill: Color,
    ink: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String = label,
    halo: Boolean = false,
    answers: Boolean = false
) {
    val haptics = rememberHaptics()
    val source = remember { MutableInteractionSource() }
    val pulse = rememberBoundedPulse(halo)
    Column(
        modifier.tappableTarget(source, { if (answers) haptics.answer() else haptics.reject(); onClick() }, onClickLabel = description)
            .clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        Box(
            Modifier.size(PrimaryButton).drawBehind {
                val p = pulse.value
                if (p > 0f) drawCircle(fill.copy(alpha = (1f - p) * HALO_ALPHA), size.minDimension / 2f + HaloReach.toPx() * p)
            },
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.pressDip(source).size(PrimaryButton).clip(CircleShape).background(fill).pressRipple(source),
                contentAlignment = Alignment.Center
            ) {
                SuiteIcon(icon, tint = ink, size = PrimaryIcon)
            }
        }
        Text(
            label, style = SuiteType.label, fontWeight = FontWeight.SemiBold, color = SuiteTheme.colors.ink, maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** A quieter round action of a ringing call (Message, Silence): a frosted disc with a glyph and a word under it. Disabled, it dims. */
@Composable
internal fun CallQuietButton(
    label: String,
    icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    description: String = label
) {
    val source = remember { MutableInteractionSource() }
    Column(
        modifier.alpha(if (enabled) 1f else DISABLED_ALPHA)
            .tappableTarget(source, onClick, enabled = enabled, onClickLabel = description, tick = true)
            .clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Box(
            Modifier.pressDip(source).size(QuietButton).clip(CircleShape).background(glass()).pressRipple(source),
            contentAlignment = Alignment.Center
        ) {
            SuiteIcon(icon, tint = MaterialTheme.colorScheme.onSurface, size = QuietIcon)
        }
        Text(label, style = SuiteType.caption, color = SuiteTheme.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * One control of an ongoing call (Mute, Keypad, Speaker, Hold, Add call, Merge): a frosted disc with a glyph and a word under it. [on] fills
 * it with the app's accent and softens it into a rounded square (muted, on hold, sound away from the earpiece). A control the call cannot
 * use is dimmed and ignores taps but keeps its place, so the grid never shifts.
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
    val onFill = if (alert) scheme.error else colors.accent
    val onInk = if (alert) scheme.onError else colors.onAccent
    val fill by animateColorAsState(if (on) onFill else glass(), motion.tween(Motion.QUICK_MS), label = "control-fill")
    val ink by animateColorAsState(if (on) onInk else scheme.onSurface, motion.tween(Motion.QUICK_MS), label = "control-ink")
    val corner by animateIntAsState(if (on) ON_CORNER_PERCENT else ROUND_PERCENT, motion.snappy(), label = "control-shape")
    val source = remember { MutableInteractionSource() }
    Column(
        modifier.alpha(if (enabled) 1f else DISABLED_ALPHA).heightIn(min = ControlButton)
            .tappableTarget(source, onClick, enabled = enabled, onClickLabel = description, tick = true)
            .clearAndSetSemantics { contentDescription = if (on) "$description, on" else description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Box(
            Modifier.then(if (enterIndex >= 0) Modifier.popIn(enterIndex) else Modifier)
                .pressDip(source).size(ControlButton).clip(RoundedCornerShape(percent = corner)).background(fill).pressRipple(source),
            contentAlignment = Alignment.Center
        ) {
            // The glyph answers a toggle with a short bounce, so a tap on Mute or Speaker is seen as well as felt.
            SuiteIcon(icon, Modifier.popOnChange(on), tint = ink, size = ControlIcon)
        }
        Text(
            label, style = SuiteType.caption, color = if (on) colors.ink else colors.muted, textAlign = TextAlign.Center, maxLines = 2,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** The red End call button, centred under the controls: the same size as Answer and Decline, felt as a firm buzz. */
@Composable
internal fun CallEndButton(label: String, icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier, description: String = label) {
    val haptics = rememberHaptics()
    val source = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.popIn(END_ENTER_INDEX)
                .tappableTarget(source, { haptics.reject(); onClick() }, onClickLabel = description)
                .clearAndSetSemantics { contentDescription = "$label. $description" }
                .pressDip(source).size(PrimaryButton).clip(CircleShape).background(scheme.error).pressRipple(source),
            contentAlignment = Alignment.Center
        ) {
            SuiteIcon(icon, tint = scheme.onError, size = PrimaryIcon)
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

private const val ROUND_PERCENT = 50
private const val ON_CORNER_PERCENT = 30

/** The width a panel or a row of the call screen may take on a wide screen. */
internal val CallContentWidth: Dp = 440.dp

/** The End call button arrives after the six controls of the grid. */
private const val END_ENTER_INDEX = 6
