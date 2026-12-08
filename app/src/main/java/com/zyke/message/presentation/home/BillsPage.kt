package com.zyke.message.presentation.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.bills.BillsMath
import com.zyke.message.domain.home.UpcomingItem
import com.zyke.message.domain.insights.RecurringItem
import com.zyke.message.domain.insights.RecurringListItem
import com.zyke.message.domain.insights.RefundItem
import com.zyke.message.domain.insights.Subscription
import com.zyke.message.domain.model.MerchantLogo
import com.zyke.message.domain.plan.PlanActions
import com.zyke.message.domain.plan.PlanKeys
import com.zyke.message.domain.plan.PlanKind
import com.zyke.message.domain.split.SplitShare
import com.zyke.message.domain.tour.TourAnchor
import com.zyke.message.domain.tour.TourTab
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.EmptyState
import com.zyke.message.presentation.common.LinkButton
import com.zyke.message.presentation.common.LocalBarClearance
import com.zyke.message.presentation.common.LocalContentInset
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.format.FormatCache
import com.zyke.message.presentation.home.HomeContract.Intent
import com.zyke.message.presentation.home.HomeContract.State
import com.zyke.message.presentation.home.HomeSetupContract.Intent as SetupIntent
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.MerchantChip
import com.zyke.message.presentation.messages.components.RowAmount
import com.zyke.message.presentation.messages.components.RowTile
import com.zyke.message.presentation.messages.components.mutedColor
import com.zyke.message.presentation.motion.AnimatedColumnItems
import com.zyke.message.presentation.motion.AppearVisibility
import com.zyke.message.presentation.motion.EnterGate
import com.zyke.message.presentation.motion.Motion
import com.zyke.message.presentation.motion.enterOnce
import com.zyke.message.presentation.motion.itemMotion
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.motion.rememberIsEntering
import com.zyke.message.presentation.motion.rememberMotion
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.tour.TourScroll
import com.zyke.message.presentation.tour.tourAnchor
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val REMINDERS_SHOWN = 4

/** One line of the Paid group: a bill marked as paid, or one the messages say was paid today. */
private class PaidLine(val key: String, val title: String, val caption: String, val amount: BigDecimal, val restore: (() -> Unit)?)

/** What every item of the Bills page shares: the state, the day, the way out and the plan actions. */
private class BillsCtx(
    val state: State,
    val today: LocalDate,
    val onIntent: (Intent) -> Unit,
    val gate: EnterGate,
    val planHandler: PlanActionHandler
)

/** The Due card's rows and everything that moves them: the bills left, the Paid group, the hero's sums and the mark-paid beat. */
private class BillsDue(
    val open: List<UpcomingItem>,
    val paidLines: List<PaidLine>,
    val summary: com.zyke.message.domain.bills.BillsSummary,
    /** Bills just marked paid: their rows already read as paid for the beat before they move. */
    val settling: Set<String>,
    val openKeys: Set<String>,
    val paidOpen: Boolean,
    val onTogglePaid: () -> Unit,
    val onMarkPaid: (UpcomingItem) -> Unit
)

/**
 * What is due or owed, soonest first. The hero is this month's bills (what is left to pay, a bar for what is paid); under it
 * your reminders, the Due card with its Paid group, refunds, what friends owe and what repeats. Marking a bill paid plays one
 * short beat on its row (the chip turns to "Paid" with a check), then the row moves to the Paid group and the hero updates;
 * Undo reverses all of it.
 */
@Composable
internal fun BillsPage(state: State, today: LocalDate, onIntent: (Intent) -> Unit, gate: EnterGate, onAfford: () -> Unit = {}) {
    val planHandler = rememberPlanActionHandler(onIntent)
    val merge = rememberMergeActions(state, onIntent)
    val group = rememberGroupActions(state, onIntent)
    val billsList = rememberLazyListState()
    TourScroll(TourTab.BILLS, billsList)
    val ctx = BillsCtx(state, today, onIntent, gate, planHandler)
    val due = rememberBillsDue(state, today, onIntent)

    CompositionLocalProvider(LocalContentInset provides Spacing.lg) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = billsList,
            contentPadding = PaddingValues(
                start = Spacing.lg, end = Spacing.lg, top = Spacing.lg, bottom = Spacing.lg + LocalBarClearance.current
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            val slots = SlotCounter()
            billsHeroItem(ctx, slots, due.summary)
            billsRemindersItem(ctx, slots)
            billsDueItem(ctx, slots, due)
            billsPlanAheadItem(ctx, slots, onAfford)
            billsRefundsItem(ctx, slots)
            billsOwedItem(ctx, slots)
            item(key = "friends-link") { Box(Modifier.tourAnchor(TourAnchor.BILLS_FRIENDS)) { FriendsLink(state, onIntent) } }
            billsRepeatsItem(ctx, slots, merge, group)
            item(key = "marked-paid") { PaidBillsLink(onIntent) }
        }
    }
}

