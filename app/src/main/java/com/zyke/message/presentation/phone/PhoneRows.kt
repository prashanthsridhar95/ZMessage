package com.zyke.message.presentation.phone

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.phone.CallFormat
import com.zyke.message.domain.phone.CallType
import com.zyke.message.domain.phone.RecentCalls
import com.zyke.message.domain.phone.RecentGroup
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.heading
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.mutedColor
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.pressFeedback
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.Target
import com.zyke.message.presentation.theme.AppColors
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.Spacing

/** What a row of a list says about itself, so recents, favourites and search all draw the same row. */
internal class RowSpec(
    val title: String,
    val subtitle: String,
    val spoken: String,
    val avatarName: String?,
    val contact: ContactSummary?,
    val clickLabel: String,
    val longClickLabel: String,
    val titleColor: Color = Color.Unspecified,
    val subtitleIcon: Int? = null,
    val emphasised: Boolean = false
)

/**
 * One row of any list: avatar, a title and a quiet line, and an optional trailing control. Tap does [onClick] (call), long press does
 * [onLongClick] (the actions menu). The tappable part and the trailing control are separate targets, so a screen reader reaches both.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PhonePersonRow(
    spec: RowSpec,
    onClick: (() -> Unit)?,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    val source = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    Row(modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = 64.dp)
                .pressFeedback(source, pressedScale = Motion.PRESSED_SCALE)
                .clip(AppShapes.control)
                .combinedClickable(
                    interactionSource = source, indication = LocalIndication.current, role = Role.Button, enabled = onClick != null,
                    onClickLabel = spec.clickLabel, onClick = { onClick?.invoke() },
                    onLongClickLabel = spec.longClickLabel, onLongClick = { haptics.longPress(); onLongClick() }
                )
                .padding(horizontal = Spacing.sm, vertical = Spacing.sm)
                .clearAndSetSemantics { contentDescription = spec.spoken },
            verticalAlignment = Alignment.CenterVertically
        ) {
            PhoneAvatar(spec.avatarName, spec.contact?.id, spec.contact?.hasPhoto == true)
            Column(Modifier.weight(1f).padding(start = Spacing.md), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    spec.title, style = MaterialTheme.typography.titleMedium, color = spec.titleColor,
                    fontWeight = if (spec.emphasised) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (spec.subtitleIcon != null) {
                        PhoneIcon(spec.subtitleIcon, Modifier.padding(end = Spacing.xs),
                            tint = spec.titleColor.takeIf { it != Color.Unspecified } ?: mutedColor(), size = 16.dp)
                    }
                    Caption(spec.subtitle, color = spec.titleColor.takeIf { it != Color.Unspecified } ?: mutedColor())
                }
            }
        }
        trailing?.invoke()
    }
}

/** The round "i" at the end of a recents row: opens the number's history. 48 dp, with its own spoken label. */
@Composable
internal fun PhoneInfoButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .clearAndSetSemantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        PhoneIcon(R.drawable.ic_info_24, tint = mutedColor())
    }
}

/** One recents row for [group]. Missed calls are in the error tone, with their own icon and the word, so colour is never the only signal. */
@Composable
internal fun CallRecentRow(group: RecentGroup, highlighted: Boolean, contact: ContactSummary?, onIntent: (Intent) -> Unit) {
    val latest = group.latest
    val missed = latest.type == CallType.MISSED
    val title = RecentCalls.title(group) + if (group.count > 1) " (${group.count})" else ""
    val time = timeText(latest.dateMillis)
    val parts = listOfNotNull(
        CallFormat.typeLabel(latest.type), time, CallFormat.duration(latest.durationSeconds).takeIf { latest.connected },
        latest.numberLabel
    )
    val tone = if (missed) AppColors.danger else Color.Unspecified
    val target = Target(group.number, group.name, contact, group.entries)
    val spec = RowSpec(
        title = title, subtitle = parts.joinToString(" · "),
        spoken = (if (highlighted) "New. " else "") + CallFormat.spoken(group, time),
        avatarName = group.name, contact = contact,
        clickLabel = if (group.callable) "Call ${RecentCalls.title(group)}" else "No number to call",
        longClickLabel = "More actions", titleColor = tone, subtitleIcon = iconOf(latest.type), emphasised = highlighted
    )
    PhonePersonRow(
        spec, onClick = if (group.callable) ({ onIntent(Intent.Call(group.number)) }) else null,
        onLongClick = { onIntent(Intent.Menu(target)) },
        trailing = { PhoneInfoButton("Call history of ${RecentCalls.title(group)}") { onIntent(Intent.History(target)) } }
    )
}

private fun iconOf(type: CallType): Int = when (type) {
    CallType.OUTGOING -> R.drawable.ic_phone_made_24
    CallType.INCOMING -> R.drawable.ic_phone_received_24
    CallType.MISSED, CallType.REJECTED, CallType.BLOCKED -> R.drawable.ic_phone_missed_24
    CallType.VOICEMAIL, CallType.OTHER -> R.drawable.ic_phone_call_24
}

/** A small spaced heading above a group of rows (a day, "Favourites", "Frequent"). */
@Composable
internal fun PhoneSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), modifier.fillMaxWidth().padding(horizontal = Spacing.sm).padding(top = Spacing.lg, bottom = Spacing.xs).heading(),
        style = MaterialTheme.typography.labelMedium, color = mutedColor(), fontWeight = FontWeight.Medium, maxLines = 1
    )
}
