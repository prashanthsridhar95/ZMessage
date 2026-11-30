package com.zyke.message.presentation.home

import com.zyke.message.domain.reminders.Reminders
import com.zyke.message.domain.goals.Goals
import com.zyke.message.domain.accounts.Accounts
import com.zyke.message.domain.cycle.CycleRule
import com.zyke.message.domain.dashboard.DashboardBuilder
import com.zyke.message.domain.dashboard.DashboardQuery
import com.zyke.message.domain.feed.AttentionBuilder
import com.zyke.message.domain.flight.FlightTracker
import com.zyke.message.domain.home.UpcomingBuilder
import com.zyke.message.domain.dashboard.SpendingLimits
import com.zyke.message.domain.budget.DailyBudgets
import com.zyke.message.domain.insights.BalanceReader
import com.zyke.message.domain.plan.PlanInsightsBuilder
import com.zyke.message.domain.plan.QuickAdd
import com.zyke.message.domain.plan.QuickAdds
import com.zyke.message.domain.insights.LowBalance
import com.zyke.message.domain.insights.PaceNudges
import com.zyke.message.domain.insights.RefundTracker
import com.zyke.message.domain.insights.SpendAlerts
import com.zyke.message.domain.insights.Subscriptions
import com.zyke.message.domain.split.SplitInsights
import com.zyke.message.domain.life.LifeAgenda
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.presentation.home.HomeContract.State
import java.time.Clock
import com.zyke.message.domain.plan.PlanActions
import com.zyke.message.domain.plan.PlanKeys
import java.time.LocalDate
import kotlinx.coroutines.async

/**
 * Works out everything Home shows that is derived from the inbox and the person's settings (the deck, the Today card, the cards, plan
 * ahead, subscriptions, the review queue and the rest), away from the main thread. A pure function of the [State] it is given: the parts
 * that read the same inputs as the last time are not worked out again (see [PartMemo]).
 */