/** The open bills, the Paid group and the sums, and the beat a bill plays between "Mark as paid" and moving to the Paid group. */
@Composable
private fun rememberBillsDue(state: State, today: LocalDate, onIntent: (Intent) -> Unit): BillsDue {
    val markPaid = rememberMarkPaid(onIntent, tickOnPay = false)
    val haptics = rememberHaptics()
    val motion = rememberMotion()
    val scope = rememberCoroutineScope()
    val setup = LocalHomeSetup.current
    val setupState by setup.state.collectAsState()
    val paidBills = setupState.paidBills

    val upcoming = state.upcoming
    val open = remember(upcoming) { BillsMath.sortDue(upcoming.filter { it.paidOn == null }, { it.date }, { it.amount }, { it.title }) }
    val paidToday = remember(upcoming) { upcoming.filter { it.paidOn != null } }
    val paidMarked = remember(paidBills, today) {
        BillsMath.sortPaid(paidBills.filter { BillsMath.paidThisMonth(it.markedOn, today) }, { it.markedOn }, { it.title })
    }
    val summary = remember(open, paidToday, paidMarked, today) {
        val due = open.filter { BillsMath.countsForThisMonth(it.date, today) }
        val paid = paidToday.filter { BillsMath.countsForThisMonth(it.date, today) }.map { it.paidAmount ?: it.amount } +
            paidMarked.filter { BillsMath.countsForThisMonth(it.dueDate, today) }.map { it.amount }
        BillsMath.summary(
            due = due.map { BillsMath.left(it.amount, it.partPaid) },
            paid = paid,
            partPaid = due.fold(BigDecimal.ZERO) { sum, it -> sum + (it.partPaid ?: BigDecimal.ZERO) }
        )
    }

    // Bills just marked paid: their rows already read as paid for the beat before they move. Cleared once the bill has left.
    var settling by remember { mutableStateOf(emptySet<String>()) }
    val openKeys = remember(open) { open.map { it.markedPaidKey }.toSet() }
    LaunchedEffect(openKeys) { if (settling.isNotEmpty()) settling = settling.filterTo(HashSet()) { it in openKeys } }
    val onMarkPaid: (UpcomingItem) -> Unit = { item ->
        val key = item.markedPaidKey
        if (key !in settling) {
            settling = settling + key
            haptics.tick()
            scope.launch {
                try {
                    if (!motion.reduced) delay(Motion.STANDARD_MS.toLong())
                } finally {
                    markPaid(item)
                }
            }
        }
    }

    val dayMonth = remember { FormatCache.pattern("d MMM", Locale.getDefault()) }
    val paidLines = remember(paidToday, paidMarked, today, onIntent, setup) {
        paidToday.map { PaidLine("today-${it.markedPaidKey}", it.title, "Paid today", it.paidAmount ?: it.amount, null) } +
            paidMarked.map { bill ->
                PaidLine(
                    "marked-${bill.key}", bill.title, "Was due ${dayMonth.format(bill.dueDate)} · marked ${dayMonth.format(bill.markedOn)}", bill.amount,
                    restore = {
                        onIntent(Intent.RestoreAttention(bill.key))
                        bill.attentionKey?.let { onIntent(Intent.RestoreAttention(it)) }
                        setup.onIntent(SetupIntent.RemovePaidBill(bill.key))
                    }
                )
            }
    }
    var paidOpen by rememberSaveable { mutableStateOf(false) }
    return BillsDue(open, paidLines, summary, settling, openKeys, paidOpen, { haptics.tick(); paidOpen = !paidOpen }, onMarkPaid)
}

