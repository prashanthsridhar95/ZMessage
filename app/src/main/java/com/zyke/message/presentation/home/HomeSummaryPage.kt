package com.zyke.message.presentation.home

import com.zyke.message.domain.tour.TourAnchor
import com.zyke.message.domain.bills.BillsMath
import com.zyke.message.domain.home.FocusBill
import com.zyke.message.domain.home.FocusCode
import com.zyke.message.domain.home.FocusTrip
import com.zyke.message.domain.home.HomeFocus
import com.zyke.message.domain.home.HomeLayout
import com.zyke.message.domain.home.HomeSection
import com.zyke.message.presentation.common.CardHeader
import com.zyke.message.presentation.motion.EnterGate
import com.zyke.message.presentation.motion.enterOnce
import com.zyke.message.presentation.motion.itemMotion
import com.zyke.message.presentation.motion.rememberIsEntering
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.domain.tour.TourTab
import com.zyke.message.presentation.tour.TourScroll
import com.zyke.message.presentation.tour.tourAnchor
import com.zyke.message.domain.life.LifeKind
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.fullWidthClickable
import com.zyke.message.presentation.common.LocalContentInset
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import com.zyke.message.domain.life.AgendaItem
import com.zyke.message.presentation.messages.components.whenLabel
import com.zyke.message.domain.reminders.Reminder
import com.zyke.message.domain.plan.PlanKeys
import com.zyke.message.domain.plan.PlanKind
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.home.UpcomingKind
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.presentation.AppTab
import com.zyke.message.presentation.home.HomeContract.Intent
import com.zyke.message.presentation.home.HomeContract.State
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.MerchantChip
import java.time.LocalDate
import com.zyke.message.domain.insights.Nudge
import com.zyke.message.domain.home.FocusPick
import androidx.compose.foundation.lazy.LazyListScope
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.home.UpcomingItem

/** What Home's summary page can open over itself, handed up to [HomeContent]. */
internal class SummaryActions(
    val onOpenMarkets: () -> Unit,
    val onOpenReview: () -> Unit,
    val onOpenTriage: (quiet: Boolean, stack: String?) -> Unit,
    val onOpenAutoCleared: () -> Unit,
    val onDeckSettings: () -> Unit,
    val onAfford: () -> Unit,
    val onCustomize: () -> Unit
)

/** What every item of the summary page shares: the state, the day, the layout, and the ways out. */
internal class SummaryCtx(
    val state: State,
    val today: LocalDate,
    val layout: HomeLayout,
    val onIntent: (Intent) -> Unit,
    val onNavigate: (AppTab) -> Unit,
    val gate: EnterGate,
    val actions: SummaryActions
)

/** Hands out the entrance slots in the order the items are added (the first eight enter in a stagger, once: see enterOnce). */
internal class SlotCounter {
    private var next = 0

    fun take(): Int = next++

    /** Several slots for one item; the first of them. */
    fun reserve(count: Int): Int {
        val first = next
        next += count
        return first
    }
}

/** What the Today card is drawn from: the pick, the codes, the clock, the trips, the bills still to pay and the nudge. */
internal class SummaryToday(
    val pick: androidx.compose.runtime.State<FocusPick>,
    val codes: androidx.compose.runtime.State<List<ClassifiedMessage>>,
    val now: androidx.compose.runtime.State<Long>,
    val flights: com.zyke.message.presentation.flights.FlightsToday,
    val trains: com.zyke.message.presentation.trains.TrainsToday,
    val bills: Map<String, FocusBillView>,
    val nudge: Nudge?,
    val onMore: () -> Unit
)

/**
 * Home is calm: the balance, the one thing that matters today, today's budget as one line, the deck, the last three payments and a
 * footer. Everything else is behind Customize Home (see [HomeLayout]) or on another tab (Bills, Plan ahead). Six keyed items in the
 * default layout.
 */
