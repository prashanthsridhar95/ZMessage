package com.zyke.message.presentation.contacts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.contacts.PartialDate
import com.zyke.message.presentation.common.AppFullPage
import com.zyke.message.presentation.common.ConfirmDialog
import com.zyke.message.presentation.common.DateField
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.contacts.ContactEditorContract.Intent
import com.zyke.message.presentation.contacts.ContactEditorContract.State
import com.zyke.message.presentation.suite.SuiteAction
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionPair
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteChip
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTopBar
import com.zyke.message.presentation.suite.rememberSuiteEntrance
import com.zyke.message.presentation.suite.suiteEnter
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.rememberSuiteCollapse
import com.zyke.message.presentation.suite.suiteTopInset
import com.zyke.message.presentation.theme.Spacing
import java.time.LocalDate

private val PhotoSize = 96.dp

/**
 * The create and edit form as a full page in the suite's language: the large title with Back, a pebble photo, then a tray per section (name, phone,
 * email, more, and for a new contact where it is saved), and a pinned bar with the equal Save and Cancel pair above the keyboard. Leaving with unsaved
 * changes asks first; nothing is written before Save.
 */
@Composable
fun ContactEditorScreen(state: State, onIntent: (Intent) -> Unit) {
    val title = if (state.editing) "Edit contact" else "New contact"
    AppFullPage(title = title, onBack = { onIntent(Intent.CloseTapped) }) { leave ->
        // Unsaved changes are asked about on this page, so it does not slide away first; an untouched form leaves with the page's own motion.
        val close = { if (state.dirty) onIntent(Intent.CloseTapped) else leave() }
        BackHandler(onBack = close)
        EditorPage(title, state, onIntent, close)
    }
    if (state.askDiscard) {
        ConfirmDialog(
            title = "Discard your changes?", body = "What you typed will be lost.", confirmLabel = "Discard",
            onConfirm = { onIntent(Intent.DiscardConfirmed) }, onDismiss = { onIntent(Intent.DiscardDismissed) },
            cancelLabel = "Keep editing"
        )
    }
}

@Composable
private fun BoxScope.EditorPage(title: String, state: State, onIntent: (Intent) -> Unit, close: () -> Unit) {
    val scroll = rememberScrollState()
    val gate = rememberSuiteEntrance()
    Column(Modifier.fillMaxSize().background(SuiteTheme.colors.paper)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = SuiteMetrics.gutter),
            verticalArrangement = Arrangement.spacedBy(SuiteMetrics.blockGap)
        ) {
            Spacer(Modifier.height(suiteTopInset() - SuiteMetrics.blockGap))
            Box(Modifier.suiteEnter(gate, 0)) { PhotoTray(state, onIntent) }
            Box(Modifier.suiteEnter(gate, 1)) { NameTray(state, onIntent) }
            Box(Modifier.suiteEnter(gate, 2)) { PhoneFields(state.phones, onIntent) }
            Box(Modifier.suiteEnter(gate, 3)) { EmailFields(state.emails, onIntent) }
            Box(Modifier.suiteEnter(gate, 4)) { MoreTray(state, onIntent) }
            if (!state.editing) Box(Modifier.suiteEnter(gate, 5)) { AccountTray(state, onIntent) }
            Spacer(Modifier.height(Spacing.md))
        }
        ActionBar(state, onIntent, close)
    }
    SuiteTopBar(title, rememberSuiteCollapse(scroll), Modifier.align(Alignment.TopCenter), onBack = close)
}