/** The hero (this month's bills), or the one empty voice when nothing is due. */
private fun LazyListScope.billsHeroItem(c: BillsCtx, slots: SlotCounter, summary: com.zyke.message.domain.bills.BillsSummary) {
    val gate = c.gate
    val at = slots.take()
    if (summary.count > 0) {
        item(key = "bills-hero") { BillsHero(summary, gate.rememberIsEntering(at), itemMotion().enterOnce(gate, at)) }
    } else {
        item(key = "no-bills") {
            EmptyState(
                "No bills due — you're clear",
                "Nothing is due in the next 30 days. Card bills and auto-debits show up here when their messages arrive.",
                itemMotion().enterOnce(gate, at)
            )
        }
    }
}

/** Your own reminders belong with what is coming due, so the page is not bare when no bill is. */
private fun LazyListScope.billsRemindersItem(c: BillsCtx, slots: SlotCounter) {
    val state = c.state
    val onIntent = c.onIntent
    if (state.planReminders.isNotEmpty()) {
        val at = slots.take()
        item(key = "reminders") {
            BillsSection("Your reminders", itemMotion().enterOnce(c.gate, at)) {
                state.planReminders.take(REMINDERS_SHOWN).forEachIndexed { index, due ->
                    if (index > 0) RowDivider()
                    ReminderPlanRow(c, due)
                }
                if (state.planReminders.size > REMINDERS_SHOWN) LinkButton("All reminders", { onIntent(Intent.OpenReminders) })
            }
        }
    }
}

/** One reminder in "Your reminders", with its "Done" shortcut. */
@Composable
private fun ReminderPlanRow(c: BillsCtx, due: com.zyke.message.domain.reminders.ReminderDue) {
    val onIntent = c.onIntent
    val today = c.today
    val planHandler = c.planHandler
    val reminder = due.reminder
    val key = PlanKeys.reminder(reminder)
    val done = PlanExtraAction("Done", "Mark ${reminder.title} as done") {
        if (reminder.repeatsMonthly) {
            // This month's is done: it comes back the day after, for next month.
            onIntent(Intent.PlanSnooze(key, reminder.title, PlanKind.REMINDER, due.on.plusDays(1)))
            planHandler.announce("Done: ${reminder.title}") { onIntent(Intent.PlanRestore(key)) }
        } else {
            onIntent(Intent.RemoveReminder(reminder.id))
            planHandler.announce("Done: ${reminder.title}") { onIntent(Intent.SaveReminder(reminder)) }
        }
    }
    PlanItemFrame(reminder.title, key, PlanKind.REMINDER, today, planHandler, extras = listOf(done), onOpen = { onIntent(Intent.OpenReminders) }) { more ->
        val days = BillsMath.daysUntil(due.on, today)
        PlanRow(
            title = reminder.title,
            modifier = Modifier.rowTap("Open reminders") { onIntent(Intent.OpenReminders) },
            leading = { DateBadge(due.on, if (days <= 0) Danger else if (days <= 2) Warn else MaterialTheme.colorScheme.secondary) },
            caption = {
                Caption(
                    BillsMath.dueCaption(due.on, today).replaceFirst("Due ", "").replaceFirstChar { it.uppercase() } +
                        if (reminder.repeatsMonthly) " · every month" else "",
                    color = if (days < 0) Danger else mutedColor(),
                    maxLines = 2
                )
            },
            amount = reminder.amount?.let { amt -> { RowAmount(DisplayFormatters.rupees(amt), MaterialTheme.colorScheme.secondary) } },
            more = more
        )
    }
}

/** The Due card: the bills left to pay, then the Paid group. */
private fun LazyListScope.billsDueItem(c: BillsCtx, slots: SlotCounter, due: BillsDue) {
    val open = due.open
    val paidLines = due.paidLines
    if (open.isNotEmpty() || paidLines.isNotEmpty()) {
        val at = slots.take()
        item(key = "upcoming") {
            Box(Modifier.tourAnchor(TourAnchor.BILLS_DUE)) {
                BillsSection(
                    "Due", itemMotion().enterOnce(c.gate, at),
                    trailing = { Caption(if (open.isEmpty()) "All clear" else DisplayFormatters.count(open.size, "bill", "bills")) }
                ) {
                    AnimatedColumnItems(open, itemKey = { it.markedPaidKey }) { bill, index ->
                        Column {
                            if (index > 0) RowDivider()
                            DueBillRow(c, due, bill)
                        }
                    }
                    if (open.isEmpty()) Caption("Nothing left to pay. Well done.", Modifier.padding(vertical = Spacing.sm), maxLines = 2)
                    PaidGroup(due)
                }
            }
        }
    }
}

