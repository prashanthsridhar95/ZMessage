package com.zyke.message.presentation.contacts

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.contacts.Contact
import com.zyke.message.presentation.common.FitText
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.pressDip
import com.zyke.message.presentation.common.pressRipple
import com.zyke.message.presentation.common.tappableTarget
import com.zyke.message.presentation.contacts.ContactDetailContract.Intent
import com.zyke.message.presentation.motion.EnterGate
import com.zyke.message.presentation.suite.PebbleShape
import com.zyke.message.presentation.suite.SuiteGlyphButton
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.suiteEnter
import com.zyke.message.presentation.suite.suitePop
import com.zyke.message.presentation.theme.Radius
import com.zyke.message.presentation.theme.Spacing

private val BarHeight = 56.dp
private val HeroAvatar = 112.dp
private val NarrowWidth = 340.dp
private val NarrowPebble = 48.dp
private val WidePebble = 56.dp
private const val AVATAR_PARALLAX = 0.45f
private const val TEXT_PARALLAX = 0.3f
private const val AVATAR_SHRINK = 0.3f
private const val TEXT_FADE = 1.5f
private const val TITLE_FADE_FROM = 0.55f
private const val DISABLED_TEXT_ALPHA = 0.8f

/** The collapse arithmetic of the page, pure and total: a zero, negative or NaN range (a font scale gone odd) never divides by zero. */
internal object DetailCollapse {
    private const val MAX_FONT_SCALE = 2f

    /** How far the page scrolls before the hero is gone: [heroPx] grown with the font scale (1 to 2), never zero, negative or NaN. */
    fun range(heroPx: Float, fontScale: Float): Float {
        val scaled = heroPx * fontScale.coerceIn(1f, MAX_FONT_SCALE)
        return if (scaled.isFinite() && scaled > 0f) scaled else 1f
    }

    /** 0 at the top to 1 when the hero is gone; a broken [range] reads as fully collapsed. */
    fun progress(scroll: Int, range: Float): Float =
        if (range.isFinite() && range > 0f) (scroll / range).coerceIn(0f, 1f) else 1f
}

/**
 * The top of the page, inside the scroll: a wash block under the status bar and the pinned bar with the big pebble photo (or the
 * initials), the name
 * and the organisation. It scrolls with the page, and parallax makes it feel deeper: the photo moves slower than the content, shrinks by
 * a third and
 * fades, the text goes a little behind it. [range] is how far the page has to scroll for the hero to be gone.
 */
