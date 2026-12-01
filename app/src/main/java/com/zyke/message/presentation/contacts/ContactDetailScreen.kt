package com.zyke.message.presentation.contacts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.contacts.Contact
import com.zyke.message.presentation.common.AppFullPage
import com.zyke.message.presentation.common.ConfirmDialog
import com.zyke.message.presentation.common.FitText
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.contacts.ContactDetailContract.Intent
import com.zyke.message.presentation.contacts.ContactDetailContract.State
import com.zyke.message.presentation.suite.SuiteAction
import com.zyke.message.presentation.suite.SuiteActionPair
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteGlyphButton
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Radius
import com.zyke.message.presentation.theme.Spacing

private val BarHeight = 56.dp
private val HeroHeight = 184.dp

/** What the name and the organisation add to the hero at twice the text size (they scale with it; the avatar does not). */
private val HeroTextExtra = 56.dp
private const val MAX_FONT_SCALE = 2f
private val AvatarSize = 96.dp
private const val NAME_FADE_FROM = 0.6f

/**
 * One contact as a page, in the suite's language (docs/SUITE_DESIGN.md): a wash header that owns the status bar inset and shrinks as the page scrolls
 * (the avatar is part of its layout, so nothing can clip it), the bold Call and WhatsApp pair, then a tray each for the numbers (each number once, with
 * Call, SMS and WhatsApp as three different labelled actions), emails, about, recent activity, and one quiet "Saved in" line.
 */
@Composable
fun ContactDetailScreen(state: State, onIntent: (Intent) -> Unit, onBack: () -> Unit) {
    val contact = state.contact
    AppFullPage(title = contact?.displayName?.ifEmpty { "Contact" } ?: "Contact", onBack = onBack) { leave ->
        if (contact != null) {
            DetailPage(contact, state, onIntent, leave)
        } else {
            Gone(state.notFound, leave)
        }
    }
    if (state.confirmDelete && contact != null) {
        ConfirmDialog(
            title = "Delete ${contact.displayName.ifEmpty { "this contact" }}?",
            body = "It is removed from this phone and from the account it is saved in. You can undo this right after.",
            confirmLabel = "Delete", onConfirm = { onIntent(Intent.DeleteConfirmed) }, onDismiss = { onIntent(Intent.DeleteDismissed) }
        )
    }
}

/** While loading, only the bar; when the contact is gone (deleted or merged in another app), the way back and one calm line. */
@Composable
private fun Gone(notFound: Boolean, leave: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(BarHeight), verticalAlignment = Alignment.CenterVertically) {
            SuiteGlyphButton(SuiteIcons.Back, "Back", leave, Modifier.padding(start = Spacing.xs))
        }
        if (notFound) {
            SuiteEmptyState(
                "This contact is gone", "It may have been deleted or merged in another app.", SuiteArt.People,
                Modifier.padding(top = Spacing.xxl)
            )
        }
    }
}

@Composable
private fun BoxScope.DetailPage(contact: Contact, state: State, onIntent: (Intent) -> Unit, leave: () -> Unit) {
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val heroHeight = HeroHeight + HeroTextExtra * (density.fontScale.coerceIn(1f, MAX_FONT_SCALE) - 1f)
    val heroPx = with(density) { heroHeight.toPx() }
    val collapse: () -> Float = remember(scroll, heroPx) { { (scroll.value / heroPx).coerceIn(0f, 1f) } }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + BarHeight + heroHeight
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).navigationBarsPadding().padding(horizontal = SuiteMetrics.gutter),
        verticalArrangement = Arrangement.spacedBy(SuiteMetrics.blockGap)
    ) {
        Spacer(Modifier.height(top - SuiteMetrics.blockGap))
        DetailBody(contact, state, onIntent)
        Spacer(Modifier.height(Spacing.xxl))
    }
    ContactHeader(contact, collapse, heroHeight, leave) { DetailActions(contact, onIntent) }
}

