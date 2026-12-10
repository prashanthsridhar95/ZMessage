package com.zyke.message.presentation.phone

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.pressFeedback
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.Target
import com.zyke.message.presentation.suite.SuiteGlyphButton
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.IconSize
import com.zyke.message.presentation.theme.Spacing

private val RowHeight = 64.dp
private val LedgerInset = 72.dp
internal val RowAvatar = 44.dp

/** What a row of a list says about itself, so recents, favourites and search all draw the same row. */
internal class RowSpec(
    val title: String,
    val subtitle: String,
    val spoken: String,
    val avatarName: String?,
    val contact: ContactSummary?,
    val clickLabel: String,
    val longClickLabel: String,
    /** A missed call: the title, the glyph and the line are in the danger tone (and the line says "Missed"). */
    val missed: Boolean = false,
    val subtitleIcon: Int? = null,
    val emphasised: Boolean = false,
    /** How many calls the row stands for; shown as a small chip from two. */
    val count: Int = 1
)

/**
 * One row of any list: a pebble avatar, a title with its count chip, a quiet line, and an optional trailing control. Tap does [onClick],
 * long press does [onLongClick] (the actions menu). The tappable part and the trailing control are separate targets, so a screen reader
 * reaches both.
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
    val colors = SuiteTheme.colors
    val source = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    val tone = if (spec.missed) colors.danger else colors.ink
    val quiet = if (spec.missed) colors.danger else colors.muted
    Row(modifier.fillMaxWidth().heightIn(min = RowHeight), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = RowHeight)
                .pressFeedback(source, pressedScale = Motion.PRESSED_SCALE)
                .clip(CircleShape)
                .combinedClickable(
                    interactionSource = source, indication = LocalIndication.current, role = Role.Button, enabled = onClick != null,
                    onClickLabel = spec.clickLabel, onClick = { onClick?.invoke() },
                    onLongClickLabel = spec.longClickLabel, onLongClick = { haptics.longPress(); onLongClick() }
                )
                .padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.sm, bottom = Spacing.sm)
                .clearAndSetSemantics { contentDescription = spec.spoken },
            verticalAlignment = Alignment.CenterVertically
        ) {
            PhoneAvatar(spec.avatarName, spec.contact?.id, spec.contact?.hasPhoto == true, size = RowAvatar)
            Column(Modifier.weight(1f).padding(start = Spacing.md), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text(
                        spec.title, Modifier.weight(1f, fill = false), style = SuiteType.title, color = tone,
                        fontWeight = if (spec.emphasised || spec.missed) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (spec.count > 1) CountChip(spec.count)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (spec.subtitleIcon != null) {
                        SuiteIcon(spec.subtitleIcon, Modifier.padding(end = Spacing.xs), tint = quiet, size = IconSize.sm)
                    }
                    Text(spec.subtitle, style = SuiteType.caption, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        trailing?.invoke()
    }
}

/** "3" in a small wash pill after a name: how many calls the row stands for. */
@Composable
private fun CountChip(count: Int) {
    val colors = SuiteTheme.colors
    Text(
        count.toString(), Modifier.clip(CircleShape).background(colors.washStrong).padding(horizontal = Spacing.sm),
        color = colors.accentInk, style = SuiteType.overline, maxLines = 1
    )
}

/** The call button at the end of a row: a 48 dp glyph button that places the call (or asks first), with the person's name spoken. */
@Composable
internal fun PhoneCallButton(name: String, onClick: () -> Unit) {
    SuiteGlyphButton(SuiteIcons.Call, "Call $name", onClick, Modifier.padding(end = Spacing.xs), tint = SuiteTheme.colors.accentInk)
}

/** The trailing button of a WhatsApp call's row: back through WhatsApp, where the call came from. */
@Composable
internal fun PhoneWhatsAppButton(name: String, onClick: () -> Unit) {
    SuiteGlyphButton(SuiteIcons.Chat, "WhatsApp $name", onClick, Modifier.padding(end = Spacing.xs), tint = SuiteTheme.colors.accentInk)
}

/** The rows of one tray, a ledger line between them, inset so it lines up with the names. */
@Composable
internal fun <T> PhoneRowsIn(items: List<T>, row: @Composable (T) -> Unit) {
    items.forEachIndexed { index, item ->
        if (index > 0) SuiteLedger(inset = LedgerInset)
        row(item)
    }
}

/** One day of History: a tray titled with the day, a row for each run of calls. */
@Composable
internal fun DayTray(title: String, groups: List<RecentGroup>, modifier: Modifier = Modifier, row: @Composable (RecentGroup) -> Unit) {
    SuiteTray(modifier.padding(horizontal = SuiteMetrics.gutter), title = title) { PhoneRowsIn(groups, row) }
}

/**
 * What a row says about a run of calls. Missed calls are in the danger tone, with their own glyph and the word, so colour is never the only
 * signal. [clickLabel] is what a tap does, spoken.
 */
internal fun callRowSpec(
    group: RecentGroup,
    highlighted: Boolean,
    contact: ContactSummary?,
    clickLabel: String,
    recorded: Boolean = false
): RowSpec {
    val latest = group.latest
    val time = timeText(latest.dateMillis)
    // A caller named only by the network (CNAP) shows the number too, so the name is never taken for a saved contact's.
    val network = contact == null && RecentCalls.namedByNetwork(group)
    val parts = listOfNotNull(
        latest.viaApp, CallFormat.typeLabel(latest.type), time, CallFormat.duration(latest.durationSeconds).takeIf { latest.connected },
        RECORDED.takeIf { recorded }, latest.numberLabel.takeIf { latest.viaApp == null }, group.number.takeIf { network }
    )
    return RowSpec(
        title = RecentCalls.title(group), subtitle = parts.joinToString(" · "),
        spoken = (if (highlighted) "New. " else "") + CallFormat.spoken(group, time) + if (recorded) ". Recorded" else "",
        avatarName = group.name, contact = contact, clickLabel = clickLabel, longClickLabel = "More actions",
        missed = latest.type == CallType.MISSED, subtitleIcon = callGlyph(latest.type), emphasised = highlighted, count = group.count
    )
}

/** One call row for [group] in a list of results: a tap opens its history, long press the actions, the glyph at the end calls. */
@Composable
internal fun CallRecentRow(group: RecentGroup, highlighted: Boolean, contact: ContactSummary?, onIntent: (Intent) -> Unit) {
    val name = RecentCalls.title(group)
    val target = Target(group.number, group.name, contact, group.entries)
    PhonePersonRow(
        callRowSpec(group, highlighted, contact, "Call history of $name"),
        onClick = { onIntent(Intent.History(target)) }, onLongClick = { onIntent(Intent.Menu(target)) },
        trailing = when {
            group.latest.viaWhatsApp && group.callable -> ({ PhoneWhatsAppButton(name) { onIntent(Intent.WhatsApp(group.number)) } })
            group.callable -> ({ PhoneCallButton(name) { onIntent(Intent.Call(group.number)) } })
            else -> null
        }
    )
}

/** Said on a History row whose call has a recording; open the row to play it. */
internal const val RECORDED = "Recorded"

internal fun callGlyph(type: CallType): Int = when (type) {
    CallType.OUTGOING -> R.drawable.ic_phone_made_24
    CallType.INCOMING -> R.drawable.ic_phone_received_24
    CallType.MISSED, CallType.REJECTED, CallType.BLOCKED -> R.drawable.ic_phone_missed_24
    CallType.VOICEMAIL, CallType.OTHER -> R.drawable.ic_phone_call_24
}
