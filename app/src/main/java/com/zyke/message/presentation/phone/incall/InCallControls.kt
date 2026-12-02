package com.zyke.message.presentation.phone.incall

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.suite.PebbleShape
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

private val BigButton = 80.dp
private val ControlButton = 64.dp
private val EndHeight = 64.dp
private val SwipeUp = 72.dp
private const val DISABLED_ALPHA = 0.4f

/**
 * The big pebble button of a call: Answer (accent), Decline (error). A label under it, one 48 dp-plus target around both, and a spoken
 * [description] (what it does to which call). [swipeUp], when given, answers on an upward swipe as well as on a tap.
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
    swipeUp: (() -> Unit)? = null
) {
    Column(
        modifier.then(if (swipeUp != null) Modifier.swipedUp(swipeUp) else Modifier)
            .tappable(onClick, onClickLabel = description, tick = true)
            .clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Box(Modifier.size(BigButton).clip(PebbleShape).background(fill), contentAlignment = Alignment.Center) {
            SuiteIcon(icon, tint = ink, size = 32.dp)
        }
        Text(label, style = SuiteType.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** An upward swipe of [SwipeUp] or more calls [onSwipe]; a tap on the same element still works. */
private fun Modifier.swipedUp(onSwipe: () -> Unit): Modifier = pointerInput(onSwipe) {
    var total = 0f
    val threshold = SwipeUp.toPx()
    detectVerticalDragGestures(
        onDragStart = { total = 0f },
        onDragEnd = { if (total < -threshold) onSwipe() },
        onDragCancel = { total = 0f },
        onVerticalDrag = { _, delta -> total += delta }
    )
}

/**
 * One control of an ongoing call (Mute, Keypad, Speaker, Hold, Add call, Merge): a pebble with a glyph and a word under it. [on] fills it with
 * the accent (muted, on hold, speaker on). A control the call cannot use is dimmed and ignores taps but keeps its place, so the grid never shifts.
 */
@Composable
internal fun CallControl(
    label: String,
    icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    on: Boolean = false,
    enabled: Boolean = true,
    description: String = label
) {
    val colors = SuiteTheme.colors
    Column(
        modifier.alpha(if (enabled) 1f else DISABLED_ALPHA).heightIn(min = ControlButton)
            .tappable(onClick, enabled = enabled, onClickLabel = description, tick = true)
            .clearAndSetSemantics { contentDescription = if (on) "$description, on" else description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Box(
            Modifier.size(ControlButton).clip(PebbleShape).background(if (on) colors.accent else colors.washStrong),
            contentAlignment = Alignment.Center
        ) {
            SuiteIcon(icon, tint = if (on) colors.onAccent else colors.accentInk)
        }
        Text(
            label, style = SuiteType.caption, color = colors.ink, textAlign = TextAlign.Center, maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** The wide red End call button under the controls: a full pill, 64 dp high, the glyph and the words. */
@Composable
internal fun CallEndButton(label: String, icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier, description: String = label) {
    Row(
        modifier.fillMaxWidth().heightIn(min = EndHeight).clip(CircleShape).background(MaterialTheme.colorScheme.error)
            .tappable(onClick, onClickLabel = description, tick = true)
            .padding(horizontal = Spacing.lg)
            .clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SuiteIcon(icon, Modifier.padding(end = Spacing.sm), tint = MaterialTheme.colorScheme.onError, size = 28.dp)
        Text(label, color = MaterialTheme.colorScheme.onError, style = SuiteType.title, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** A row of controls; each child takes an equal share with `Modifier.weight(1f)`. */
@Composable
internal fun ControlRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.Top,
        content = content
    )
}

/** The width a panel or a row of the call screen may take on a wide screen. */
internal val CallContentWidth: Dp = 480.dp
