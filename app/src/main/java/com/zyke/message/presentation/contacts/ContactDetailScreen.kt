package com.zyke.message.presentation.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.contacts.Contact
import com.zyke.message.presentation.common.AppFullPage
import com.zyke.message.presentation.common.ConfirmDialog
import com.zyke.message.presentation.contacts.ContactDetailContract.Intent
import com.zyke.message.presentation.contacts.ContactDetailContract.State
import com.zyke.message.presentation.motion.EnterGate
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteGlyphButton
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.rememberSuiteEntrance
import com.zyke.message.presentation.suite.suiteEnter
import com.zyke.message.presentation.theme.Spacing

private val BarHeight = 56.dp

/** How far the page scrolls before the hero is gone, at normal text size; it grows with the text so a large font never clips the name. */
private val HeroRange = 150.dp

/**
 * One contact as a page, in the suite's language (docs/SUITE_DESIGN.md): the hero (photo, name, organisation) scrolls with parallax under a bar that
 * stays, five equal quick actions, then a tray each for the numbers, emails, address, dates, about, the last messages from Zyke Message's own inbox,
 * events that name the person, recent calls and where the contact is saved. The trays enter once, one after the other.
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
            body = "Removed from this phone and its account. You can undo right after.",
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
    val range = DetailCollapse.range(with(density) { HeroRange.toPx() }, density.fontScale)
    val collapse: () -> Float = remember(scroll, range) { { DetailCollapse.progress(scroll.value, range) } }
    val gate = rememberSuiteEntrance()
    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        DetailHero(contact, scroll, range, gate)
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding()
                .padding(start = SuiteMetrics.gutter, end = SuiteMetrics.gutter, top = SuiteMetrics.blockGap, bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(SuiteMetrics.blockGap)
        ) {
            DetailBody(contact, state, onIntent, gate)
        }
    }
    DetailBar(contact, collapse, leave, onIntent)
}

@Composable
private fun DetailBody(contact: Contact, state: State, onIntent: (Intent) -> Unit, gate: EnterGate) {
    val now = remember(state.messages, state.recentCalls) { System.currentTimeMillis() }
    QuickActions(contact, onIntent, Modifier.suiteEnter(gate, 2))
    NumbersTray(contact, onIntent, Modifier.suiteEnter(gate, 3))
    EmailsTray(contact, onIntent, Modifier.suiteEnter(gate, 4))
    AddressTray(contact, onIntent, Modifier.suiteEnter(gate, 5))
    DatesTray(contact, Modifier.suiteEnter(gate, 6))
    AboutTray(contact, onIntent, Modifier.suiteEnter(gate, 7))
    MessagesTray(contact, state.messages, now, { contact.primaryNumber?.let { onIntent(Intent.MessageTapped(it)) } })
    EventsTray(state.events, { onIntent(Intent.EventTapped(it)) })
    RecentCallsTray(contact, state.recentCalls, now, { onIntent(Intent.CallTapped(it)) })
    SavedInRow(contact, { onIntent(Intent.AddAccountTapped) })
    if (contact.phones.isNotEmpty()) {
        BlockRow(contact.displayName.ifEmpty { "this contact" }, state.blocked) { onIntent(Intent.BlockTapped) }
    }
    DeleteRow(contact.displayName.ifEmpty { "this contact" }) { onIntent(Intent.DeleteTapped) }
}