@Composable
internal fun DetailHero(contact: Contact, scroll: ScrollState, range: Float, gate: EnterGate) {
    val colors = SuiteTheme.colors
    val shape = RoundedCornerShape(bottomStart = Radius.hero, bottomEnd = Radius.hero)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(colors.wash).statusBarsPadding()
            .padding(top = BarHeight, bottom = Spacing.xxl, start = SuiteMetrics.gutter, end = SuiteMetrics.gutter),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ContactAvatar(
            contact.displayName, contact.id, contact.hasPhoto, HeroAvatar,
            Modifier.suiteEnter(gate, 0).graphicsLayer {
                val progress = DetailCollapse.progress(scroll.value, range)
                translationY = scroll.value * AVATAR_PARALLAX
                scaleX = 1f - AVATAR_SHRINK * progress
                scaleY = 1f - AVATAR_SHRINK * progress
                alpha = 1f - progress
            },
            thumbnail = false
        )
        Column(
            Modifier.padding(top = Spacing.lg).suiteEnter(gate, 1).graphicsLayer {
                translationY = scroll.value * TEXT_PARALLAX
                alpha = (1f - TEXT_FADE * DetailCollapse.progress(scroll.value, range)).coerceIn(0f, 1f)
            },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                contact.displayName.ifEmpty { "No name" }, Modifier.semantics { heading() },
                style = SuiteType.headline, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            contact.organization?.let {
                Text(
                    it, Modifier.padding(top = Spacing.xs), style = SuiteType.caption, color = colors.muted, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * The bar that stays: Back, the name (it fades in as the hero goes), the star, Edit and the menu. It is clear over the hero and turns
 * into the hero's
 * wash with a hairline as the page scrolls, so the status bar and the icons never sit on content. [collapse] is read while drawing only.
 */
@Composable
internal fun BoxScope.DetailBar(contact: Contact, collapse: () -> Float, onBack: () -> Unit, onIntent: (Intent) -> Unit) {
    val colors = SuiteTheme.colors
    Column(
        Modifier.align(Alignment.TopCenter).fillMaxWidth().drawBehind {
            val shown = collapse().coerceIn(0f, 1f)
            drawRect(colors.wash.copy(alpha = shown))
            drawRect(colors.hairline.copy(alpha = shown), Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
        }.statusBarsPadding()
    ) {
        Row(Modifier.fillMaxWidth().height(BarHeight), verticalAlignment = Alignment.CenterVertically) {
            SuiteGlyphButton(SuiteIcons.Back, "Back", onBack, Modifier.padding(start = Spacing.xs))
            Text(
                contact.displayName.ifEmpty { "Contact" },
                Modifier.weight(1f).padding(horizontal = Spacing.sm).graphicsLayer {
                    alpha = ((collapse() - TITLE_FADE_FROM) / (1f - TITLE_FADE_FROM)).coerceIn(0f, 1f)
                }.clearAndSetSemantics { },
                style = SuiteType.title, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            DetailActions(contact, onIntent)
        }
    }
}

@Composable
private fun RowScope.DetailActions(contact: Contact, onIntent: (Intent) -> Unit) {
    val colors = SuiteTheme.colors
    var menu by remember { mutableStateOf(false) }
    SuiteGlyphButton(
        if (contact.starred) SuiteIcons.Star else SuiteIcons.StarOutline,
        if (contact.starred) "Remove from favourites" else "Add to favourites", { onIntent(Intent.StarTapped) },
        Modifier.suitePop(contact.starred), tint = if (contact.starred) colors.accentInk else colors.ink
    )
    SuiteGlyphButton(SuiteIcons.Edit, "Edit contact", { onIntent(Intent.EditTapped) }, tint = colors.ink)
    Box(Modifier.padding(end = Spacing.xs)) {
        SuiteGlyphButton(SuiteIcons.More, "More", { menu = true }, tint = colors.ink)
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Share contact") }, onClick = { menu = false; onIntent(Intent.ShareTapped) })
            DropdownMenuItem(
                text = { Text("Delete contact", color = colors.danger) }, onClick = { menu = false; onIntent(Intent.DeleteTapped) }
            )
        }
    }
}

/**
 * Five equal pebble buttons under the hero, each with its word: Call (the accent), Message (SMS), WhatsApp, Email and Share. One that
 * cannot work for
 * this person (no number, no email) stays in place, dimmed and says why, so the row never moves. Each press dips and ticks.
 */
@Composable
internal fun QuickActions(contact: Contact, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    val number = contact.primaryNumber
    val email = contact.emails.firstOrNull()?.address
    val name = contact.displayName.ifEmpty { "this contact" }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val size = if (maxWidth < NarrowWidth) NarrowPebble else WidePebble
        Row(Modifier.fillMaxWidth()) {
            val cell = Modifier.weight(1f)
            val has = number != null
            QuickAction(SuiteIcons.Call, "Call", if (has) "Call $name" else "No number to call", has, true, size, cell) {
                number?.let { onIntent(Intent.CallTapped(it)) }
            }
            QuickAction(SuiteIcons.Sms, "Message", if (has) "Message $name" else "No number to message", has, false, size, cell) {
                number?.let { onIntent(Intent.MessageTapped(it)) }
            }
            QuickAction(SuiteIcons.Chat, "WhatsApp", if (has) "WhatsApp $name" else "No number for WhatsApp", has, false, size, cell) {
                number?.let { onIntent(Intent.WhatsAppTapped(it)) }
            }
            val mail = email != null
            QuickAction(SuiteIcons.Email, "Email", if (mail) "Email $name" else "No email address", mail, false, size, cell) {
                email?.let { onIntent(Intent.EmailTapped(it)) }
            }
            QuickAction(SuiteIcons.Share, "Share", "Share $name", true, false, size, cell) { onIntent(Intent.ShareTapped) }
        }
    }
}

@Composable
private fun QuickAction(
    icon: Int,
    label: String,
    description: String,
    enabled: Boolean,
    primary: Boolean,
    size: Dp,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val colors = SuiteTheme.colors
    val fill = when {
        !enabled -> colors.tray
        primary -> colors.accent
        else -> colors.washStrong
    }
    val ink = when {
        !enabled -> colors.muted
        primary -> colors.onAccent
        else -> colors.accentInk
    }
    val source = remember { MutableInteractionSource() }
    Column(
        modifier.heightIn(min = SuiteMetrics.target)
            .tappableTarget(source, onClick, enabled = enabled, onClickLabel = description, tick = true)
            .clearAndSetSemantics { contentDescription = description }
            .padding(vertical = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Box(
            Modifier.pressDip(source).size(size).clip(PebbleShape).background(fill).pressRipple(source),
            contentAlignment = Alignment.Center
        ) {
            SuiteIcon(icon, tint = ink)
        }
        FitText(
            label, Modifier.padding(horizontal = Spacing.xs), style = SuiteType.caption,
            color = if (enabled) colors.ink else colors.muted.copy(alpha = DISABLED_TEXT_ALPHA), fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center, minScale = 0.7f
        )
    }
}