@Composable
internal fun SummaryPage(
    state: State, today: LocalDate, layout: HomeLayout, onIntent: (Intent) -> Unit, onNavigate: (AppTab) -> Unit, gate: EnterGate,
    summaryList: androidx.compose.foundation.lazy.LazyListState, bottomReserve: androidx.compose.ui.unit.Dp, onOpenMarkets: () -> Unit,
    onOpenReview: () -> Unit, onOpenTriage: (quiet: Boolean, stack: String?) -> Unit, onOpenAutoCleared: () -> Unit, onDeckSettings: () -> Unit,
    onAfford: () -> Unit, onCustomize: () -> Unit
) {
    val marketWatchOn = com.zyke.message.presentation.markets.marketsEnabled()
    val deck = remember(state.deck, state.triageHidden) { state.shownDeck }
    val markPaid = rememberMarkPaid(onIntent)
    val markOverduePaid = rememberMarkOverduePaid(onIntent)
    val planHandler = rememberPlanActionHandler(onIntent)
    // Deposits maturing within the same two weeks as the rest of the agenda; dismissed or snoozed like any plan item (only when Goals and reminders is on).
    val maturities = if (layout.shows(HomeSection.GOALS)) com.zyke.message.presentation.investments.rememberMaturitiesAhead(state.planActions, today) else emptyList()
    // The clock ticks every second, but only the code card needs to see it: Home itself changes only when a code appears or runs out.
    val now = rememberNowState()
    val otps = remember(state.messages, state.userState.archivedIds) { otpCandidates(state) }
    val codes = remember(otps) { derivedStateOf(structuralEqualityPolicy()) { freshCodes(otps, now.value) } }

    val tourBanner = com.zyke.message.presentation.tour.rememberTourBannerVisible()
    // Flights on their day of travel: worked out here, asked about once each time Home comes to the front.
    val flightsToday = com.zyke.message.presentation.flights.rememberFlightsToday(state.flights, state.userState.dismissedAttention)
    val trainsToday = com.zyke.message.presentation.trains.rememberTrainsToday(state.trains, state.userState.dismissedAttention)
    val trips = rememberTripSheetState()
    CompositionLocalProvider(LocalContentInset provides Spacing.xl) {
        TripSheets(trips, flightsToday, trainsToday)

        val billViews = focusBillViews(state, markPaid, markOverduePaid)
        val pick = rememberFocusPick(billViews, flightsToday, trainsToday, otps, today, now)
        val onMore: () -> Unit = {
            if (layout.shows(HomeSection.DECK) && deck.toGo > 0) onOpenTriage(false, null) else onNavigate(AppTab.BILLS)
        }
        val todayCard = SummaryToday(pick, codes, now, flightsToday, trainsToday, billViews, state.nudges.firstOrNull(), onMore)
        // The deck is always there while it is switched on (with nothing to do it is one quiet "All caught up" row); the review stays when it is off.
        val showDeckSection = layout.shows(HomeSection.DECK) || state.review.count > 0
        val messagesById = remember(state.messages) { state.messages.associateBy { it.id } }
        val actions = SummaryActions(onOpenMarkets, onOpenReview, onOpenTriage, onOpenAutoCleared, onDeckSettings, onAfford, onCustomize)
        val ctx = SummaryCtx(state, today, layout, onIntent, onNavigate, gate, actions)

        TourScroll(TourTab.HOME, summaryList)
        LazyColumn(
            Modifier.fillMaxSize(),
            state = summaryList,
            contentPadding = PaddingValues(start = Spacing.xl, top = Spacing.sm, end = Spacing.xl, bottom = bottomReserve),
            // One rhythm: 16 dp between blocks (24 before the deck and recent activity), 20 dp gutters. The first eight blocks enter in a stagger, once (see enterOnce);
            // a block that comes or goes later fades and the rest close the gap (itemMotion).
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            val slots = SlotCounter()
            summaryTopItems(ctx, slots, marketWatchOn, tourBanner)
            summaryBalanceItem(ctx, slots)
            summaryFocusItem(ctx, slots, todayCard, trips)
            summaryBudgetItem(ctx, slots)
            if (showDeckSection) summaryDeckItem(ctx, slots, deck, messagesById)
            summaryShortcutsItem(ctx, slots)
            summaryPlansItem(ctx, slots, maturities, planHandler)
            summaryQuickAddsItem(ctx, slots)
            summaryActivityItem(ctx, slots)
            item(key = "footer") { HomeFooter(onCustomize, Modifier.tourAnchor(TourAnchor.HOME_CUSTOMIZE)) }
        }
    }
}

