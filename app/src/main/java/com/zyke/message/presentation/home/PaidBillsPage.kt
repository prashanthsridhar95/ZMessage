package com.zyke.message.presentation.home

import com.zyke.message.presentation.home.HomeSetupContract.Intent as SetupIntent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.zyke.message.domain.home.PaidBill
import com.zyke.message.presentation.common.EmptyState
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.LinkButton
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.home.HomeContract.Intent

/**
 * A link at the foot of the Bills page to the bills the person marked as paid, each with a Restore that puts the bill
 * back in the list. Shows nothing until a bill has been marked.
 */
@Composable
internal fun PaidBillsLink(onIntent: (Intent) -> Unit) {
    val setup = LocalHomeSetup.current
    val saved by setup.state.collectAsState()
    val bills = saved.paidBills
    var open by rememberSaveable { mutableStateOf(false) }
    if (bills.isNotEmpty()) LinkButton("Marked as paid (${bills.size})", { open = true })
    if (open) {
        PlanPage("Marked as paid", { open = false }) {
            if (bills.isEmpty()) {
                EmptyState("Nothing marked as paid", "A bill you mark as paid is listed here, so you can bring it back if you marked it by mistake.")
            }
            bills.forEach { bill ->
                PaidBillCard(bill) {
                    onIntent(Intent.RestoreAttention(bill.key))
                    bill.attentionKey?.let { onIntent(Intent.RestoreAttention(it)) }
                    setup.onIntent(SetupIntent.RemovePaidBill(bill.key))
                }
            }
        }
    }
}

@Composable
private fun PaidBillCard(bill: PaidBill, onRestore: () -> Unit) {
    val dayMonth = remember { com.zyke.message.presentation.format.FormatCache.pattern("d MMM", java.util.Locale.getDefault()) }
    FintechCard {
        PaidBillRow(
            title = bill.title,
            caption = "Due ${dayMonth.format(bill.dueDate)} \u00B7 marked paid ${dayMonth.format(bill.markedOn)}",
            amountText = DisplayFormatters.rupees(bill.amount),
            onRestore = onRestore
        )
    }
}
