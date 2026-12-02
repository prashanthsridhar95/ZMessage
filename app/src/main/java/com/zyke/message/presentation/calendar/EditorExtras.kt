package com.zyke.message.presentation.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.calendar.EventAvailability
import com.zyke.message.domain.calendar.EventVisibility
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteChip
import com.zyke.message.presentation.suite.SuiteExpand
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

private val SwatchSize = 32.dp

/** The event colours: the calendar's own (null) and eleven that Google Calendar also offers. */
private val EventColors = listOf(
    0xFFD50000, 0xFFE67C73, 0xFFF4511E, 0xFFF6BF26, 0xFF33B679, 0xFF0B8043, 0xFF039BE5, 0xFF3F51B5, 0xFF7986CB, 0xFF8E24AA, 0xFF616161
).map { it.toInt() }

/** What the typed words were understood as, one chip each; they open and close with the field (instant when motion is reduced). */
@Composable
internal fun QuickChips(preview: String?) {
    SuiteExpand(preview != null) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            preview?.split(", ")?.forEach { part -> SuiteChip(part, true, {}, description = "Understood: $part") }
        }
    }
}

/** Busy or free, who can see it, its colour and the people to invite. */
@Composable
internal fun MoreOptions(form: EditorState, calendarColor: Color, edit: (EditorIntent) -> Unit) {
    SuiteTray(title = "More") {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            ChipRow("Show me as") {
                listOf(EventAvailability.BUSY to "Busy", EventAvailability.FREE to "Free").forEach { (value, label) ->
                    SuiteChip(label, form.availability == value, { edit(EditorIntent.AvailabilityChanged(value)) })
                }
            }
            ChipRow("Visibility") {
                EventVisibility.entries.forEach { value ->
                    SuiteChip(value.label, form.visibility == value, { edit(EditorIntent.VisibilityChanged(value)) })
                }
            }
            ColorRow(form.colorArgb, calendarColor, edit)
            if (form.isNew) GuestsField(form, edit)
        }
    }
}

@Composable
private fun ChipRow(title: String, chips: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(title, style = SuiteType.caption, color = SuiteTheme.colors.muted)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            chips()
        }
    }
}

@Composable
private fun ColorRow(current: Int?, calendarColor: Color, edit: (EditorIntent) -> Unit) {
    ChipRow("Colour") {
        Swatch(calendarColor, current == null, "The calendar's colour") { edit(EditorIntent.ColorChosen(null)) }
        EventColors.forEach { argb -> Swatch(Color(argb), current == argb, "Colour") { edit(EditorIntent.ColorChosen(argb)) } }
    }
}

@Composable
private fun Swatch(color: Color, selected: Boolean, label: String, onClick: () -> Unit) {
    val ring = if (selected) Modifier.border(3.dp, SuiteTheme.colors.ink, CircleShape) else Modifier
    Box(
        Modifier.size(SwatchSize).then(ring).clip(CircleShape).background(color)
            .tappable(onClick, role = Role.RadioButton, onClickLabel = label)
            .semantics {
                contentDescription = label
                this.selected = selected
                role = Role.RadioButton
            }
    )
}

@Composable
private fun GuestsField(form: EditorState, edit: (EditorIntent) -> Unit) {
    var typed by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        form.guests.forEach { email ->
            SuiteChip(email, true, { edit(EditorIntent.GuestRemoved(email)) }, description = "Remove guest $email")
        }
        FormField(
            "Guests", typed, { typed = it }, placeholder = "name@example.com", keyboardType = KeyboardType.Email,
            supporting = "Invited when you save. Your calendar's account sends the invitation.", imeAction = ImeAction.Done
        )
        if (typed.isNotBlank()) {
            SuiteActionButton(
                "Add guest", { edit(EditorIntent.GuestAdded(typed)); typed = "" }, Modifier.fillMaxWidth(),
                style = SuiteActionStyle.Secondary
            )
        }
    }
}
