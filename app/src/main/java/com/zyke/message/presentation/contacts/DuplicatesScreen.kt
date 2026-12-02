package com.zyke.message.presentation.contacts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.common.AppFullPage
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.contacts.DuplicatesContract.Intent
import com.zyke.message.presentation.contacts.DuplicatesContract.State
import com.zyke.message.presentation.suite.PebbleShape
import com.zyke.message.presentation.suite.SuiteAction
import com.zyke.message.presentation.suite.SuiteActionPair
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.rememberSuiteEntrance
import com.zyke.message.presentation.suite.suiteEnter
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

private val MergedBadge = 44.dp

/**
 * Contacts that look like one person, each group a merge card: the cards as they are now ("Before"), what joining makes of them ("After": one contact
 * that keeps every number and email) and the bold pair Join and Keep separate. Nothing is joined unasked.
 */
@Composable
fun DuplicatesScreen(state: State, onIntent: (Intent) -> Unit, onBack: () -> Unit) {
    val gate = rememberSuiteEntrance()
    AppFullPage(title = "Find duplicates", onBack = onBack) { leave ->
        SuiteSubPage("Find duplicates", subtitle(state), leave) {
            when {
                state.loading -> item(key = "loading") {
                    Text(
                        "Looking for duplicates", Modifier.padding(top = Spacing.xl), style = SuiteType.body,
                        color = SuiteTheme.colors.muted, maxLines = 1
                    )
                }
                state.groups.isEmpty() -> item(key = "none") {
                    SuiteEmptyState(
                        "No duplicates found", "Contacts with the same number, email or name show up here so you can join them.",
                        SuiteArt.People, Modifier.padding(top = Spacing.xxl)
                    )
                }
                else -> itemsIndexed(state.groups, key = { _, group -> groupKey(group) }) { index, group ->
                    Box(Modifier.suiteEnter(gate, index)) { MergeCard(group, state.merging, onIntent) }
                }
            }
        }
    }
}

private fun groupKey(group: DuplicatesContract.Group): String = group.reasonText + group.people.joinToString("-", "-") { it.id.toString() }

private fun subtitle(state: State): String? = when {
    state.loading -> null
    state.groups.isEmpty() -> "Nothing to join"
    state.groups.size == 1 -> "1 group to look at"
    else -> "${state.groups.size} groups to look at"
}

@Composable
private fun MergeCard(group: DuplicatesContract.Group, busy: Boolean, onIntent: (Intent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(SuiteMetrics.blockGap)) {
        SuiteTray(title = group.reasonText) {
            Text(
                "BEFORE", Modifier.padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.xs), style = SuiteType.overline,
                color = SuiteTheme.colors.muted
            )
            group.people.forEachIndexed { index, person ->
                if (index > 0) SuiteLedger(inset = SuiteMetrics.gutter)
                ContactRow(person, { onIntent(Intent.ContactTapped(person)) }, Modifier.fillMaxWidth())
            }
            SuiteLedger()
            AfterRow(group)
        }
        SuiteActionPair(
            SuiteAction("Join", { onIntent(Intent.MergeTapped(group)) }, SuiteIcons.AddPerson, !busy, "Join these contacts into one"),
            SuiteAction("Keep separate", { onIntent(Intent.KeepSeparate(group)) }, enabled = !busy)
        )
    }
}

/** What joining makes: one card with the first person's name, and the promise that every number and email stays. */
@Composable
private fun AfterRow(group: DuplicatesContract.Group) {
    val colors = SuiteTheme.colors
    val lead = group.people.firstOrNull() ?: return
    Column(Modifier.fillMaxWidth().padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.sm)) {
        Text("AFTER", Modifier.padding(bottom = Spacing.xs), style = SuiteType.overline, color = colors.accentInk)
        Row(
            Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.target), horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(MergedBadge).clip(PebbleShape).background(colors.washStrong), contentAlignment = Alignment.Center) {
                SuiteIcon(SuiteIcons.People, tint = colors.accentInk)
            }
            Column(Modifier.weight(1f)) {
                Text(lead.displayName.ifEmpty { "No name" }, style = SuiteType.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "${group.people.size} cards become one, with every number and email kept", style = SuiteType.caption,
                    color = colors.muted, maxLines = 3
                )
            }
        }
    }
}