/** What the Today card can show: bills still to pay (upcoming, then overdue), keyed the way the pick names them. */
private fun focusBillViews(
    state: State,
    markPaid: (UpcomingItem) -> Unit,
    markOverduePaid: (com.zyke.message.domain.ledger.OverdueBill) -> Unit
): Map<String, FocusBillView> {
    val billViews = HashMap<String, FocusBillView>()
    state.planUpcoming.filter { it.paidOn == null }.forEach { item ->
        billViews[item.markedPaidKey] = FocusBillView(
            item.title, if (item.kind == UpcomingKind.CARD_BILL) "Bill" else "Auto-debit", item.date, BillsMath.left(item.amount, item.partPaid),
            item.message, item.paymentLink, onMarkPaid = { markPaid(item) }
        )
    }
    state.review.bills.forEach { bill ->
        billViews.putIfAbsent(
            bill.markedPaidKey,
            FocusBillView(bill.label, "Bill", bill.dueDate, bill.amount, bill.message, null, onMarkPaid = { markOverduePaid(bill) })
        )
    }
    return billViews
}

/** The one thing that matters now, chosen from the trips, the fresh codes and the bills; it changes as the clock passes a code's life. */
@Composable
private fun rememberFocusPick(
    billViews: Map<String, FocusBillView>,
    flights: com.zyke.message.presentation.flights.FlightsToday,
    trains: com.zyke.message.presentation.trains.TrainsToday,
    otps: List<ClassifiedMessage>,
    today: LocalDate,
    now: androidx.compose.runtime.State<Long>
): androidx.compose.runtime.State<FocusPick> {
    val tripFocus = flights.flights.map { FocusTrip(it.key, false, departureMillis(it.departure)) } +
        trains.trains.map { FocusTrip(it.key, true, departureMillis(it.departure)) }
    val billFocus = billViews.map { (key, view) -> FocusBill(key, view.date, view.amount) }
    val codeFocus = otps.map { FocusCode(it.id, it.message.date) }
    return remember(tripFocus, billFocus, codeFocus, today) {
        derivedStateOf(structuralEqualityPolicy()) { HomeFocus.pick(now.value, today, tripFocus, codeFocus, billFocus) }
    }
}

/** When a trip leaves, as the milliseconds into its day that [FocusTrip] orders by; a trip with no time sorts last. */
private fun departureMillis(departure: java.time.LocalTime?): Long = departure?.toSecondOfDay()?.toLong()?.times(1000L) ?: Long.MAX_VALUE

/** The Market strip is the very first item, above everything (including the balance): one slim ticker line, nothing else. */
private fun LazyListScope.summaryTopItems(c: SummaryCtx, slots: SlotCounter, marketWatchOn: Boolean, tourBanner: Boolean) {
    val layout = c.layout
    val gate = c.gate
    if (layout.shows(HomeSection.MARKET) && marketWatchOn) {
        val at = slots.take()
        item(key = "market") {
            Box(itemMotion().enterOnce(gate, at)) { com.zyke.message.presentation.markets.MarketStrip(c.actions.onOpenMarkets) }
        }
    }
    if (tourBanner) {
        val at = slots.take()
        item(key = "tour-banner") { Box(itemMotion().enterOnce(gate, at)) { com.zyke.message.presentation.tour.TourBanner() } }
    }
    if (c.state.isBlank) {
        // Nothing to show yet: say so gently, and what will appear.
        val at = slots.take()
        item(key = "blank") {
            com.zyke.message.presentation.common.EmptyState(
                "Nothing here yet",
                "Your balances, bills and spending appear here as messages from your bank arrive.",
                itemMotion().enterOnce(gate, at),
                icon = R.drawable.ic_wallet_24
            )
        }
    }
}

/** The one hero: the balance, alone. */
private fun LazyListScope.summaryBalanceItem(c: SummaryCtx, slots: SlotCounter) {
    val gate = c.gate
    val at = slots.take()
    item(key = "balance") {
        val intro = gate.rememberIsEntering(at)
        Box(itemMotion().enterOnce(gate, at).tourAnchor(TourAnchor.HOME_BALANCE)) {
            HomeBalanceHero(c.state.accounts, intro = intro) { c.onNavigate(AppTab.ACCOUNTS) }
        }
    }
}

