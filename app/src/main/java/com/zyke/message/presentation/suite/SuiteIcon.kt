package com.zyke.message.presentation.suite

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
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
import com.zyke.message.R
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.theme.IconSize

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
    val People = R.drawable.baseline_person_24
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
}

/**
 * A glyph that is only decoration: the label of the button, row or tab it sits in is what a screen reader says. [tint] defaults to the
 * content colour around it.
 */
@Composable
fun SuiteIcon(res: Int, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, size: Dp = IconSize.lg) {
    Image(painterResource(res), contentDescription = null, modifier = modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

/** A round 48 dp button holding one glyph; [description] is what a screen reader says ("Call Asha", "Search events"). */
@Composable
fun SuiteGlyphButton(
    res: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    Box(
        modifier.size(SuiteMetrics.target).clip(CircleShape).tappable(onClick, onClickLabel = description)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        SuiteIcon(res, tint = tint)
    }
}
