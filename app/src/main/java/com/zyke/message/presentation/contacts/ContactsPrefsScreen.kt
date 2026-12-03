package com.zyke.message.presentation.contacts

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.zyke.message.domain.contacts.NameOrder
import com.zyke.message.presentation.common.AppFullPage
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.contacts.ContactsPrefsContract.Intent
import com.zyke.message.presentation.contacts.ContactsPrefsContract.State
import com.zyke.message.presentation.suite.SuiteAction
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionPair
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteChip
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

private const val SYNC_NOTE = "Your Google contacts sync through your phone's accounts."

/** A row of single-choice chips inside a tray, scrolling sideways when they do not fit (long account names, large text). */
@Composable
private fun ChipRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = SuiteMetrics.gutter),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm), content = content
    )
}

@Composable
private fun Note(text: String) {
    Text(
        text, Modifier.padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.sm), style = SuiteType.caption,
        color = SuiteTheme.colors.muted, maxLines = 3
    )
}

/** Settings of Zyke Contacts: how the list is sorted and names are written, where new contacts go, and vCard import and export; one tray each. */
@Composable
fun ContactsPrefsScreen(state: State, onIntent: (Intent) -> Unit, onBack: () -> Unit) {
    AppFullPage(title = "Contacts settings", onBack = onBack) { leave -> ContactsPrefsContent(state, onIntent, leave) }
}

/** The page itself, under the full-page host: one tray each. */
@Composable
internal fun ContactsPrefsContent(state: State, onIntent: (Intent) -> Unit, onBack: () -> Unit) {
    SuiteSubPage("Settings", null, onBack) {
        item(key = "sort") {
            SuiteTray(title = "Sort by") {
                ChipRow {
                    OrderChip("First name", NameOrder.GIVEN_FIRST, state.preferences.sortBy) { onIntent(Intent.SortChosen(it)) }
                    OrderChip("Last name", NameOrder.FAMILY_FIRST, state.preferences.sortBy) { onIntent(Intent.SortChosen(it)) }
                }
            }
        }
        item(key = "display") {
            SuiteTray(title = "Show names as") {
                ChipRow {
                    OrderChip("Asha Rao", NameOrder.GIVEN_FIRST, state.preferences.displayAs) { onIntent(Intent.DisplayChosen(it)) }
                    OrderChip("Rao, Asha", NameOrder.FAMILY_FIRST, state.preferences.displayAs) { onIntent(Intent.DisplayChosen(it)) }
                }
            }
        }
        item(key = "colour") { com.zyke.message.presentation.suite.SuiteColourTray() }
        item(key = "account") { DefaultAccount(state, onIntent) }
        item(key = "vcard") { VCardTray(state.busy, onIntent) }
    }
}

@Composable
private fun OrderChip(label: String, order: NameOrder, current: NameOrder, onChoose: (NameOrder) -> Unit) {
    SuiteChip(label, order == current, { onChoose(order) })
}

@Composable
private fun DefaultAccount(state: State, onIntent: (Intent) -> Unit) {
    SuiteTray(title = "New contacts are saved in") {
        if (state.accounts.size > 1) {
            ChipRow {
                state.accounts.forEach { account ->
                    SuiteChip(
                        account.title, account == state.defaultAccount, { onIntent(Intent.AccountChosen(account)) },
                        description = "Save new contacts in ${account.title}"
                    )
                }
            }
        } else {
            Text(
                state.defaultAccount.title, Modifier.padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.sm),
                style = SuiteType.title, maxLines = 2
            )
        }
        Note(SYNC_NOTE)
        SuiteActionButton(
            "Add a Google account", { onIntent(Intent.AddAccountTapped) }, Modifier.padding(horizontal = Spacing.sm),
            style = SuiteActionStyle.Quiet
        )
    }
}

@Composable
private fun VCardTray(busy: Boolean, onIntent: (Intent) -> Unit) {
    SuiteTray(title = "vCard file") {
        Note("Import or export a .vcf file. You choose the file; no storage access needed.")
        SuiteActionPair(
            SuiteAction("Import", { onIntent(Intent.ImportTapped) }, enabled = !busy),
            SuiteAction("Export", { onIntent(Intent.ExportTapped) }, enabled = !busy),
            Modifier.padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.sm)
        )
    }
}
