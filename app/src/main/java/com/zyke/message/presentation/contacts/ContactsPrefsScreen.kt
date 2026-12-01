package com.zyke.message.presentation.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.zyke.message.domain.contacts.NameOrder
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.Choice
import com.zyke.message.presentation.common.FormGroup
import com.zyke.message.presentation.common.PickField
import com.zyke.message.presentation.common.ResponsiveRow
import com.zyke.message.presentation.common.SegmentedChoice
import com.zyke.message.presentation.contacts.ContactsPrefsContract.Intent
import com.zyke.message.presentation.contacts.ContactsPrefsContract.State
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.theme.Spacing

private val orders = listOf(Choice(NameOrder.GIVEN_FIRST, "First name"), Choice(NameOrder.FAMILY_FIRST, "Last name"))

/** Settings of Zyke Contacts: how the list is sorted and names are written, where new contacts go, and vCard import and export. */
@Composable
fun ContactsPrefsScreen(state: State, onIntent: (Intent) -> Unit, onBack: () -> Unit) {
    AppPage(title = "Contacts settings", onBack = onBack) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xl)) {
            FormGroup("Sort by") { SegmentedChoice(orders, state.preferences.sortBy, { onIntent(Intent.SortChosen(it)) }) }
            FormGroup("Show names as") {
                SegmentedChoice(
                    listOf(Choice(NameOrder.GIVEN_FIRST, "Asha Rao"), Choice(NameOrder.FAMILY_FIRST,
                        "Rao, Asha")), state.preferences.displayAs,
                    { onIntent(Intent.DisplayChosen(it)) }
                )
            }
            DefaultAccount(state, onIntent)
            FormGroup("vCard file") {
                Caption("Move contacts in or out with a .vcf file. You pick the file; Zyke needs no access to your storage.", maxLines = 3)
                ResponsiveRow(spacing = Spacing.sm) {
                    AppButton("Import", { onIntent(Intent.ImportTapped) }, Modifier.cell(), style = ButtonStyle.TONAL,
                        enabled = !state.busy)
                    AppButton("Export", { onIntent(Intent.ExportTapped) }, Modifier.cell(), style = ButtonStyle.TONAL,
                        enabled = !state.busy)
                }
            }
        }
    }
}

@Composable
private fun DefaultAccount(state: State, onIntent: (Intent) -> Unit) {
    FormGroup("New contacts are saved in") {
        if (state.accounts.size > 1) {
            PickField(
                "Account", state.accounts.map { it.title }, state.defaultAccount.title,
                { picked -> state.accounts.firstOrNull { it.title == picked }?.let { onIntent(Intent.AccountChosen(it)) } }
            )
        } else {
            Caption(state.defaultAccount.title)
        }
        Caption("Your Google contacts sync through your phone's accounts.", maxLines = 3)
        AppButton("Add a Google account", { onIntent(Intent.AddAccountTapped) }, style = ButtonStyle.TEXT)
    }
}
