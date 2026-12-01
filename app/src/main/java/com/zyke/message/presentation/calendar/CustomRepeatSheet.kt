package com.zyke.message.presentation.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.zyke.message.domain.calendar.Recurrence
import com.zyke.message.domain.calendar.RepeatFrequency
import com.zyke.message.domain.calendar.RepeatRule
import com.zyke.message.presentation.common.AdaptiveSheet
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ChipOption
import com.zyke.message.presentation.common.Chips
import com.zyke.message.presentation.common.DateField
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.common.FormGroup
import com.zyke.message.presentation.theme.Spacing
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private const val MAX_INTERVAL = 99
private const val MAX_COUNT = 999
private const val WEEK_DAYS = 7
private const val ENDS_NEVER = 0
private const val ENDS_ON = 1
private const val ENDS_AFTER = 2

/**
 * The repeat pattern builder, limited to what calendars commonly need: every N days, weeks, months or years; on which weekdays; on the
 * day of the month or on "the second Tuesday"; and when it stops (never, on a date, after some times). Anything else stays as it was.
 */
@Composable
internal fun CustomRepeatSheet(initial: RepeatRule?, start: LocalDate, onDone: (RepeatRule) -> Unit, onDismiss: () -> Unit) {
    var rule by remember { mutableStateOf(initial ?: RepeatRule(RepeatFrequency.WEEKLY, days = setOf(start.dayOfWeek))) }
    var interval by remember { mutableStateOf(rule.interval.toString()) }
    var ends by remember { mutableStateOf(if (rule.until != null) ENDS_ON else if (rule.count != null) ENDS_AFTER else ENDS_NEVER) }
    AdaptiveSheet(
        title = "Repeat", onDismiss = onDismiss, autoPage = false,
        footer = {
            AppButton("Done", { onDone(rule) }, Modifier.fillMaxWidth().padding(Spacing.lg))
        }
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            FormField(
                "Every", interval,
                { text ->
                    interval = text.filter { it.isDigit() }.take(2)
                    interval.toIntOrNull()?.coerceIn(1, MAX_INTERVAL)?.let { rule = rule.copy(interval = it) }
                },
                keyboardType = KeyboardType.Number, supporting = Recurrence.summary(rule)
            )
            FrequencyChips(rule, start) { rule = it }
            when (rule.frequency) {
                RepeatFrequency.WEEKLY -> WeekdayChips(rule) { rule = it }
                RepeatFrequency.MONTHLY -> MonthlyChips(rule, start) { rule = it }
                else -> Unit
            }
            EndsSection(rule, ends, start, { ends = it }) { rule = it }
        }
    }
}

@Composable
private fun FrequencyChips(rule: RepeatRule, start: LocalDate, onChange: (RepeatRule) -> Unit) {
    val names = listOf("Days", "Weeks", "Months", "Years")
    FormGroup("Repeats") {
        Chips(RepeatFrequency.entries.mapIndexed { i, f -> ChipOption(names[i], f == rule.frequency) }, { index ->
            val frequency = RepeatFrequency.entries[index]
            onChange(
                rule.copy(
                    frequency = frequency,
                    days = if (frequency == RepeatFrequency.WEEKLY) setOf(start.dayOfWeek) else emptySet(),
                    monthDay = if (frequency == RepeatFrequency.MONTHLY) start.dayOfMonth else null, nth = null
                )
            )
        })
    }
}

@Composable
private fun WeekdayChips(rule: RepeatRule, onChange: (RepeatRule) -> Unit) {
    val days = DayOfWeek.entries
    FormGroup("On") {
        Chips(days.map { ChipOption(it.getDisplayName(TextStyle.SHORT, Locale.getDefault()), it in rule.days) }, { index ->
            val day = days[index]
            val next = if (day in rule.days) rule.days - day else rule.days + day
            if (next.isNotEmpty() && next.size <= WEEK_DAYS) onChange(rule.copy(days = next))
        })
    }
}

@Composable
private fun MonthlyChips(rule: RepeatRule, start: LocalDate, onChange: (RepeatRule) -> Unit) {
    val nth = (start.dayOfMonth - 1) / WEEK_DAYS + 1
    val isLast = start.plusDays(WEEK_DAYS.toLong()).month != start.month
    val weekday = start.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    val options = listOf(
        "On day ${start.dayOfMonth}" to rule.copy(monthDay = start.dayOfMonth, nth = null, days = emptySet()),
        "On the ${Recurrence.ordinal(nth)} $weekday" to rule.copy(monthDay = null, nth = nth, days = setOf(start.dayOfWeek))
    ) + if (isLast) listOf("On the last $weekday" to rule.copy(monthDay = null, nth = -1, days = setOf(start.dayOfWeek))) else emptyList()
    FormGroup("On") {
        Chips(options.map { (label, candidate) -> ChipOption(label, candidate.monthDay == rule.monthDay && candidate.nth == rule.nth) },
            { onChange(options[it].second) })
    }
}

@Composable
private fun EndsSection(rule: RepeatRule, ends: Int, start: LocalDate, onEnds: (Int) -> Unit, onChange: (RepeatRule) -> Unit) {
    FormGroup("Ends") {
        Chips(listOf("Never", "On a day", "After").mapIndexed { i, label -> ChipOption(label, i == ends) }, { index ->
            onEnds(index)
            onChange(
                when (index) {
                    ENDS_ON -> rule.copy(until = rule.until ?: start.plusMonths(1), count = null)
                    ENDS_AFTER -> rule.copy(until = null, count = rule.count ?: 10)
                    else -> rule.copy(until = null, count = null)
                }
            )
        })
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            if (ends == ENDS_ON) DateField("Last day", rule.until, { date -> date?.let { onChange(rule.copy(until = maxOf(it, start))) } })
            if (ends == ENDS_AFTER) {
                FormField(
                    "Number of times", (rule.count ?: 1).toString(),
                    { text -> text.filter { it.isDigit() }.take(3).toIntOrNull()?.coerceIn(1,
                        MAX_COUNT)?.let { onChange(rule.copy(count = it)) } },
                    keyboardType = KeyboardType.Number
                )
            }
        }
    }
}
