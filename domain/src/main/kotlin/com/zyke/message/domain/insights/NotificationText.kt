package com.zyke.message.domain.insights

import com.zyke.message.domain.format.DisplayFormatters
import com.zyke.message.domain.privacy.AmountMasker

/**
 * What the morning digest notification says. The notification class only draws these (and, for a bold title, knows how long it is).
 * [hide] is the person's "Hide amounts" switch: every line that can hold an amount goes through [AmountMasker] when it is on.
 */
object DigestNotificationText {
    const val PUBLIC_TITLE = "Your day"
    const val PUBLIC_TEXT = "Unlock to read your morning summary"
    const val EMPTY_LINE = "Nothing due or on today"

    /** Collapsed title: how many things, and how many are due now. A quiet day still gets its line. */
    fun headline(items: List<DigestItem>): String {
        val urgent = items.count { it.urgent }
        return when {
            items.isEmpty() -> "All clear"
            items.size == 1 -> "1 thing today"
            else -> "${items.size} things today" + if (urgent > 0) " · $urgent due now" else ""
        }
    }

    /** "3 things today · 1 due now · Mon 2 Mar". */
    fun title(headline: String, day: String): String = "$headline · $day"

    /** "Reminder: Rent ₹12,000 today" as one plain line: title, amount, detail. */
    fun line(item: DigestItem, hide: Boolean): String =
        listOfNotNull(item.title, item.amount?.let { DisplayFormatters.rupees(it) }, item.detail.takeIf { it.isNotBlank() }).joinToString(" · ")
            .let { mask(it, hide) }

    /** The opening line the on-device AI prepared (or any text) with amounts hidden when asked. */
    fun mask(text: String, hide: Boolean): String = if (hide) AmountMasker.mask(text) else text

    /** The collapsed text: the AI opening if there is one, else the first thing, else the quiet-day line. */
    fun preview(opening: String?, items: List<DigestItem>, hide: Boolean): String =
        opening ?: items.firstOrNull()?.let { line(it, hide) } ?: EMPTY_LINE
}

/** What the Sunday summary notification says; amounts are masked by the notification (`NotificationPrivacy`), as before. */
object WeeklyNotificationText {
    const val PUBLIC_TITLE = "Your week"
    const val PUBLIC_TEXT = "Unlock to read your weekly summary"

    fun headline(week: WeeklySummary): String = "Spent ${DisplayFormatters.rupees(week.spent)} this week"

    /** "12% more than last week" / "5% less than last week", or null when last week had nothing to compare with. */
    fun change(week: WeeklySummary): String? =
        week.changePercent?.let { if (it >= 0) "$it% more than last week" else "${-it}% less than last week" }

    /** The lines under the headline: against last week, the top category, the biggest payment, and what leaves next week. */
    fun lines(week: WeeklySummary): List<String> = listOfNotNull(
        change(week)?.let { "That is $it" } ?: "Last week: ${DisplayFormatters.rupees(week.spentLastWeek)}",
        week.topCategory?.let { "Most on ${it.displayString}: ${DisplayFormatters.rupees(week.topCategoryAmount)}" },
        week.biggest?.let { "Biggest: ${it.payee}, ${DisplayFormatters.rupees(it.amount)}" },
        if (week.dueNext.isEmpty) "Nothing due next week" else "${DisplayFormatters.rupees(week.dueNext.total)} leaves next week"
    )
}