@Composable
private fun PhotoTray(state: State, onIntent: (Intent) -> Unit) {
    val name = (state.given + " " + state.family).trim().ifEmpty { "?" }
    val label = if (state.hasPhoto || state.photoChosen) "Change photo" else "Add photo"
    SuiteTray {
        Column(
            Modifier.fillMaxWidth().padding(vertical = Spacing.lg), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            ContactAvatar(name, state.id ?: 0L, state.hasPhoto && !state.photoChosen, PhotoSize, thumbnail = false)
            SuiteActionButton(label, { onIntent(Intent.PhotoTapped) }, icon = SuiteIcons.Edit, style = SuiteActionStyle.Secondary)
            if (state.photoChosen) {
                Text(
                    "The new photo is saved with the contact.", style = SuiteType.caption, color = SuiteTheme.colors.muted,
                    textAlign = TextAlign.Center, maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun NameTray(state: State, onIntent: (Intent) -> Unit) {
    val words = KeyboardCapitalization.Words
    SuiteTray(title = "Name") {
        EditorField("First name", state.given, { onIntent(Intent.GivenChanged(it)) }, capitalization = words)
        SuiteLedger(inset = SuiteMetrics.gutter)
        EditorField("Last name", state.family, { onIntent(Intent.FamilyChanged(it)) }, capitalization = words)
        SuiteLedger(inset = SuiteMetrics.gutter)
        EditorField("Organisation", state.organization, { onIntent(Intent.OrganizationChanged(it)) }, capitalization = words)
    }
}

/** The birthday (a date picker that keeps a year-less date year-less) and the notes. */
@Composable
private fun MoreTray(state: State, onIntent: (Intent) -> Unit) {
    val birthday = state.birthday
    val shown = birthday?.let { LocalDate.of(it.year ?: ContactEditorContract.YEARLESS_YEAR, it.month, it.day) }
    SuiteTray(title = "More") {
        Box(Modifier.padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.sm)) {
            DateField(
                label = "Birthday", date = shown, clearable = true, placeholder = "Add a birthday",
                onPick = { picked ->
                    val keepYearless = picked?.year == ContactEditorContract.YEARLESS_YEAR && birthday != null && birthday.year == null
                    val date = picked?.let { PartialDate(it.monthValue, it.dayOfMonth, if (keepYearless) null else it.year) }
                    onIntent(Intent.BirthdayPicked(date))
                }
            )
        }
        SuiteLedger(inset = SuiteMetrics.gutter)
        EditorField(
            "Notes", state.note, { onIntent(Intent.NoteChanged(it)) }, singleLine = false,
            capitalization = KeyboardCapitalization.Sentences
        )
    }
}

/** For a new contact: which account it is saved in, as chips (when there is a choice) and the plain line about syncing. */
@Composable
private fun AccountTray(state: State, onIntent: (Intent) -> Unit) {
    val chosen = state.account ?: return
    SuiteTray(title = "Save to") {
        if (state.accounts.size > 1) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = SuiteMetrics.gutter),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                state.accounts.forEach { account ->
                    SuiteChip(
                        account.title, account == chosen, { onIntent(Intent.AccountPicked(account)) },
                        description = "Save to ${account.title}"
                    )
                }
            }
        }
        Text(
            "Saved in ${chosen.title}. Google syncs it through your phone's accounts.",
            Modifier.padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.sm),
            style = SuiteType.caption, color = SuiteTheme.colors.muted, maxLines = 3
        )
    }
}

/** The pinned bar: what is wrong (if anything) and the equal Save and Cancel pair, above the keyboard and the system bar. */
@Composable
private fun ActionBar(state: State, onIntent: (Intent) -> Unit, close: () -> Unit) {
    val colors = SuiteTheme.colors
    Column(Modifier.fillMaxWidth().background(colors.paper)) {
        SuiteLedger()
        Column(
            Modifier.fillMaxWidth().padding(horizontal = SuiteMetrics.gutter).padding(top = Spacing.md).navigationBarsPadding()
                .padding(bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            val problem = state.problem
            if (problem != null) {
                Text(
                    ContactEditorContract.problemText(problem), Modifier.fillMaxWidth(), style = SuiteType.caption, color = colors.danger,
                    textAlign = TextAlign.Center, maxLines = 2
                )
            }
            SuiteActionPair(
                SuiteAction(
                    if (state.saving) "Saving" else "Save", { onIntent(Intent.SaveTapped) }, enabled = !state.saving && !state.loading
                ),
                SuiteAction("Cancel", close)
            )
        }
    }
}