/** The Today card: the one thing that matters now. */
private fun LazyListScope.summaryFocusItem(c: SummaryCtx, slots: SlotCounter, today: SummaryToday, trips: TripSheetState) {
    val onIntent = c.onIntent
    if (!c.state.isBlank) {
        val at = slots.take()
        item(key = "focus") {
            TodayCard(
                pick = today.pick.value, today = c.today, codes = today.codes.value, nowMillis = today.now.value, flights = today.flights,
                trains = today.trains, bills = today.bills, nudge = today.nudge,
                onCopy = { message, code -> onIntent(Intent.CopyOtp(message.id, code)) },
                onAllCodes = { onIntent(Intent.OpenCodes) },
                onOpenFlight = { trips.flightOpen = it }, onOpenTrain = { trips.trainOpen = it },
                onDismissTrip = { onIntent(Intent.DismissAttention(it, forever = true)) },
                onAddTrip = { trips.tripChoice = true },
                onPay = { onIntent(Intent.OpenLink(it)) },
                onOpenMessage = { onIntent(Intent.OpenMessage(it)) },
                onMore = today.onMore,
                modifier = itemMotion().enterOnce(c.gate, at).tourAnchor(TourAnchor.HOME_TODAY)
            )
        }
    }
}

/** Today's budget as one line. */
private fun LazyListScope.summaryBudgetItem(c: SummaryCtx, slots: SlotCounter) {
    val layout = c.layout
    val onIntent = c.onIntent
    if (layout.shows(HomeSection.BUDGET) && !c.state.isBlank) {
        val at = slots.take()
        item(key = "today") {
            val intro = c.gate.rememberIsEntering(at)
            TodayBudgetRow(
                c.state.daily, onOpen = { onIntent(Intent.OpenCalendar) }, onAdjust = { onIntent(Intent.OpenAdjustDaily) }, intro = intro,
                modifier = itemMotion().enterOnce(c.gate, at).tourAnchor(TourAnchor.HOME_BUDGET)
            )
        }
    }
}

/** The deck: what is new, sorted into a few stacks. The review row sits under it, and stays when the deck is switched off. */
private fun LazyListScope.summaryDeckItem(
    c: SummaryCtx,
    slots: SlotCounter,
    deck: com.zyke.message.domain.triage.TriageDeck,
    messagesById: Map<Long, ClassifiedMessage>
) {
    val actions = c.actions
    val at = slots.reserve(deckSlots(deck))
    item(key = "deck") {
        val intro = c.gate.rememberIsEntering(at)
        Box(itemMotion().padding(top = Spacing.sm).tourAnchor(TourAnchor.HOME_DECK)) {
            DeckSection(
                deck, messagesById, c.gate, at, intro, showDeck = c.layout.shows(HomeSection.DECK), reviewCount = c.state.review.count,
                onIntent = c.onIntent, onOpen = actions.onOpenTriage, onOpenAutoCleared = actions.onOpenAutoCleared,
                onOpenReview = actions.onOpenReview, onSettings = actions.onDeckSettings
            )
        }
    }
}

/** Four shortcuts in two rows of two, each a page of its own. */
private fun LazyListScope.summaryShortcutsItem(c: SummaryCtx, slots: SlotCounter) {
    val layout = c.layout
    val onIntent = c.onIntent
    if (layout.shows(HomeSection.SHORTCUTS)) {
        val at = slots.take()
        item(key = "plan-tiles") {
            Column(itemMotion().enterOnce(c.gate, at), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    ShortcutTile("Calendar", R.drawable.baseline_event_24, Modifier.weight(1f)) { onIntent(Intent.OpenAgenda) }
                    ShortcutTile("Goals", R.drawable.ic_goal_24, Modifier.weight(1f)) { onIntent(Intent.OpenGoals) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    ShortcutTile("Reminders", R.drawable.ic_reminder_24, Modifier.weight(1f)) { onIntent(Intent.OpenReminders) }
                    ShortcutTile("Can I afford it?", R.drawable.ic_afford_24, Modifier.weight(1f)) { c.actions.onAfford() }
                }
            }
        }
    }
}

/** The plans card: deposits maturing, then what is ahead in the messages. */
private fun LazyListScope.summaryPlansItem(
    c: SummaryCtx,
    slots: SlotCounter,
    maturities: List<com.zyke.message.domain.investments.Maturity>,
    planHandler: PlanActionHandler
) {
    val layout = c.layout
    val state = c.state
    if (layout.shows(HomeSection.GOALS) && (state.planAgenda.isNotEmpty() || maturities.isNotEmpty())) {
        val at = slots.take()
        item(key = "plans") {
            FintechCard(itemMotion().enterOnce(c.gate, at)) {
                CardHeader("Plans")
                maturities.forEachIndexed { index, maturity ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    val open = { com.zyke.message.presentation.investments.InvestmentRequests.pending.value = com.zyke.message.presentation.investments.InvestmentRequest(maturity.holding.id) }
                    val key = com.zyke.message.domain.plan.PlanKeys.maturity(maturity)
                    PlanItemFrame(maturity.holding.name, key, PlanKind.AGENDA, c.today, planHandler, onOpen = open) { more ->
                        com.zyke.message.presentation.investments.MaturityRow(maturity, open, more)
                    }
                }
                state.planAgenda.take(MAX_PLANS).forEachIndexed { index, agendaItem ->
                    if (index > 0 || maturities.isNotEmpty()) HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    AgendaPlanRow(c, agendaItem, planHandler)
                }
            }
        }
    }
}

