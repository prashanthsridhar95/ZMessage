package com.zyke.message.presentation.home

import com.zyke.message.presentation.common.AdaptiveSheet
import com.zyke.message.presentation.format.FormatCache
import com.zyke.message.presentation.common.LocalImageStore
import com.zyke.message.domain.classification.MerchantResolver
import androidx.compose.runtime.collectAsState
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.Spacing
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import com.zyke.message.presentation.common.toggleRow
import androidx.compose.foundation.layout.size
import com.zyke.message.presentation.common.CardHeader
import com.zyke.message.presentation.common.PrivateAmount
import com.zyke.message.presentation.motion.AnimatedAmount
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.accounts.AccountKind
import com.zyke.message.presentation.common.PillSwitch
import com.zyke.message.domain.accounts.AccountActivities
import com.zyke.message.domain.accounts.AccountSummary
import com.zyke.message.domain.insights.BalanceReader
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.dashboard.components.LineTrend
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.MerchantChip
import com.zyke.message.presentation.messages.components.RowTitle
import java.time.ZoneId
import java.util.Locale

@Composable
internal fun Stat(label: String, value: String) {
    Column {
        Caption(label.uppercase())
        Text(value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
    }
}

/** One account in full: what it holds, how that has moved, this cycle's spending, the bill for a card, and its payments. */
@Composable
internal fun AccountSheet(
    account: AccountSummary,
    state: HomeContract.State,
    onPay: (String) -> Unit,
    onEdit: (String, String, AccountKind?, java.math.BigDecimal?, com.zyke.message.domain.cards.CardNetwork?) -> Unit,
    onStatementDay: (Int?) -> Unit,
    onRemove: () -> Unit,
    onProvidentFund: (Boolean) -> Unit,
    onOpenMessage: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val zone = ZoneId.systemDefault()
    val dayFormat = FormatCache.pattern("d MMM", Locale.getDefault())
    val history = remember(state.messages, account.last4) { BalanceReader.history(state.messages, zone)[account.last4].orEmpty() }
    // Activity can be read for the calendar month, or for the card's own cycle (its statement) or the pay cycle.
    var period by rememberSaveable { mutableStateOf(0) }
    val today = remember(state.now) { java.time.LocalDate.ofInstant(state.now, zone) }
    val periodStart = remember(period, today, account.statementOn, state.cycle) {
        when {
            period == 0 -> today.withDayOfMonth(1)
            account.kind == AccountKind.CREDIT_CARD && account.statementOn != null -> account.statementOn!!.plusDays(1)
            else -> state.cycle.containing(today).start
        }
    }
    val activity = remember(state.messages, account.key, periodStart, today) {
        AccountActivities.build(state.messages, account.last4, account.messagesAreCard, periodStart, today, zone)
    }
    var naming by rememberSaveable { mutableStateOf(false) }
    var editingCycle by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }

    AdaptiveSheet(account.title, onDismiss, asPage = true) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            AccountSheetIdentity(account, onEdit = { naming = true })
            AccountSheetFigure(account, dayFormat)
            AccountSheetBalanceActions(account, onFix = { naming = true }, onOpenMessage = onOpenMessage)

            RemoveAccountPicture(account)

            account.paymentLink?.let { AppButton("Pay bill", { onPay(it) }, Modifier.fillMaxWidth()) }

            if (history.size >= 2) BalanceHistoryChart(history, dayFormat)

            if (account.kind == AccountKind.CREDIT_CARD) {
                BillingCycleCard(account, onClick = { editingCycle = true }, onStatementDay = onStatementDay)
            }

            // The card's bill, next to what is not billed yet.
            if (account.kind == AccountKind.CREDIT_CARD && (account.dueAmount != null || account.unbilled != null)) {
                AccountBillCard(account, dayFormat)
            }

            // Activity for this month, or for the cycle, with its totals.
            AccountActivitySection(
                account, activity, period, { period = it }, periodStart, today, dayFormat, onOpenMessage
            )

            if (account.kind == AccountKind.BANK_ACCOUNT) ProvidentFundToggle(account, onProvidentFund)

            AppButton(
                "Not my ${if (account.isCard) "card" else "account"} — remove",
                { removing = true },
                Modifier.fillMaxWidth(),
                style = ButtonStyle.TONAL
            )
        }
    }

    if (editingCycle) {
        BillingCycleSheet(account, onStatementDay, onDismiss = { editingCycle = false })
    }
    if (removing) {
        RemoveAccountDialog(account, onRemove, onDismiss = { removing = false })
    }
    if (naming) {
        EditAccountSheet(account, onSave = { name, bank, kind, balance, network -> onEdit(name, bank, kind, balance, network); naming = false }, onDismiss = { naming = false })
    }
}