@Composable
private fun DetailBody(contact: Contact, state: State, onIntent: (Intent) -> Unit) {
    QuickActions(contact, onIntent)
    NumbersTray(contact, onIntent)
    EmailsTray(contact, onIntent)
    DatesTray(contact)
    AboutTray(contact)
    RecentCallsTray(contact, state.recentCalls) { onIntent(Intent.CallTapped(it)) }
    MessagesTray(contact) { contact.primaryNumber?.let { onIntent(Intent.MessageTapped(it)) } }
    SavedInRow(contact) { onIntent(Intent.AddAccountTapped) }
    DeleteRow(contact.displayName.ifEmpty { "this contact" }) { onIntent(Intent.DeleteTapped) }
}

/**
 * The header: Back, the name (it fades in as the hero goes), the actions, and the hero (avatar, name, organisation) whose height follows [collapse]. It floats
 * over the content and adds the status bar inset itself.
 */
@Composable
private fun BoxScope.ContactHeader(
    contact: Contact,
    collapse: () -> Float,
    heroHeight: Dp,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit
) {
    val colors = SuiteTheme.colors
    val shape = RoundedCornerShape(bottomStart = Radius.hero, bottomEnd = Radius.hero)
    Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().clip(shape).background(colors.wash).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(BarHeight), verticalAlignment = Alignment.CenterVertically) {
            SuiteGlyphButton(SuiteIcons.Back, "Back", onBack, Modifier.padding(start = Spacing.xs))
            Text(
                contact.displayName.ifEmpty { "Contact" },
                Modifier.weight(1f).padding(horizontal = Spacing.sm).graphicsLayer {
                    alpha = ((collapse() - NAME_FADE_FROM) / (1f - NAME_FADE_FROM)).coerceIn(0f, 1f)
                },
                style = SuiteType.title, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            actions()
        }
        Hero(contact, collapse, heroHeight)
    }
}

/** The avatar, the name and the organisation; the box shrinks to nothing as [collapse] reaches 1, and what is inside fades. */
@Composable
private fun Hero(contact: Contact, collapse: () -> Float, heroHeight: Dp) {
    Box(
        Modifier.fillMaxWidth().clipToBounds().layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val high = (placeable.height * (1f - collapse().coerceIn(0f, 1f))).toInt()
            layout(placeable.width, high) { placeable.placeRelative(0, 0) }
        }
    ) {
        Column(
            Modifier.fillMaxWidth().height(heroHeight).padding(horizontal = SuiteMetrics.gutter)
                .graphicsLayer { alpha = 1f - collapse().coerceIn(0f, 1f) },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            ContactAvatar(contact.displayName, contact.id, contact.hasPhoto, AvatarSize, thumbnail = false)
            FitText(
                contact.displayName.ifEmpty { "No name" }, Modifier.padding(top = Spacing.md).semantics { heading() },
                style = SuiteType.headline, textAlign = TextAlign.Center, minScale = 0.6f
            )
            contact.organization?.let {
                Text(it, style = SuiteType.caption, color = SuiteTheme.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun RowScope.DetailActions(contact: Contact, onIntent: (Intent) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    SuiteGlyphButton(
        if (contact.starred) SuiteIcons.Star else SuiteIcons.StarOutline,
        if (contact.starred) "Remove from favourites" else "Add to favourites", { onIntent(Intent.StarTapped) }
    )
    SuiteGlyphButton(SuiteIcons.Edit, "Edit contact", { onIntent(Intent.EditTapped) })
    Box(Modifier.padding(end = Spacing.xs)) {
        SuiteGlyphButton(SuiteIcons.More, "More", { menu = true })
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Share") }, onClick = { menu = false; onIntent(Intent.ShareTapped) })
            DropdownMenuItem(
                text = { Text("Delete", color = SuiteTheme.colors.danger) }, onClick = { menu = false; onIntent(Intent.DeleteTapped) }
            )
        }
    }
}

/** Call and WhatsApp for the number to use first: the bold pair, which stacks on a narrow phone or at large text. SMS is under each number. */
@Composable
private fun QuickActions(contact: Contact, onIntent: (Intent) -> Unit) {
    val number = contact.primaryNumber ?: return
    val name = contact.displayName.ifEmpty { "this contact" }
    SuiteActionPair(
        SuiteAction("Call", { onIntent(Intent.CallTapped(number)) }, SuiteIcons.Call, description = "Call $name"),
        SuiteAction("WhatsApp", { onIntent(Intent.WhatsAppTapped(number)) }, SuiteIcons.Chat, description = "WhatsApp $name")
    )
}