/** One bill still to pay in the Due card. */
@Composable
private fun DueBillRow(c: BillsCtx, due: BillsDue, bill: UpcomingItem) {
    val onIntent = c.onIntent
    val billKey = bill.markedPaidKey
    // A row that has left the list is one that was just paid: it keeps reading "Paid" while it closes.
    val leaving = billKey in due.settling || billKey !in due.openKeys
    val row: @Composable (@Composable () -> Unit) -> Unit = { more ->
        UpcomingRow(
            bill, c.today, onOpen = { onIntent(Intent.OpenMessage(bill.message.id)) }, onMarkPaid = due.onMarkPaid,
            more = more, settling = leaving
        ) { onIntent(Intent.OpenLink(it)) }
    }
    // Every bill stays on this tab, even an overdue one that was snoozed or dismissed (dismissed means "not in my plans", not "paid"); a snooze says so.
    val key = PlanKeys.bill(bill)
    val hide = PlanActions.hideFor(key, c.state.planActions, c.today)?.takeIf { it.isSnooze }
    PlanItemFrame(bill.title, key, PlanKind.BILL, c.today, c.planHandler, hide = hide, content = row)
}

/** The Paid group under the Due card's rows: folded to one summary row, opening to a quiet line per paid bill. */
@Composable
private fun PaidGroup(due: BillsDue) {
    val paidLines = due.paidLines
    AppearVisibility(paidLines.isNotEmpty()) {
        Column(Modifier.padding(top = Spacing.sm)) {
            RowDivider()
            val total = paidLines.fold(BigDecimal.ZERO) { sum, line -> sum + line.amount }
            PaidSummaryRow(
                paidLines.size, paidLines.joinToString(", ") { it.title }, DisplayFormatters.rupees(total), due.paidOpen,
                onToggle = due.onTogglePaid,
                modifier = Modifier.semantics { stateDescription = if (due.paidOpen) "Expanded" else "Collapsed" }
            )
            AppearVisibility(due.paidOpen) {
                AnimatedColumnItems(paidLines, itemKey = { it.key }) { line, _ ->
                    PaidLineRow(line.key, line.title, line.caption, DisplayFormatters.rupees(line.amount), line.restore)
                }
            }
        }
    }
}

/** Where the calendar, goals, reminders, the affordability check and what was found in messages live now that Home is calm. */
private fun LazyListScope.billsPlanAheadItem(c: BillsCtx, slots: SlotCounter, onAfford: () -> Unit) {
    val state = c.state
    val onIntent = c.onIntent
    val at = slots.take()
    item(key = "plan-ahead") {
        Box(Modifier.tourAnchor(TourAnchor.BILLS_PLAN)) {
            BillsSection("Plan ahead", itemMotion().enterOnce(c.gate, at)) {
                PlanAheadRow("Calendar", "Bills, reminders, trips and your own events") { onIntent(Intent.OpenAgenda) }
                RowDivider()
                PlanAheadRow("Goals", "Save towards something, a little at a time") { onIntent(Intent.OpenGoals) }
                RowDivider()
                PlanAheadRow("Reminders", "Things to do, once or every month") { onIntent(Intent.OpenReminders) }
                RowDivider()
                PlanAheadRow("Can I afford it?", "Check a purchase against what you have left") { onAfford() }
                if (state.quickAdds.isNotEmpty()) {
                    RowDivider()
                    PlanAheadRow("Found in your messages", DisplayFormatters.count(state.quickAdds.size, "thing", "things") + " to add") {
                        onIntent(Intent.OpenQuickAdds)
                    }
                }
            }
        }
    }
}