internal class HomeDerivation(
    private val clock: Clock,
    private val deriveContext: kotlin.coroutines.CoroutineContext,
    /** Asked, at once and without waiting, for clearer lines for the cards whose summary is only the start of the text. */
    private val aiSummaries: com.zyke.message.domain.ai.AiSummarySource
) {
    private val memos = com.zyke.message.presentation.mvi.PartMemo()

    suspend fun derive(updated: State): State.() -> State {
        if (!updated.hasLoaded) return { this }
        val started = System.nanoTime()
        memos.begin()
        val patch = deriveNow(updated)
        val total = (System.nanoTime() - started) / 1_000_000
        com.zyke.message.domain.diag.AppLog.d("home") { "state rebuilt in $total ms (${updated.messages.size} messages, ${memos.recomputed} of ${memos.size} parts recomputed)" }
        if (total > SLOW_REBUILD_MS) {
            // Names and times only, never any message text.
            com.zyke.message.domain.diag.AppLog.d("home") {
                "slowest parts: " + memos.slowest(SLOWEST_PARTS_LOGGED)
            }
        }
        return patch
    }

    private suspend fun deriveNow(updated: State): State.() -> State {
        run {
            val zone = clock.zone
            val today = LocalDate.ofInstant(updated.now, zone)
            val now = updated.now
            val msgs = updated.messages
            val us = updated.userState
            // Nothing archived (the usual case): the very same list, so everything keyed on it and every cache of it is shared.
            val live = memo("live", msgs, us.archivedIds) { if (us.archivedIds.isEmpty()) msgs else msgs.filter { it.id !in us.archivedIds } }
            // A merged group has the primary's state throughout: a stale mark on a member must not read as a charge after cancelling.
            val cancelledSubs = memo("cancelledEffective", updated.cancelledSubs, updated.recurringMerges) {
                com.zyke.message.domain.insights.RecurringMerges.harmonize(updated.cancelledSubs, updated.recurringMerges)
            }
            val cycle = memo("cycle", updated.plan, msgs, now) { CycleRule.resolve(updated.plan, msgs, now, zone) }
            // The parts that read only the messages and the person's settings are independent pure functions of them:
            // worked out side by side, one task each (the default dispatcher keeps that to the number of cores).
            val parts = kotlinx.coroutines.coroutineScope {
                fun <T> part(work: () -> T) = async(deriveContext) { com.zyke.message.domain.device.AppTier.bounded(work) }
                val dashboard = part {
                    memo("dashboard", msgs, updated.budgets, cycle, now) {
                        DashboardBuilder.build(msgs, DashboardQuery(), now, zone, updated.budgets, cycle)
                    }
                }
                val limits = part {
                    memo("limits", live, updated.budgets, updated.dailyBudgets, updated.budgetAdjustments, now, cycle) {
                        SpendingLimits.build(live, updated.budgets, updated.dailyBudgets, now, zone, cycle, updated.budgetAdjustments)
                    }
                }
                val balances = part { memo("balances", live) { BalanceReader.latest(live, zone) } }
                val insights = part {
                    memo("insights", updated.plan, live, now, cycle) { PlanInsightsBuilder.build(updated.plan, live, now, zone, cycle) }
                }
                val accounts = part {
                    memo("accounts", live, updated.cards, now, cycle, updated.hiddenAccounts, updated.pfAccountKeys, updated.accountOverrides) {
                        Accounts.build(live, updated.cards, now, zone, cycle, updated.hiddenAccounts, updated.pfAccountKeys, updated.accountOverrides)
                    }
                }
                val quickAdds = part {
                    memo("quickAdds", live, updated.plan, updated.cards, us.dismissedAttention, now, updated.budgets, updated.recurringMerges) {
                        QuickAdds.find(live, updated.plan, updated.cards, us.dismissedAttention, now, zone, updated.budgets, updated.recurringMerges)
                    }
                }
                val attention = part {
                    memo("attention", live, us.dismissedAttention, now, us.dismissedAt) {
                        AttentionBuilder.build(AttentionBuilder.eligible(live), us.dismissedAttention, now, zone, us.dismissedAt)
                    }
                }
                val flights = part {
                    // Airline texts of the last year, merged into flights; only those within a day of today are kept.
                    memo("flights", live, today) {
                        FlightTracker.bookings(live.map { com.zyke.message.domain.flight.FlightSms(it.message.body, it.message.date) }, now, zone)
                            .filter { kotlin.math.abs(it.date.toEpochDay() - today.toEpochDay()) <= 1 }
                    }
                }
                val trains = part {
                    // Railway texts of the last year, merged into journeys; only those within a day of today are kept.
                    memo("trains", live, today) {
                        com.zyke.message.domain.train.TrainTracker.bookings(live.map { com.zyke.message.domain.train.TrainSms(it.message.body, it.message.date) }, now)
                            .filter { kotlin.math.abs(it.date.toEpochDay() - today.toEpochDay()) <= 1 }
                    }
                }
                val upcoming = part {
                    memo("upcoming", msgs, now, us.dismissedAttention) {
                        UpcomingBuilder.build(msgs, today, includePaidToday = true, zone = zone, markedPaid = us.dismissedAttention)
                    }
                }
                val review = part {
                    memo("review", live, updated.asides, now, us.dismissedAttention, cancelledSubs) {
                        com.zyke.message.domain.ledger.ReviewQueues.build(live, updated.asides, zone, now, us.dismissedAttention, cancelledSubs)
                    }
                }
                val providentFund = part { memo("pf", live) { com.zyke.message.domain.pf.ProvidentFunds.find(live, zone) } }
                val refunds = part { memo("refunds", live, now, updated.receivedRefunds) { RefundTracker.build(live, now, zone, updated.receivedRefunds) } }
                val owed = part { memo("owed", updated.splits, msgs) { SplitInsights.build(updated.splits, msgs, zone).filter { !it.settled } } }
                val subscriptions = part { memo("subs", live, now) { Subscriptions.find(live, now, zone) } }
                val recent = part { memo("recent", live) {
                    // One payment, one row: a message that repeats a payment in this list is inside that payment's row.
                    val groups = com.zyke.message.domain.ledger.PaymentGroups.of(live)
                    live.filter { it.content is MessageContent.Transaction && !groups.isFollower(it.id) }.take(RECENT_COUNT)
                } }
                val alerts = part { memo("alerts", live, now) { SpendAlerts.find(live, now.toEpochMilli()) } }
                val agenda = part { memo("agenda", live, now) { LifeAgenda.build(live.filter { !it.isPromotional }, today, zone) } }
                val unread = part { memo("unread", live, us.readIds) { live.count { !it.message.isRead && it.id !in us.readIds } } }
                Parts(
                    dashboard.await(), limits.await(), balances.await(), insights.await(), accounts.await(), quickAdds.await(),
                    attention.await(), flights.await(), trains.await(), upcoming.await(), review.await(), providentFund.await(), refunds.await(), owed.await(),
                    subscriptions.await(), recent.await(), alerts.await(), agenda.await(), unread.await()
                )
            }
            val dashboard = parts.dashboard
            val limits = parts.limits
            val balances = parts.balances
            val insights = parts.insights
            val accounts = parts.accounts
            val quickAdds = parts.quickAdds
            val attention = parts.attention
            val flights = parts.flights
            val trains = parts.trains
            val upcoming = parts.upcoming
            val review = parts.review
            val providentFund = parts.providentFund
            val refunds = parts.refunds
            val owed = parts.owed
            // The one place merges are applied: everything below (and the screens) sees each merged payment once.
            val subsMerged = memo("subsMerged", parts.subscriptions, updated.recurringMerges) {
                com.zyke.message.domain.insights.RecurringMerges.apply(parts.subscriptions, updated.recurringMerges)
            }
            // The person's own names go on after the merges (an entry's key is the merged entry's key), so lists, sheets,
            // hints and spoken labels all read the same title. Groups are NOT applied here: they only arrange rows below.
            val subscriptions = memo("subsNamed", subsMerged, updated.recurringNames) {
                com.zyke.message.domain.insights.RecurringNames.apply(subsMerged, updated.recurringNames)
            }
            val mergeSuggestions = memo("mergeSuggestions", subscriptions, updated.mergeDismissed) {
                com.zyke.message.domain.insights.MergeSuggestions.find(subscriptions, updated.mergeDismissed)
            }
            val groupSuggestions = memo("groupSuggestions", subscriptions, updated.recurringGroups, updated.groupDismissed) {
                com.zyke.message.domain.insights.RecurringGroups.suggest(subscriptions, updated.recurringGroups, updated.groupDismissed)
            }
            val recent = parts.recent
            val alerts = parts.alerts
            val agenda = parts.agenda
            val unread = parts.unread
            // What the plan or past spending suggests; the person's own figure, when set, wins over it.
            val dailySuggestion = memo("dailySuggestion", insights, cycle, live, now, updated.plan.items) {
                DailyBudgets.resolve(null, insights, live, today, zone, cycle, updated.plan.items)
            }
            val dailyCustom = updated.dailyOverride
            val daily = memo("daily", dailySuggestion, dailyCustom, cycle, live, now, updated.plan.items) {
                val chosen = if (dailyCustom != null && dailyCustom.signum() > 0) {
                    com.zyke.message.domain.budget.DailyAllowance(dailyCustom, com.zyke.message.domain.budget.DailyBasis.CUSTOM)
                } else dailySuggestion
                chosen?.let {
                    DailyBudgets.status(live, it.amount, now, zone, updated.plan.items).copy(basis = it.basis, cyclesUsed = it.cyclesUsed)
                }
            }
            if (daily == null) {
                com.zyke.message.domain.diag.AppLog.d("home") {
                    "no daily budget: custom=${dailyCustom != null}, plan insights=${if (insights == null) "none" else "spendable " + insights.spendable.signum()}, " +
                        "trend=none (too little finished spending), income source=${insights?.incomeSource}, salary entered=${updated.plan.salary != null}, outflows=${updated.plan.outflows.size}"
                }
            } else {
                com.zyke.message.domain.diag.AppLog.d("home") { "daily budget basis=${daily.basis} cycles=${daily.cyclesUsed}" }
            }
            val nudges = memo("nudges", limits, now, cycle, live, balances) {
                (PaceNudges.build(limits, emptyList(), now, zone, cycle) + LowBalance.warnings(live, balances, today)).take(MAX_NUDGES)
            }
            val goals = Goals.all(updated.goalList, today)
            val reminders = Reminders.upcoming(updated.reminderList, today)
            // What the person put out of sight: keyed on the day too, since a snooze runs out by itself.
            val hides = updated.planActions
            val planAgenda = memo("planAgenda", agenda, hides, today) {
                PlanActions.visible(agenda, hides, today) { PlanKeys.agenda(it) }
            }
            val planUpcoming = memo("planUpcoming", upcoming, hides, today) {
                PlanActions.visible(upcoming, hides, today) { PlanKeys.bill(it) }
            }
            val planReminders = memo("planReminders", reminders, hides, today) {
                PlanActions.visible(reminders, hides, today) { PlanKeys.reminder(it.reminder) }
            }
            val outflow = memo("outflow", upcoming, updated.loanList, updated.reminderList, updated.plan, live, updated.recurringStates, cancelledSubs, today, subscriptions) {
                com.zyke.message.domain.forecast.UpcomingOutflows.build(
                    from = today, upcoming = upcoming, loans = updated.loanList, reminders = updated.reminderList, plan = updated.plan,
                    // The same subscriptions the part above found for these messages and this moment.
                    recurring = com.zyke.message.domain.insights.RecurringPayments.arrange(subscriptions, updated.recurringStates, cancelledSubs.keys)
                )
            }
            // The subscriptions page: every recurring charge with its yearly cost, state, hints and how to stop it.
            val subscriptionOverview = memo("subscriptionOverview", subscriptions, updated.recurringStates, cancelledSubs, live, today) {
                com.zyke.message.domain.insights.SubscriptionOverview.build(subscriptions, updated.recurringStates, cancelledSubs, today, live, zone)
            }
            // Bills' "Repeats monthly" card: the same entries as the outflow forecast uses, arranged into rows. Groups only
            // fold rows together; every aggregate above reads the individual entries.
            val recurringItems = memo("recurringItems", subscriptions, updated.recurringStates, cancelledSubs, updated.recurringGroups) {
                com.zyke.message.domain.insights.RecurringGroups.arrange(
                    com.zyke.message.domain.insights.RecurringPayments.arrange(subscriptions, updated.recurringStates, cancelledSubs.keys),
                    updated.recurringGroups, { it.subscription }
                )
            }
            // Home's deck of cards: a pure function of the inbox, the person's marks and their stack settings.
            val triageSettings = updated.triageSettings
            val triageRestored = updated.triageRestored
            val deckBase = memo("deck", msgs, us.readIds, us.archivedIds, us.pinnedIds, triageSettings, triageRestored, now) {
                com.zyke.message.domain.triage.TriageStacks.build(msgs, us, triageSettings, now, zone, triageRestored).also { built ->
                    // Asks (at once, without waiting) for clearer lines for the cards whose summary is only the start of the text.
                    aiSummaries.request(com.zyke.message.domain.ai.AiSummaryOverlay.candidates(built, msgs.associateBy { it.id }, updated.aiSummaries.keys))
                }
            }
            // The AI's lines replace the rule-based ones where they are ready and passed their checks; otherwise nothing changes.
            val deck = memo("deckAi", deckBase, updated.aiSummaries) { com.zyke.message.domain.ai.AiSummaryOverlay.apply(deckBase, updated.aiSummaries) }
            val budgetStatus = memo("budgetStatus", dashboard) {
                dashboard.categories.filter { it.budget != null }.sortedByDescending { it.usedFraction ?: 0.0 }
            }
            return {
                copy(
                    cycle = cycle, daily = daily, dailySuggestion = dailySuggestion, goals = goals, reminders = reminders, providentFund = providentFund,
                    accounts = accounts, quickAdds = quickAdds, nudges = nudges, refunds = refunds, owed = owed,
                    subscriptions = subscriptions, mergeSuggestions = mergeSuggestions, groupSuggestions = groupSuggestions, recurringItems = recurringItems, subscriptionOverview = subscriptionOverview, attention = attention, flights = flights, trains = trains, review = review, thisMonth = dashboard,
                    upcoming = upcoming, outflow = outflow, budgetStatus = budgetStatus, recent = recent, alerts = alerts,
                    agenda = agenda, unreadCount = unread, deck = deck,
                    // What was hidden at once is forgotten when the deck no longer has it (the marks have come back); an Undo that
                    // has brought a card back removes it from the set before then.
                    triageHidden = if (triageHidden.isEmpty()) triageHidden else triageHidden.filterTo(HashSet()) { it in deck.shownIds },
                    planAgenda = planAgenda, planUpcoming = planUpcoming, planReminders = planReminders
                )
            }
        }
    }

    /** What the parts worked out side by side came to. */
    private class Parts(
        val dashboard: com.zyke.message.domain.dashboard.Dashboard,
        val limits: List<com.zyke.message.domain.dashboard.CategoryLimits>,
        val balances: List<com.zyke.message.domain.insights.AccountBalance>,
        val insights: com.zyke.message.domain.plan.PlanInsights?,
        val accounts: com.zyke.message.domain.accounts.AccountsOverview,
        val quickAdds: List<QuickAdd>,
        val attention: List<com.zyke.message.domain.feed.AttentionItem>,
        val flights: List<com.zyke.message.domain.flight.BookedFlight>,
        val trains: List<com.zyke.message.domain.train.BookedTrain>,
        val upcoming: List<com.zyke.message.domain.home.UpcomingItem>,
        val review: com.zyke.message.domain.ledger.ReviewQueue,
        val providentFund: com.zyke.message.domain.pf.ProvidentFund?,
        val refunds: List<com.zyke.message.domain.insights.RefundItem>,
        val owed: List<com.zyke.message.domain.split.SplitShare>,
        val subscriptions: List<com.zyke.message.domain.insights.Subscription>,
        val recent: List<com.zyke.message.domain.model.ClassifiedMessage>,
        val alerts: List<com.zyke.message.domain.insights.SpendAlert>,
        val agenda: List<com.zyke.message.domain.life.AgendaItem>,
        val unread: Int
    )

    private fun <V> memo(name: String, vararg inputs: Any?, compute: () -> V): V = memos.of(name, *inputs, compute = compute)

    private companion object {
        const val RECENT_COUNT = 5
        const val MAX_NUDGES = 4
        const val SLOW_REBUILD_MS = 150L
        const val SLOWEST_PARTS_LOGGED = 5
    }
}