/** The account's mark, its kind and last digits, and the way to edit it. */
@Composable
private fun AccountSheetIdentity(account: AccountSummary, onEdit: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val pick = com.zyke.message.presentation.common.rememberPicturePicker(ACCOUNT_PICTURE_PREFIX + account.key, account.title)
        AccountChip(account, 48.dp, Modifier.clip(AppShapes.chip).then(if (pick != null) Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Change picture", onClick = pick) else Modifier))
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Caption("${account.kind.label} •• ${account.last4}")
        }
        AppButton("Edit", onEdit, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
    }
}

/** The headline figure (balance, latest bill or unbilled spend) with the line that says what it is as of. */
@Composable
private fun AccountSheetFigure(account: AccountSummary, dayFormat: java.time.format.DateTimeFormatter) {
    val due = account.dueDate
    val asOf = account.balanceAsOf
    Column {
        Caption(
            when {
                account.kind == AccountKind.CREDIT_CARD && account.unbilled != null -> "UNBILLED SPEND"
                account.isCard -> "LATEST BILL"
                else -> "BALANCE"
            }
        )
        // Local copy: these come from another module, so they cannot be smart-cast after a null check.
        val figure: java.math.BigDecimal? = if (account.kind == AccountKind.CREDIT_CARD && account.unbilled != null) account.unbilled else if (account.isCard) account.dueAmount else account.balance
        if (figure != null) {
            AnimatedAmount(figure, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1, fit = true)
        } else {
            PrivateAmount("—", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1, fit = true)
        }
        Caption(
            when {
                account.kind == AccountKind.CREDIT_CARD && account.unbilled != null ->
                    "spent since the ${dayFormat.format(account.statementOn!!)} statement"
                account.isCard && due != null ->
                    "due ${dayFormat.format(due)}" + (account.minimumDue?.let { " · minimum ${DisplayFormatters.rupees(it)}" } ?: "")
                !account.isCard && balanceWhy(account) != null -> balanceWhy(account)!!
                asOf != null -> "as of ${dayFormat.format(asOf)}"
                else -> "Balance not stated"
            },
            maxLines = 3
        )
    }
}

/** "Set/Fix balance" when the balance is missing or doubtful, and the way back to the message it came from. */
@Composable
private fun AccountSheetBalanceActions(account: AccountSummary, onFix: () -> Unit, onOpenMessage: (Long) -> Unit) {
    if (!account.isCard && (account.balance == null || account.adjustmentRefused || account.paymentsNotCounted > 0)) {
        AppButton(if (account.balance == null) "Set balance" else "Fix balance", onFix, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
    }
    account.balanceMessageId?.takeIf { !account.isCard }?.let { id ->
        AppButton("See the message this balance came from", { onOpenMessage(id) }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
    }
}

/** The balance's line chart, from the balances the messages stated. */
@Composable
private fun BalanceHistoryChart(
    history: List<com.zyke.message.domain.insights.AccountBalance>,
    dayFormat: java.time.format.DateTimeFormatter
) {
    Column {
        RowTitle("Balance over time")
        LineTrend(
            amounts = history.map { it.amount },
            labels = history.map { dayFormat.format(it.asOf) },
            firstLabel = dayFormat.format(history.first().asOf),
            lastLabel = dayFormat.format(history.last().asOf),
            description = "Line chart of the balance, from ${DisplayFormatters.rupees(history.first().amount)} to ${DisplayFormatters.rupees(history.last().amount)}",
            modifier = Modifier.padding(top = Spacing.sm)
        )
    }
}

/** A card's statement day, and the suggestion drawn from when its bills arrive. */
@Composable
private fun BillingCycleCard(account: AccountSummary, onClick: () -> Unit, onStatementDay: (Int?) -> Unit) {
    FintechCard(onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                CardHeader("Billing cycle")
                Text(
                    account.userCard?.statementDay?.let { "Statement on day $it" } ?: "Calendar months",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(if (account.userCard?.statementDay == null && account.suggestedStatementDay != null) "Set" else "Change", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
        }
        account.suggestedStatementDay?.let { day ->
            Row(Modifier.fillMaxWidth().padding(top = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                Caption("Your bills arrive around day $day. Use it as the statement day?", Modifier.weight(1f), maxLines = 3)
                AppButton("Use day $day", { onStatementDay(day) }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
            }
        }
    }
}

/** What the card was billed, when it falls due, the minimum, and what is not billed yet. */
@Composable
private fun AccountBillCard(account: AccountSummary, dayFormat: java.time.format.DateTimeFormatter) {
    val due = account.dueDate
    FintechCard {
        CardHeader("The bill")
        Row(Modifier.fillMaxWidth().padding(top = Spacing.xs), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("Billed", account.dueAmount?.let { DisplayFormatters.rupees(it) } ?: "—")
            Stat("Due", due?.let { dayFormat.format(it) } ?: "—")
            Stat("Minimum", account.minimumDue?.let { DisplayFormatters.rupees(it) } ?: "—")
        }
        account.paidSinceBill?.let {
            Caption("${DisplayFormatters.rupees(it)} paid since the bill came", Modifier.padding(top = Spacing.md), maxLines = 2)
        }
        account.unbilled?.let {
            HorizontalDivider(Modifier.padding(vertical = Spacing.md), color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Unbilled so far", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                Text(DisplayFormatters.rupees(it), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** The month / cycle switch, its totals, and the payments in that period. */
@Composable
private fun AccountActivitySection(
    account: AccountSummary,
    activity: com.zyke.message.domain.accounts.AccountActivity,
    period: Int,
    onPeriod: (Int) -> Unit,
    periodStart: java.time.LocalDate,
    today: java.time.LocalDate,
    dayFormat: java.time.format.DateTimeFormatter,
    onOpenMessage: (Long) -> Unit
) {
    val cycleLabel = if (account.kind == AccountKind.CREDIT_CARD && account.statementOn != null) "Card cycle" else "Pay cycle"
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        PillSwitch(listOf("This month", cycleLabel), period, onPeriod)
        FintechCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Stat("Spent", DisplayFormatters.rupees(activity.spent))
                Stat(if (account.isCard) "Credited" else "Received", DisplayFormatters.rupees(activity.received))
                Stat("Payments", activity.messages.size.toString())
            }
            Caption(
                "${dayFormat.format(periodStart)} – ${dayFormat.format(today)}",
                Modifier.padding(top = Spacing.md)
            )
        }
        if (activity.messages.isEmpty()) {
            Caption("Nothing in this period yet")
        } else {
            Column {
                RowTitle("Activity")
                activity.messages.forEachIndexed { index, message ->
                    if (index > 0) HorizontalDivider()
                    RecentRow(message, onOpen = { onOpenMessage(message.id) })
                }
            }
        }
    }
}

/** The switch that files a bank account under Investments as a provident fund. */
@Composable
private fun ProvidentFundToggle(account: AccountSummary, onProvidentFund: (Boolean) -> Unit) {
    FintechCard {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleRow(account.isProvidentFund, androidx.compose.ui.semantics.Role.Switch, onProvidentFund),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                RowTitle("Provident fund account")
                Caption("Shown under Investments, and left out of your bank total", maxLines = 2)
            }
            androidx.compose.material3.Switch(checked = account.isProvidentFund, onCheckedChange = null)
        }
    }
}

/** The form for a card's statement day of the month. */
@Composable
private fun BillingCycleSheet(account: AccountSummary, onStatementDay: (Int?) -> Unit, onDismiss: () -> Unit) {
    var day by rememberSaveable { mutableStateOf(account.userCard?.statementDay?.toString().orEmpty()) }
    com.zyke.message.presentation.common.FormSheet(
        title = "Billing cycle",
        onDismiss = onDismiss,
        primaryLabel = "Save",
        primaryEnabled = true,
        onPrimary = { onStatementDay(day.toIntOrNull()?.takeIf { it in 1..31 }); onDismiss() }
    ) {
        com.zyke.message.presentation.common.DayOfMonthField(
            "Statement day of the month", day, { day = it },
            supporting = "Leave it unset to use calendar months"
        )
    }
}

/** Asks before an account is left out of the totals. */
@Composable
private fun RemoveAccountDialog(account: AccountSummary, onRemove: () -> Unit, onDismiss: () -> Unit) {
    val haptics = rememberHaptics()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove ${account.title}?") },
        text = { Text("It will be left out of your accounts. Its messages stay in your inbox.") },
        confirmButton = {
            AppButton("Remove", { haptics.reject(); onDismiss(); onRemove() }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
        },
        dismissButton = { AppButton("Cancel", onDismiss, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT) }
    )
}

private const val ACCOUNT_PICTURE_PREFIX = "acct:"

/**
 * The account's own mark: the picture the person chose for it, else its bank's logo. It is the bank's, never the
 * name of whoever was paid in the account's latest message.
 */
@Composable
internal fun AccountChip(account: AccountSummary, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val store = LocalImageStore.current
    val keys by (store?.keysWithImage ?: kotlinx.coroutines.flow.MutableStateFlow(emptySet())).collectAsState()
    val key = ACCOUNT_PICTURE_PREFIX + account.key
    val bank = remember(account.bankLabel) { MerchantResolver().resolve(account.bankLabel.ifEmpty { account.title }) }
    MerchantChip(
        bank.logo,
        modifier = modifier,
        imageKey = key.takeIf { it in keys },
        name = bank.name,
        description = account.title,
        size = size
    )
}

/** The way back to the bank's logo, once a picture of the person's own has been chosen. */
@Composable
private fun RemoveAccountPicture(account: AccountSummary) {
    val store = LocalImageStore.current ?: return
    val keys by store.keysWithImage.collectAsState()
    val key = ACCOUNT_PICTURE_PREFIX + account.key
    if (key in keys) AppButton("Remove picture", { store.removeChosen(key) }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
}