/** Refunds the messages say are on their way. */
private fun LazyListScope.billsRefundsItem(c: BillsCtx, slots: SlotCounter) {
    val state = c.state
    val onIntent = c.onIntent
    if (state.refunds.isNotEmpty()) {
        val at = slots.take()
        item(key = "refunds") {
            BillsSection("Refunds", itemMotion().enterOnce(c.gate, at)) {
                state.refunds.forEachIndexed { index, refund ->
                    if (index > 0) RowDivider()
                    RefundRow(
                        refund,
                        onReceived = {
                            onIntent(Intent.MarkRefundReceived(refund.key, c.today))
                            val undo = { onIntent(Intent.UnmarkRefundReceived(refund.key)) }
                            c.planHandler.announce("Marked ${refund.from} refund as received", undo)
                        },
                        onNotReceived = { onIntent(Intent.UnmarkRefundReceived(refund.key)) }
                    ) { onIntent(Intent.OpenMessage(refund.message.id)) }
                }
            }
        }
    }
}

/** What friends owe from split payments. */
private fun LazyListScope.billsOwedItem(c: BillsCtx, slots: SlotCounter) {
    val state = c.state
    val onIntent = c.onIntent
    if (state.owed.isNotEmpty()) {
        val at = slots.take()
        item(key = "owed") {
            BillsSection("Friends owe you", itemMotion().enterOnce(c.gate, at)) {
                state.owed.forEachIndexed { index, share ->
                    if (index > 0) RowDivider()
                    OwedRow(share, onSettle = { onIntent(Intent.SettleShare(share.split.id, share.person.name)) }) {
                        onIntent(Intent.OpenMessage(share.split.messageId))
                    }
                }
            }
        }
    }
}

/** What repeats monthly: entries and groups, already arranged by the view model; a group only folds rows, each entry still counts. */
private fun LazyListScope.billsRepeatsItem(c: BillsCtx, slots: SlotCounter, merge: MergeActions, group: GroupActions) {
    val state = c.state
    val onIntent = c.onIntent
    val recurring = state.recurringItems
    if (recurring.isNotEmpty()) {
        val at = slots.take()
        item(key = "subscriptions") {
            Box(Modifier.tourAnchor(TourAnchor.BILLS_REPEATS)) {
                BillsSection("Repeats monthly", itemMotion().enterOnce(c.gate, at)) {
                    recurring.forEachIndexed { index, listItem ->
                        androidx.compose.runtime.key(listItem.listKey) {
                            if (index > 0) RowDivider()
                            val entry: @Composable (RecurringItem, Boolean) -> Unit = { item, grouped ->
                                SubscriptionRow(
                                    item, c.today,
                                    onConfirm = { onIntent(Intent.ConfirmRecurring(item.subscription.key)) },
                                    onIgnore = { onIntent(Intent.IgnoreRecurring(item.subscription.key)) },
                                    menu = merge.menuFor(item.subscription, group.entryMenu(item.subscription, grouped))
                                ) { onIntent(Intent.OpenMessage(item.subscription.messageId)) }
                            }
                            when (listItem) {
                                is RecurringListItem.Single -> entry(listItem.item, false)
                                is RecurringListItem.Group -> BillsGroupBlock(listItem, group) { member -> entry(member, true) }
                            }
                        }
                    }
                    LinkButton("Merge duplicates, yearly cost, how to cancel", { onIntent(Intent.OpenSubscriptions) })
                }
            }
        }
    } else if (state.subscriptionOverview.lines.isNotEmpty()) {
        // Everything that repeats was cancelled or is paused: the full list is still one tap away.
        item(key = "subscriptions-link") { LinkButton("Subscriptions", { onIntent(Intent.OpenSubscriptions) }) }
    }
}

@Composable
private fun RefundRow(item: RefundItem, onReceived: () -> Unit, onNotReceived: () -> Unit, onOpen: () -> Unit) {
    val dayMonth = remember { FormatCache.pattern("d MMM", Locale.getDefault()) }
    val status = item.statusLine { dayMonth.format(it) }
    val merchant = item.message.merchant
    // A refund no bank credit could be matched to can be marked by hand; one marked by hand can be unmarked.
    val actions = when {
        item.isPending -> listOf(RowAction("Mark as received", ButtonStyle.OUTLINE, "Mark the ${item.from} refund of ${DisplayFormatters.rupees(item.amount)} as received") { onReceived() })
        item.markedReceived -> listOf(RowAction("Not received", ButtonStyle.OUTLINE, "Mark the ${item.from} refund as not received yet") { onNotReceived() })
        else -> emptyList()
    }
    PlanRow(
        title = item.from,
        modifier = Modifier.rowTap("Open details", onOpen),
        leading = { MerchantChip(merchant.logo, imageKey = merchant.imageKey, name = merchant.name, originalName = merchant.originalName, description = item.from, size = RowTile) },
        caption = { Caption(status, color = if (item.isPending) mutedColor() else MaterialTheme.colorScheme.primary, maxLines = 2) },
        amount = { RowAmount(DisplayFormatters.rupees(item.amount), MaterialTheme.colorScheme.secondary) },
        actions = actions
    )
}

