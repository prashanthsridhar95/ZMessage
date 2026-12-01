package com.zyke.message.presentation.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.zyke.message.R
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.EmptyState
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.ResponsiveRow
import com.zyke.message.presentation.contacts.DuplicatesContract.Intent
import com.zyke.message.presentation.contacts.DuplicatesContract.State
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.theme.Spacing

/** Contacts that look like one person, each group with "Join" and "Keep separate". Joining keeps every number and email in one contact. */
@Composable
fun DuplicatesScreen(state: State, onIntent: (Intent) -> Unit, onBack: () -> Unit) {
    AppPage(title = "Find duplicates", onBack = onBack) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            when {
                state.loading -> Caption("Looking for duplicates")
                state.groups.isEmpty() -> EmptyState(
                    "No duplicates found", "Contacts with the same number, email or name show up here so you can join them.",
                    icon = R.drawable.ic_contacts_merge_24
                )
                else -> state.groups.forEach { group -> GroupCard(group, state.merging, onIntent) }
            }
        }
    }
}

@Composable
private fun GroupCard(group: DuplicatesContract.Group, busy: Boolean, onIntent: (Intent) -> Unit) {
    FintechCard {
        Caption(group.reasonText, Modifier.fillMaxWidth())
        group.people.forEach { person -> ContactRow(person, { onIntent(Intent.ContactTapped(person)) }, Modifier.fillMaxWidth()) }
        ResponsiveRow(Modifier.fillMaxWidth(), spacing = Spacing.sm) {
            AppButton("Keep separate", { onIntent(Intent.KeepSeparate(group)) }, Modifier.cell(), style = ButtonStyle.OUTLINE,
                enabled = !busy)
            AppButton("Join", { onIntent(Intent.MergeTapped(group)) }, Modifier.cell(), enabled = !busy)
        }
    }
}
