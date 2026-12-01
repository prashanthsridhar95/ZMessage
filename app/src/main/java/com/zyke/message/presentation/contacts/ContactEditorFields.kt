package com.zyke.message.presentation.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.zyke.message.domain.contacts.EmailKind
import com.zyke.message.domain.contacts.PhoneKind
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.common.PickField
import com.zyke.message.presentation.common.ResponsiveRow
import com.zyke.message.presentation.contacts.ContactEditorContract.EmailField
import com.zyke.message.presentation.contacts.ContactEditorContract.Intent
import com.zyke.message.presentation.contacts.ContactEditorContract.PhoneField
import com.zyke.message.presentation.theme.Spacing

/** The phone numbers of the form: a field and a type each, "Remove" once there is more than one, and "Add number". */
@Composable
internal fun PhoneFields(phones: List<PhoneField>, onIntent: (Intent) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        phones.forEachIndexed { index, field ->
            FormField(
                "Phone", field.number, { onIntent(Intent.PhoneChanged(index, it)) },
                keyboardType = KeyboardType.Phone, placeholder = "+91 98765 43210"
            )
            ResponsiveRow(spacing = Spacing.sm) {
                PickField(
                    "Type", PhoneKind.entries.map { ContactFormat.phoneKind(it) }, ContactFormat.phoneKind(field.kind),
                    { picked -> pickPhoneKind(picked)?.let { kind -> onIntent(Intent.PhoneKindChanged(index, kind)) } },
                    Modifier.cell()
                )
                if (phones.size > 1 || field.number.isNotEmpty()) {
                    AppButton("Remove", { onIntent(Intent.PhoneRemoved(index)) }, Modifier.cell(), style = ButtonStyle.TEXT,
                        size = ButtonSize.COMPACT)
                }
            }
        }
        AppButton("Add number", { onIntent(Intent.PhoneAdded) }, style = ButtonStyle.TONAL, size = ButtonSize.COMPACT)
    }
}

/** The email addresses of the form, laid out like [PhoneFields]. */
@Composable
internal fun EmailFields(emails: List<EmailField>, onIntent: (Intent) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        emails.forEachIndexed { index, field ->
            FormField(
                "Email", field.address, { onIntent(Intent.EmailChanged(index, it)) }, keyboardType = KeyboardType.Email,
                placeholder = "name@example.com", imeAction = ImeAction.Next
            )
            ResponsiveRow(spacing = Spacing.sm) {
                PickField(
                    "Type", EmailKind.entries.map { ContactFormat.emailKind(it) }, ContactFormat.emailKind(field.kind),
                    { picked -> pickEmailKind(picked)?.let { kind -> onIntent(Intent.EmailKindChanged(index, kind)) } },
                    Modifier.cell()
                )
                if (emails.size > 1 || field.address.isNotEmpty()) {
                    AppButton("Remove", { onIntent(Intent.EmailRemoved(index)) }, Modifier.cell(), style = ButtonStyle.TEXT,
                        size = ButtonSize.COMPACT)
                }
            }
        }
        AppButton("Add email", { onIntent(Intent.EmailAdded) }, style = ButtonStyle.TONAL, size = ButtonSize.COMPACT)
    }
}

private fun pickPhoneKind(label: String): PhoneKind? = PhoneKind.entries.firstOrNull { ContactFormat.phoneKind(it) == label }

private fun pickEmailKind(label: String): EmailKind? = EmailKind.entries.firstOrNull { ContactFormat.emailKind(it) == label }
