package com.zyke.message.presentation.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.contacts.PartialDate
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.ConfirmDialog
import com.zyke.message.presentation.common.DateField
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.common.PickField
import com.zyke.message.presentation.contacts.ContactEditorContract.Intent
import com.zyke.message.presentation.contacts.ContactEditorContract.State
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.theme.Spacing
import java.time.LocalDate

/** The create and edit form as a page: photo, name, organisation, numbers, emails, birthday, notes, and where a new contact is saved. */
@Composable
fun ContactEditorScreen(state: State, onIntent: (Intent) -> Unit) {
    AppPage(
        title = if (state.editing) "Edit contact" else "New contact",
        onBack = { onIntent(Intent.CloseTapped) },
        footer = { SaveFooter(state, onIntent) }
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xl)) {
            PhotoRow(state, onIntent)
            NameFields(state, onIntent)
            PhoneFields(state.phones, onIntent)
            EmailFields(state.emails, onIntent)
            BirthdayField(state, onIntent)
            FormField(
                "Notes", state.note, { onIntent(Intent.NoteChanged(it)) },
                singleLine = false, capitalization = KeyboardCapitalization.Sentences
            )
            if (!state.editing) AccountField(state, onIntent)
        }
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
private fun PhotoRow(state: State, onIntent: (Intent) -> Unit) {
    val name = (state.given + " " + state.family).trim().ifEmpty { "?" }
    Column(
        Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        ContactAvatar(name, state.id ?: 0L, state.hasPhoto && !state.photoChosen, 96.dp, thumbnail = false)
        AppButton(
            if (state.hasPhoto || state.photoChosen) "Change photo" else "Add photo", { onIntent(Intent.PhotoTapped) },
            style = ButtonStyle.TONAL, size = ButtonSize.COMPACT
        )
        if (state.photoChosen) Caption("The new photo is saved with the contact.", textAlign = TextAlign.Center)
    }
}

@Composable
private fun NameFields(state: State, onIntent: (Intent) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        FormField("First name", state.given, { onIntent(Intent.GivenChanged(it)) }, capitalization = KeyboardCapitalization.Words)
        FormField("Last name", state.family, { onIntent(Intent.FamilyChanged(it)) }, capitalization = KeyboardCapitalization.Words)
        FormField("Organisation", state.organization, { onIntent(Intent.OrganizationChanged(it)) },
            capitalization = KeyboardCapitalization.Words)
    }
}

@Composable
private fun BirthdayField(state: State, onIntent: (Intent) -> Unit) {
    val birthday = state.birthday
    val shown = birthday?.let { LocalDate.of(it.year ?: ContactEditorContract.YEARLESS_YEAR, it.month, it.day) }
    DateField(
        label = "Birthday", date = shown, clearable = true, placeholder = "Add a birthday",
        onPick = { picked ->
            val keepYearless = picked?.year == ContactEditorContract.YEARLESS_YEAR && birthday != null && birthday.year == null
            onIntent(Intent.BirthdayPicked(picked?.let { PartialDate(it.monthValue, it.dayOfMonth, if (keepYearless) null else it.year) }))
        }
    )
}

@Composable
private fun AccountField(state: State, onIntent: (Intent) -> Unit) {
    val accounts = state.accounts
    val chosen = state.account ?: return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (accounts.size > 1) {
            PickField(
                "Save to", accounts.map { it.title }, chosen.title,
                { picked -> accounts.firstOrNull { it.title == picked }?.let { onIntent(Intent.AccountPicked(it)) } }
            )
        }
        Caption("Saved in ${chosen.title}. Google syncs it through your phone's accounts.", maxLines = 3)
    }
}

@Composable
private fun SaveFooter(state: State, onIntent: (Intent) -> Unit) {
    val problem = state.problem
    if (problem != null) {
        Caption(
            ContactEditorContract.problemText(problem), Modifier.fillMaxWidth().padding(bottom = Spacing.xs),
            color = MaterialTheme.colorScheme.error, maxLines = 2, textAlign = TextAlign.Center
        )
    }
    AppButton(
        if (state.saving) "Saving" else "Save", { onIntent(Intent.SaveTapped) }, Modifier.fillMaxWidth().heightIn(min = 52.dp),
        enabled = !state.saving && !state.loading
    )
}
