package com.zyke.message.presentation.contacts

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.contacts.EmailKind
import com.zyke.message.domain.contacts.PhoneKind
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.contacts.ContactEditorContract.EmailField
import com.zyke.message.presentation.contacts.ContactEditorContract.Intent
import com.zyke.message.presentation.contacts.ContactEditorContract.PhoneField
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteChip
import com.zyke.message.presentation.suite.SuiteGlyphButton
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

private val FieldMinHeight = 56.dp
private const val NOTE_LINES = 5

/**
 * One field of the editor, drawn on a tray row: its label in the quiet line above, what is typed below in the body text, the hint while it is empty,
 * and an optional [trailing] control (Remove). Label and text are one element for a screen reader. The tray gives the field its surface: no outline.
 */
@Composable
internal fun EditorField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    imeAction: ImeAction = ImeAction.Next,
    singleLine: Boolean = true,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = SuiteTheme.colors
    val end = if (trailing == null) SuiteMetrics.gutter else Spacing.xs
    Row(
        modifier.fillMaxWidth().heightIn(min = FieldMinHeight).padding(start = SuiteMetrics.gutter, end = end),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(vertical = Spacing.sm).semantics(mergeDescendants = true) { }) {
            Text(label, style = SuiteType.caption, color = colors.muted, maxLines = 1)
            if (value.isEmpty() && placeholder != null) Text(placeholder, style = SuiteType.body, color = colors.muted, maxLines = 1)
            BasicTextField(
                value = value, onValueChange = onChange, modifier = Modifier.fillMaxWidth(), singleLine = singleLine,
                maxLines = if (singleLine) 1 else NOTE_LINES, textStyle = SuiteType.body.copy(color = colors.ink),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(capitalization = capitalization, keyboardType = keyboardType, imeAction = imeAction)
            )
        }
        trailing?.invoke()
    }
}

/** The kinds of a number or an address as one row of single-choice chips (Mobile, Home, Work, ...), scrolling sideways when they do not fit. */
@Composable
private fun <T> KindChips(kinds: List<T>, selected: T, name: (T) -> String, what: String, onPick: (T) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = SuiteMetrics.gutter),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        kinds.forEach { kind -> SuiteChip(name(kind), kind == selected, { onPick(kind) }, description = "$what: ${name(kind)}") }
    }
}

@Composable
private fun RemoveButton(what: String, onClick: () -> Unit) = SuiteGlyphButton(R.drawable.baseline_close_24, "Remove $what", onClick)

/** The numbers: a tray row each with its field, a Remove once there is more than one (or something typed), and the kind as chips; then "Add number". */
@Composable
internal fun PhoneFields(phones: List<PhoneField>, onIntent: (Intent) -> Unit) {
    SuiteTray(title = "Phone") {
        phones.forEachIndexed { index, field ->
            if (index > 0) SuiteLedger(inset = SuiteMetrics.gutter)
            val removable = phones.size > 1 || field.number.isNotEmpty()
            EditorField(
                "Phone", field.number, { onIntent(Intent.PhoneChanged(index, it)) }, keyboardType = KeyboardType.Phone,
                placeholder = "+91 98765 43210",
                trailing = if (removable) ({ RemoveButton("number ${index + 1}") { onIntent(Intent.PhoneRemoved(index)) } }) else null
            )
            KindChips(PhoneKind.entries, field.kind, { ContactFormat.phoneKind(it) }, "Kind of number ${index + 1}") {
                onIntent(Intent.PhoneKindChanged(index, it))
            }
        }
        SuiteActionButton(
            "Add number", { onIntent(Intent.PhoneAdded) }, Modifier.padding(horizontal = Spacing.sm), icon = SuiteIcons.Add,
            style = SuiteActionStyle.Quiet
        )
    }
}

/** The email addresses, laid out like [PhoneFields]. */
@Composable
internal fun EmailFields(emails: List<EmailField>, onIntent: (Intent) -> Unit) {
    SuiteTray(title = "Email") {
        emails.forEachIndexed { index, field ->
            if (index > 0) SuiteLedger(inset = SuiteMetrics.gutter)
            val removable = emails.size > 1 || field.address.isNotEmpty()
            EditorField(
                "Email", field.address, { onIntent(Intent.EmailChanged(index, it)) }, keyboardType = KeyboardType.Email,
                placeholder = "name@example.com",
                trailing = if (removable) ({ RemoveButton("email ${index + 1}") { onIntent(Intent.EmailRemoved(index)) } }) else null
            )
            KindChips(EmailKind.entries, field.kind, { ContactFormat.emailKind(it) }, "Kind of email ${index + 1}") {
                onIntent(Intent.EmailKindChanged(index, it))
            }
        }
        SuiteActionButton(
            "Add email", { onIntent(Intent.EmailAdded) }, Modifier.padding(horizontal = Spacing.sm), icon = SuiteIcons.Add,
            style = SuiteActionStyle.Quiet
        )
    }
}
