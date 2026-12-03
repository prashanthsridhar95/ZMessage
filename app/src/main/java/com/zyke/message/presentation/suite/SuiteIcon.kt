package com.zyke.message.presentation.suite

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.theme.IconSize
import com.zyke.message.presentation.theme.Spacing

/**
 * The icon set of the suite: rounded Material glyphs on a 24 dp grid, filled, one tint. The SMS and the chat glyphs have different
 * silhouettes on purpose (a square bubble with three dots, a round bubble with a handset) so they are never confused; the chat
 * glyph is generic and is not any messenger's logo.
 */
object SuiteIcons {
    val Call = R.drawable.ic_contacts_call_24
    val Sms = R.drawable.ic_suite_sms_24
    val Chat = R.drawable.ic_suite_chat_call_24
    val Keypad = R.drawable.ic_dialpad_24
    val Recents = R.drawable.ic_history_24
    val Star = R.drawable.ic_star_24
    val StarOutline = R.drawable.ic_contacts_star_outline_24
    val Search = R.drawable.ic_search_24
    val People = R.drawable.ic_suite_person_24
    val Home = R.drawable.baseline_home_24
    val Labels = R.drawable.baseline_group_24
    val Add = R.drawable.ic_contacts_add_24
    val AddPerson = R.drawable.ic_person_add_24
    val Back = R.drawable.baseline_arrow_back_24
    val More = R.drawable.ic_more_vert_24
    val Edit = R.drawable.ic_edit_24
    val Tune = R.drawable.ic_tune_24
    val Backspace = R.drawable.ic_backspace_24
    val Chevron = R.drawable.baseline_chevron_right_24
    val Month = R.drawable.ic_suite_month_24
    val Week = R.drawable.ic_suite_week_24
    val Day = R.drawable.ic_suite_day_24
    val Agenda = R.drawable.ic_suite_agenda_24
    val Email = R.drawable.ic_contacts_email_24
    val Business = R.drawable.ic_contacts_business_24
    val Place = R.drawable.ic_place_24
    val Cake = R.drawable.ic_contacts_cake_24
    val Event = R.drawable.baseline_event_24
    val Link = R.drawable.ic_contacts_link_24
    val Notes = R.drawable.ic_contacts_notes_24
    val Share = R.drawable.ic_share_24
    val Copy = R.drawable.baseline_content_copy_24
    val Directions = R.drawable.ic_contacts_directions_24
    val Delete = R.drawable.ic_delete_24
    val Check = R.drawable.baseline_check_24
}

/**
 * A glyph that is only decoration: the label of the button, row or tab it sits in is what a screen reader says. [tint] defaults to the
 * content colour around it.
 */
@Composable
fun SuiteIcon(res: Int, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, size: Dp = IconSize.lg) {
    Image(painterResource(res), contentDescription = null, modifier = modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

/**
 * A round 48 dp button holding one glyph; [description] is what a screen reader says ("Call Asha", "Search events"). [dot] draws a small
 * accent dot at its corner (filters are active, something is new): say so in [description] too.
 */
@Composable
fun SuiteGlyphButton(
    res: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    dot: Boolean = false
) {
    Box(
        modifier.size(SuiteMetrics.target).clip(CircleShape).tappable(onClick, onClickLabel = description, tick = true)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        SuiteIcon(res, tint = tint)
        if (dot) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = Spacing.md, end = Spacing.md).size(DotSize).clip(CircleShape)
                    .background(SuiteTheme.colors.accent)
            )
        }
    }
}

private val DotSize = 8.dp
