package com.zyke.message.domain.calendar

import com.zyke.message.domain.format.DisplayFormatters
import com.zyke.message.domain.goals.Goal
import com.zyke.message.domain.investments.Holding
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.plan.MoneyPlan
import com.zyke.message.domain.reminders.Reminder
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteLinks
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

/** One line of Zyke Message's plan ahead (a bill due, an auto-debit, a regular payment) shown read-only on the calendar. */
data class OverlayItem(
    val id: String,
    val date: LocalDate,
    val title: String,
    /** The kind and, unless amounts are hidden, the amount: "Card bill, Rs 12,400". */
    val subtitle: String,
    val kind: CalendarKind,
    val done: Boolean,
    val messageId: Long?,
    val time: LocalTime? = null
)

/** Where the overlay comes from: the money calendar of Zyke Message. */
interface PlanAheadSource {
    /** The plan-ahead entries from [from] up to, not including, [toExclusive]. */
    suspend fun entries(from: LocalDate, toExclusive: LocalDate): List<CalendarEntry>
}

object NoPlanAheadSource : PlanAheadSource {
    override suspend fun entries(from: LocalDate, toExclusive: LocalDate): List<CalendarEntry> = emptyList()
}

/** What the money calendar is built from; read when the layer is switched on. */
class PlanAheadSnapshot(
    val messages: List<ClassifiedMessage>,
    val reminders: List<Reminder>,
    val events: List<CalendarEvent>,
    val goals: List<Goal>,
    val plan: MoneyPlan,
    val holdings: List<Holding>
)

/** The overlay, made with the same [CalendarBuilder] as Zyke Message's own calendar page, so the two never disagree. */
class MessagesPlanAhead(
    private val snapshot: suspend () -> PlanAheadSnapshot,
    private val now: () -> Instant = { Instant.now() },
    private val zone: () -> ZoneId = { ZoneId.systemDefault() }
) : PlanAheadSource {
    override suspend fun entries(from: LocalDate, toExclusive: LocalDate): List<CalendarEntry> {
        val data = snapshot()
        val result = ArrayList<CalendarEntry>()
        var month = YearMonth.from(from)
        val last = YearMonth.from(toExclusive.minusDays(1))
        while (!month.isAfter(last)) {
            val built = CalendarBuilder.month(
                month, data.messages, data.reminders, data.events, data.goals, data.plan, now(), zone(), data.holdings
            )
            built.values.flatten().filterTo(result) { !it.date.isBefore(from) && it.date.isBefore(toExclusive) }
            month = month.plusMonths(1)
        }
        return result
    }
}

object PlanOverlay {
    /** The money things the layer shows: card bills, auto-debits and regular payments (subscriptions, EMIs, rent). */
    val kinds: Set<CalendarKind> = setOf(CalendarKind.BILL, CalendarKind.DEBIT, CalendarKind.REGULAR)

    /** The overlay lines of [entries]; with [hideAmounts] on, no amount is written anywhere. */
    fun items(entries: List<CalendarEntry>, hideAmounts: Boolean): List<OverlayItem> =
        entries.filter { it.kind in kinds }.mapIndexed { index, entry ->
            val amount = entry.amount?.takeUnless { hideAmounts }?.let { DisplayFormatters.rupees(it) }
            val label = entry.detail.ifBlank { entry.kind.label }
            OverlayItem(
                id = "plan-$index-${entry.date}-${entry.title}", date = entry.date, title = entry.title,
                subtitle = listOfNotNull(label, amount).joinToString(", "), kind = entry.kind, done = entry.done,
                messageId = entry.messageId, time = entry.time
            )
        }

    fun byDay(items: List<OverlayItem>): Map<LocalDate, List<OverlayItem>> = items.groupBy { it.date }

    /**
     * The "Add to calendar" link of a bill: a new event on the due date at [reminderHour], titled by the bill, with a note that says where
     * it came from. No amount is put in the note, because the calendar may sync it to the person's Google account.
     */
    fun addToCalendar(item: OverlayItem, zone: ZoneId, reminderHour: Int = DEFAULT_HOUR): SuiteLink.NewEvent =
        dueLink(
            title = if (item.kind == CalendarKind.BILL) "${item.title} bill due" else item.title,
            date = item.date, kind = item.kind.label.lowercase(), zone = zone, hour = reminderHour
        )

    /** The "Add to calendar" link of a card bill that falls due on [due] (Zyke Message's bill sheet): the same event, with no amount. */
    fun billDueLink(card: String, due: LocalDate, zone: ZoneId): SuiteLink.NewEvent =
        dueLink("$card bill due", due, CalendarKind.BILL.label.lowercase(), zone, DEFAULT_HOUR)

    private fun dueLink(title: String, date: LocalDate, kind: String, zone: ZoneId, hour: Int): SuiteLink.NewEvent =
        SuiteLinks.newEvent(
            startMillis = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli(), title = title,
            note = "Added from Zyke Message ($kind)."
        )

    private const val DEFAULT_HOUR = 9
}
