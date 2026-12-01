package com.zyke.message.presentation.home

import com.zyke.message.presentation.common.AppBottomSheet
import com.zyke.message.presentation.common.AppButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.dashboard.CategoryTotal
import com.zyke.message.presentation.AppTab
import com.zyke.message.presentation.dashboard.components.ShareBar
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.home.HomeContract.Intent
import com.zyke.message.presentation.home.HomeContract.State
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.FeedActions
import com.zyke.message.presentation.messages.components.MessageDetailSheet
import com.zyke.message.presentation.messages.components.mutedColor
import java.time.LocalDate
import kotlinx.coroutines.launch
import java.time.ZoneId

/** Opened by tapping any item: the message in full, or a budget's detail. */
@Composable
internal fun HomeSheets(state: State, actions: FeedActions, onIntent: (Intent) -> Unit, onNavigate: (AppTab) -> Unit) {
    state.detail?.let { detail ->
        MessageDetailSheet(
            item = detail,
            isPinned = detail.id in state.userState.pinnedIds,
            isArchived = detail.id in state.userState.archivedIds,
            inConversation = false,
            actions = actions,
            onMoreFromSender = {
                onIntent(Intent.CloseMessage)
                onNavigate(AppTab.INBOX)
            },
            onDismiss = { onIntent(Intent.CloseMessage) },
            related = remember(detail.id, state.messages) { com.zyke.message.domain.ledger.PaymentGroups.of(state.messages).followersOf(detail.id) }
        )
    }

    val account = state.accounts.accounts.firstOrNull { it.key == state.openAccountKey }
    if (account != null) {
        AccountSheet(
            account = account,
            state = state,
            onPay = { onIntent(Intent.OpenLink(it)) },
            onEdit = { name, bank, kind, balance, network -> onIntent(Intent.EditAccount(account.key, name, bank, kind, balance, network)) },
            onStatementDay = { onIntent(Intent.SetStatementDay(account.key, it)) },
            onRemove = { onIntent(Intent.RemoveAccount(account.key)) },
            onProvidentFund = { onIntent(Intent.SetProvidentFund(account.key, it)) },
            onOpenMessage = { onIntent(Intent.OpenMessage(it)) },
            onDismiss = { onIntent(Intent.CloseAccount) }
        )
    }

    if (state.showGoals) {
        PlanPage("Goals", { onIntent(Intent.CloseGoals) }) {
            GoalsContent(
                goals = state.goals,
                onSave = { onIntent(Intent.SaveGoal(it)) },
                onRemove = { onIntent(Intent.RemoveGoal(it)) }
            )
        }
    }

    if (state.showAgenda) {
        CalendarPage(
            messages = state.messages, reminders = state.reminderList, events = state.events, goals = state.goalList, plan = state.plan,
            now = state.now,
            onSaveEvent = { onIntent(Intent.SaveEvent(it)) },
            onRemoveEvent = { onIntent(Intent.RemoveEvent(it)) },
            onOpenMessage = { onIntent(Intent.OpenMessage(it)) },
            onDismiss = { onIntent(Intent.CloseAgenda) }
        )
    }

    if (state.showSubscriptions) SubscriptionsPage(state, onIntent) { onIntent(Intent.CloseSubscriptions) }

    if (state.showReminders) {
        PlanPage("Reminders", { onIntent(Intent.CloseReminders) }) {
            RemindersContent(
                reminders = state.reminders, today = LocalDate.ofInstant(state.now, ZoneId.systemDefault()),
                onSave = { onIntent(Intent.SaveReminder(it)) }, onRemove = { onIntent(Intent.RemoveReminder(it)) }
            )
        }
    }

    state.messages.firstOrNull { it.id == state.journeyMessageId }?.let { trip ->
        JourneySheet(
            message = trip,
            onOpenMessage = { onIntent(Intent.CloseJourney); onIntent(Intent.OpenMessage(trip.id)) },
            onDismiss = { onIntent(Intent.CloseJourney) }
        )
    }

    if (state.showCodes) {
        CodesSheet(state, onCopy = { id, code -> onIntent(Intent.CopyOtp(id, code)) }, onDismiss = { onIntent(Intent.CloseCodes) })
    }

    // The scope outlives the sheet, so the Undo snackbar still shows once the sheet has closed.
    val dailySnackbar = com.zyke.message.presentation.common.LocalAppSnackbar.current
    val dailyScope = androidx.compose.runtime.rememberCoroutineScope()
    if (state.adjustingDaily) {
        val before = state.dailyOverride
        val undo: (String) -> Unit = { message ->
            dailyScope.launch {
                val result = dailySnackbar.showSnackbar(message, actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Long)
                if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                    onIntent(if (before != null) Intent.SetDailyBudget(before) else Intent.ResetDailyBudget)
                }
            }
        }
        AdjustDailySheet(
            current = state.daily, suggestion = state.dailySuggestion,
            onSave = { onIntent(Intent.SetDailyBudget(it)); undo("Daily budget changed") },
            onReset = { onIntent(Intent.ResetDailyBudget); undo("Back to the suggested daily budget") },
            onDismiss = { onIntent(Intent.CloseAdjustDaily) }
        )
    }

    val calendarOffset = state.calendarOffset
    val daily = state.daily
    if (calendarOffset != null && daily != null) {
        BudgetCalendarSheet(
            messages = state.messages, daily = daily, cycle = state.cycle, planned = state.plan.items, offset = calendarOffset, now = state.now,
            onShift = { onIntent(Intent.ShiftCalendar(it)) }, onDismiss = { onIntent(Intent.CloseCalendar) }
        )
    }

    if (state.showQuickAdds) {
        QuickAddSheet(
            items = state.quickAdds,
            onAdd = { onIntent(Intent.AddQuick(it)) },
            onDismissItem = { onIntent(Intent.DismissQuick(it)) },
            onDismiss = { onIntent(Intent.CloseQuickAdds) }
        )
    }

    state.splitting?.let { message ->
        SplitDialog(
            message = message,
            onSave = { onIntent(Intent.SaveSplit(it)) },
            onDismiss = { onIntent(Intent.CancelSplit) }
        )
    }

    state.budgetDetail?.let { category ->
        val item = state.budgetStatus.firstOrNull { it.category == category }
        if (item != null) {
            BudgetSheet(
                item = item,
                onOpenMoney = {
                    onIntent(Intent.CloseBudget)
                    onNavigate(AppTab.MONEY)
                },
                onDismiss = { onIntent(Intent.CloseBudget) }
            )
        }
    }
}

@Composable
private fun BudgetSheet(item: CategoryTotal, onOpenMoney: () -> Unit, onDismiss: () -> Unit) {
    val budget = item.budget ?: return
    val used = item.usedFraction ?: 0.0
    val over = used > 1.0
    val remaining = item.remaining ?: budget

    AppBottomSheet(onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(item.category.displayString, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Caption("Monthly budget")
            Text(
                "${DisplayFormatters.rupees(item.total)} of ${DisplayFormatters.rupees(budget)}",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            ShareBar(
                used.toFloat(),
                color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
            Caption(
                (if (over) "${DisplayFormatters.rupees(remaining.negate())} over budget" else "${DisplayFormatters.rupees(remaining)} left") +
                    " · ${DisplayFormatters.count(item.count, "payment", "payments")} this month",
                color = if (over) MaterialTheme.colorScheme.error else mutedColor()
            )
            AppButton("See where it went", onOpenMoney, Modifier.fillMaxWidth())
        }
    }
}
