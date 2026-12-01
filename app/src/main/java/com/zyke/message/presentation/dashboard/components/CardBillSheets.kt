package com.zyke.message.presentation.dashboard.components

import com.zyke.message.presentation.common.AdaptiveSheet
import com.zyke.message.presentation.format.FormatCache
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.zyke.message.presentation.common.AppButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.dashboard.BillEntry
import com.zyke.message.domain.cards.CardCycles
import com.zyke.message.domain.model.CardType
import com.zyke.message.domain.dashboard.CardBills
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.RowTitle
import com.zyke.message.presentation.messages.components.mutedColor
import com.zyke.message.domain.calendar.PlanOverlay
import com.zyke.message.domain.suite.AppSuiteNavigator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** How a card has been used: a bar per statement, oldest to newest, the bill to pay, and every statement listed. */
@Composable
internal fun CardBillSheet(
    bills: CardBills,
    today: LocalDate,
    onPay: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val dayFmt = FormatCache.pattern("dd MMM", Locale.getDefault())
    val all = listOf(bills.latest) + bills.earlier
    val oldestFirst = all.sortedBy { it.epochMillis }
    val latest = bills.latest
    val previous = bills.earlier.firstOrNull()
    val due = latest.dueDate

    AdaptiveSheet(bills.label, onDismiss, asPage = true) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Caption(
                    if (due != null) DisplayFormatters.dueLabel(due, today) else "Statement · ${dayFmt.format(statementDate(latest))}",
                    color = if (due != null && !due.isBefore(today) && DisplayFormatters.isUrgent(due, today)) {
                        MaterialTheme.colorScheme.error
                    } else {
                        mutedColor()
                    }
                )
            }

            Column {
                Text(
                    DisplayFormatters.rupees(latest.amount),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                latest.minimumDue?.let { Caption("Minimum ${DisplayFormatters.rupees(it)}") }
                if (previous != null) {
                    val change = latest.amount.subtract(previous.amount)
                    val direction = when {
                        change.signum() > 0 -> "Up ${DisplayFormatters.rupees(change)}"
                        change.signum() < 0 -> "Down ${DisplayFormatters.rupees(change.negate())}"
                        else -> "Same"
                    }
                    Caption("$direction from the previous statement")
                }
            }

            val payLink = latest.paymentLink
            if (payLink != null) {
                AppButton("Pay bill", { onPay(payLink) }, Modifier.fillMaxWidth())
            }
            if (due != null && !due.isBefore(today)) {
                AppButton(
                    "Add to calendar", { AppSuiteNavigator.open(PlanOverlay.billDueLink(bills.label, due, ZoneId.systemDefault())) },
                    Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE
                )
            }

            if (oldestFirst.size > 1) {
                Column {
                    RowTitle("Usage trend")
                    CardBillTrend(oldestFirst, dayFmt, Modifier.padding(top = 8.dp))
                }
            } else {
                Caption("Needs two statements")
            }

            if (bills.earlier.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RowTitle("Earlier statements")
                    bills.earlier.forEach { bill -> EarlierBill(bill, dayFmt) }
                }
            }
        }
    }
}

@Composable
private fun CardBillTrend(statements: List<BillEntry>, dayFmt: DateTimeFormatter, modifier: Modifier = Modifier) {
    LineTrend(
        amounts = statements.map { it.amount },
        labels = statements.map { dayFmt.format(statementDate(it)) },
        firstLabel = dayFmt.format(statementDate(statements.first())),
        lastLabel = dayFmt.format(statementDate(statements.last())),
        description = "Line chart of statement amounts. " +
            statements.joinToString(", ") { "${dayFmt.format(statementDate(it))} ${DisplayFormatters.rupees(it.amount)}" },
        modifier = modifier
    )
}

@Composable
private fun EarlierBill(bill: BillEntry, dayFmt: DateTimeFormatter) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Caption(
            "Statement ${dayFmt.format(statementDate(bill))}",
            Modifier.weight(1f),
            color = MaterialTheme.colorScheme.secondary
        )
        MoneyText(bill.amount, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.secondary)
    }
}

private fun statementDate(bill: BillEntry): LocalDate =
    Instant.ofEpochMilli(bill.epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()

/** One card or account: what this cycle has cost against the one before, the trend over the cycles, and each cycle. */
@Composable
internal fun CardCycleSheet(entry: CardCycles, onDismiss: () -> Unit) {
    val dayFmt = FormatCache.pattern("d MMM", Locale.getDefault())
    val inWord = if (entry.card.type == CardType.ACCOUNT) "received" else "paid"
    val oldestFirst = entry.cycles.sortedBy { it.start }
    val current = entry.cycles.firstOrNull { it.isCurrent } ?: entry.cycles.firstOrNull()
    val previous = entry.cycles.firstOrNull { it !== current }

    AdaptiveSheet(entry.card.label, onDismiss, asPage = true) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Caption(entry.card.statementDay?.let { "Statement on day $it" } ?: "Calendar months")
            }

            if (current != null) {
                Column {
                    Text(
                        DisplayFormatters.rupees(current.spent),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Caption("Spent ${dayFmt.format(current.start)} – ${dayFmt.format(current.end)}${if (current.isCurrent) " · now" else ""}")
                    if (current.paid.signum() > 0) Caption("${inWord.replaceFirstChar { it.uppercase() }} ${DisplayFormatters.rupees(current.paid)}")
                    if (previous != null) {
                        val change = current.spent.subtract(previous.spent)
                        val direction = when {
                            change.signum() > 0 -> "Up ${DisplayFormatters.rupees(change)}"
                            change.signum() < 0 -> "Down ${DisplayFormatters.rupees(change.negate())}"
                            else -> "Same"
                        }
                        Caption("$direction from the previous cycle")
                    }
                }
            }

            if (oldestFirst.size > 1) {
                Column {
                    RowTitle("Usage trend")
                    LineTrend(
                        amounts = oldestFirst.map { it.spent },
                        labels = oldestFirst.map { dayFmt.format(it.start) },
                        firstLabel = dayFmt.format(oldestFirst.first().start),
                        lastLabel = dayFmt.format(oldestFirst.last().start),
                        description = "Line chart of spending by cycle. " +
                            oldestFirst.joinToString(", ") { "${dayFmt.format(it.start)} ${DisplayFormatters.rupees(it.spent)}" },
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            } else {
                Caption("Needs two cycles")
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RowTitle("Cycles")
                entry.cycles.forEach { cycle ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Caption(
                                "${dayFmt.format(cycle.start)} – ${dayFmt.format(cycle.end)}" + if (cycle.isCurrent) " · now" else "",
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Caption(
                                buildString {
                                    append(plural(cycle.spendCount, "payment", "payments"))
                                    if (cycle.paid.signum() > 0) append(" · $inWord ${DisplayFormatters.rupees(cycle.paid)}")
                                }
                            )
                        }
                        MoneyText(cycle.spent, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }
    }
}
