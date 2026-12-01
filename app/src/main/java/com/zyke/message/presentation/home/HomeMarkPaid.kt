package com.zyke.message.presentation.home

import com.zyke.message.presentation.home.HomeSetupContract.Intent as SetupIntent
import androidx.compose.runtime.Composable
import com.zyke.message.domain.home.UpcomingItem
import com.zyke.message.presentation.home.HomeContract.Intent
import java.time.LocalDate
import kotlinx.coroutines.launch

/** The person says it is paid: the bill goes from the list and the attention strip, and a tap on Undo brings it back. */
@Composable
internal fun rememberMarkPaid(onIntent: (Intent) -> Unit, tickOnPay: Boolean = true): (UpcomingItem) -> Unit {
    val snackbar = com.zyke.message.presentation.common.LocalAppSnackbar.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val setup = LocalHomeSetup.current
    val tick = com.zyke.message.presentation.common.rememberTick()
    return { item ->
        if (tickOnPay) tick()
        setup.onIntent(SetupIntent.RecordPaidBill(com.zyke.message.domain.home.PaidBill.from(item, LocalDate.now())))
        onIntent(Intent.DismissAttention(item.markedPaidKey, forever = true))
        item.attentionKey?.let { onIntent(Intent.DismissAttention(it, forever = true)) }
        scope.launch {
            val result = snackbar.showSnackbar("Marked ${item.title} as paid", actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Long)
            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                tick()
                onIntent(Intent.RestoreAttention(item.markedPaidKey))
                item.attentionKey?.let { onIntent(Intent.RestoreAttention(it)) }
                setup.onIntent(SetupIntent.RemovePaidBill(item.markedPaidKey))
            }
        }
    }
}

/** The person says an overdue bill was paid: it leaves Home's Today card and the review list, and Undo brings it back. */
@Composable
internal fun rememberMarkOverduePaid(onIntent: (Intent) -> Unit): (com.zyke.message.domain.ledger.OverdueBill) -> Unit {
    val snackbar = com.zyke.message.presentation.common.LocalAppSnackbar.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val tick = com.zyke.message.presentation.common.rememberTick()
    return { bill ->
        tick()
        onIntent(Intent.DismissAttention(bill.markedPaidKey, forever = true))
        onIntent(Intent.DismissAttention(bill.attentionKey, forever = true))
        scope.launch {
            val result = snackbar.showSnackbar("Marked ${bill.label} as paid", actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Long)
            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                tick()
                onIntent(Intent.RestoreAttention(bill.markedPaidKey))
                onIntent(Intent.RestoreAttention(bill.attentionKey))
            }
        }
    }
}