/** One thing ahead in the plans card, with its "Remind" shortcut. */
@Composable
private fun AgendaPlanRow(c: SummaryCtx, agendaItem: AgendaItem, planHandler: PlanActionHandler) {
    val state = c.state
    val onIntent = c.onIntent
    val today = c.today
    // A trip opens as its own scene; anything else shows the message.
    val open = { onIntent(if (agendaItem.kind == LifeKind.TRAVEL) Intent.OpenJourney(agendaItem.message.id) else Intent.OpenMessage(agendaItem.message.id)) }
    val remindOn = agendaItem.date ?: today.plusDays(1)
    val hasReminder = state.reminderList.any { it.title == agendaItem.title && it.date == remindOn }
    val extras = if (hasReminder) emptyList() else listOf(
        PlanExtraAction("Remind", "Remind me about ${agendaItem.title}") {
            val reminder = Reminder(java.util.UUID.randomUUID().toString(), agendaItem.title, null, remindOn)
            onIntent(Intent.SaveReminder(reminder))
            planHandler.announce("Reminder set for ${agendaItem.title}") { onIntent(Intent.RemoveReminder(reminder.id)) }
        }
    )
    PlanItemFrame(agendaItem.title, PlanKeys.agenda(agendaItem), PlanKind.AGENDA, today, planHandler, onOpen = open, extras = extras) { more ->
        AgendaRow(agendaItem, today, open, more)
    }
}

/** The prompt to file what was found in the messages. */
private fun LazyListScope.summaryQuickAddsItem(c: SummaryCtx, slots: SlotCounter) {
    val layout = c.layout
    val state = c.state
    if (layout.shows(HomeSection.QUICK_ADDS) && state.quickAdds.isNotEmpty()) {
        val at = slots.take()
        item(key = "quickadds") {
            FintechCard(itemMotion().enterOnce(c.gate, at)) { QuickAddsPrompt(state.quickAdds.size) { c.onIntent(Intent.OpenQuickAdds) } }
        }
    }
}

/** The last few payments, and the way to all of them. */
private fun LazyListScope.summaryActivityItem(c: SummaryCtx, slots: SlotCounter) {
    val layout = c.layout
    val state = c.state
    if (layout.shows(HomeSection.ACTIVITY) && state.recent.isNotEmpty()) {
        val at = slots.take()
        item(key = "activity") {
            RecentActivity(
                state.recent.take(MAX_RECENT_ACTIVITY),
                onOpen = { c.onIntent(Intent.OpenMessage(it)) }, onSeeAll = { c.onNavigate(AppTab.INBOX) },
                modifier = itemMotion().padding(top = Spacing.sm).enterOnce(c.gate, at)
            )
        }
    }
}

private const val MAX_PLANS = 4
private const val MAX_RECENT_ACTIVITY = 3

/** One thing ahead: an order on its way, a trip, an appointment or a renewal. Tap for the message. */
@Composable
private fun AgendaRow(item: AgendaItem, today: LocalDate, onOpen: () -> Unit, more: (@Composable () -> Unit)? = null) {
    val life = item.message.content as MessageContent.Life
    val date = item.date
    val soon = date != null && date <= today.plusDays(2)
    PlanRow(
        title = item.title,
        modifier = Modifier.fullWidthClickable(onClickLabel = "Open details", onClick = onOpen),
        leading = {
            MerchantChip(
                item.message.merchant.logo, imageKey = item.message.merchant.imageKey, name = item.message.merchant.name, originalName = item.message.merchant.originalName,
                description = item.title, size = 44.dp
            )
        },
        caption = { Caption("${item.kind.label} \u00B7 ${item.status}", maxLines = 2) },
        amount = {
            Text(
                text = date?.let { whenLabel(it, life, today) } ?: "On the way",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (soon) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                maxLines = 1
            )
        },
        more = more
    )
}