@Composable
private fun OwedRow(share: SplitShare, onSettle: () -> Unit, onOpen: () -> Unit) {
    PlanRow(
        title = share.person.name,
        modifier = Modifier.rowTap("Open details", onOpen),
        leading = { MerchantChip(MerchantLogo.PERSON, name = share.person.name, description = share.person.name, size = RowTile) },
        caption = { Caption("For ${share.split.title}", maxLines = 2) },
        amount = { RowAmount(DisplayFormatters.rupees(share.person.share), MaterialTheme.colorScheme.secondary) },
        actions = listOf(RowAction("Mark as paid", ButtonStyle.OUTLINE, "Mark ${share.person.name}'s share as paid") { onSettle() })
    )
}

/** A group in the "Repeats monthly" card: the monthly sum on its header and, when opened, its entries as ordinary rows. */
@Composable
private fun BillsGroupBlock(
    item: RecurringListItem.Group<RecurringItem>,
    group: GroupActions,
    entry: @Composable (RecurringItem) -> Unit
) {
    // Closed to begin with; remembered per group, and across rotation. The chevron turns once as it opens.
    var expanded by rememberSaveable(item.group.id) { mutableStateOf(false) }
    val haptics = rememberHaptics()
    GroupHeaderRow(
        name = item.name, subtitle = item.countLabel() + " · " + item.nextDueLabel(), spokenAmounts = item.spokenTotals(),
        expanded = expanded, onToggle = { haptics.tick(); expanded = !expanded },
        picking = false, picked = false, onPick = { expanded = !expanded },
        menu = group.groupMenu(item.group, canCancel = true)
    ) {
        RowAmount(DisplayFormatters.rupees(item.monthly), MaterialTheme.colorScheme.secondary)
    }
    GroupMembers(expanded) {
        item.members.forEach { member -> androidx.compose.runtime.key(member.subscription.key) { entry(member) } }
    }
}

@Composable
private fun SubscriptionRow(
    recurring: RecurringItem,
    today: LocalDate,
    onConfirm: () -> Unit,
    onIgnore: () -> Unit,
    menu: List<MenuEntry>,
    onOpen: () -> Unit
) {
    val item: Subscription = recurring.subscription
    val name = item.fullName()
    val reference = item.reference
    PlanRow(
        title = name,
        modifier = Modifier.rowTap("Open details", onOpen),
        leading = { MerchantChip(MerchantLogo.PERSON, name = name, description = name, size = RowTile) },
        caption = {
            Caption(
                BillsMath.dueCaption(item.nextDue, today) + " · " + recurring.expectedLabel + " · paid ${item.times} months running",
                maxLines = 2
            )
            if (reference.isNotEmpty()) Caption(reference)
            Caption(if (recurring.isConfirmed) "Confirmed" else "Looks recurring — is it?")
        },
        amount = { RowAmount(DisplayFormatters.rupees(item.amount), MaterialTheme.colorScheme.secondary) },
        more = { RowMenu(name, menu) },
        actions = if (recurring.isConfirmed) emptyList() else listOf(
            RowAction("Confirm", ButtonStyle.OUTLINE, "Confirm $name repeats") { onConfirm() },
            RowAction("Not recurring", ButtonStyle.TEXT, "$name is not recurring") { onIgnore() }
        )
    )
}

/** One way into a plan page: a title, one line, and a chevron; the whole row is the button. */
@Composable
private fun PlanAheadRow(title: String, caption: String, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).rowTap("Open $title", onClick),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            com.zyke.message.presentation.messages.components.RowTitle(title)
            Caption(caption, maxLines = 2)
        }
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(com.zyke.message.R.drawable.baseline_chevron_right_24), contentDescription = null,
            modifier = Modifier.size(24.dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(mutedColor())
        )
    }
}
