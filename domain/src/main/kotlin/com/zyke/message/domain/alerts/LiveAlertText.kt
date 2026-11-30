package com.zyke.message.domain.alerts

import com.zyke.message.domain.format.DisplayFormatters
import com.zyke.message.domain.reminders.Reminder
import java.time.LocalDate

/** What a notification says: its headline, the line under it, the expanded text, and the plain version the lock screen shows. */
data class AlertText(val title: String, val text: String, val bigText: String, val publicTitle: String, val publicText: String)

/**
 * The words of the one-tap alerts for a one-time code and a card bill, and of a timed reminder. The notification classes only post them
 * (after `NotificationPrivacy` has masked amounts). [hidden] is the person's "Hide amounts" switch or the lock-screen rule.
 */
object LiveAlertText {
    /** A six-digit code is drawn as two groups so it can be read at a glance and typed from the shade. */
    fun spacedCode(code: String): String = if (code.length == 6) "${code.take(3)} ${code.drop(3)}" else code

    /** "From HDFC Bank for ₹500 · tap to copy": [from] is the sender's name alone, [paymentAmount] the amount the code pays, if any, as the text gave it. */
    fun code(code: String, from: String, paymentAmount: String?, hidden: Boolean): AlertText {
        val forPayment = paymentAmount?.let { " for ${if (hidden) "an amount" else DisplayFormatters.rupees(it)}" }.orEmpty()
        return AlertText(
            title = spacedCode(code),
            text = "From $from$forPayment · tap to copy",
            bigText = "From $from$forPayment.\nTap to copy the code, then paste it where it is asked for.\nNever share it with anyone.",
            publicTitle = "One-time code",
            publicText = "Unlock to see it"
        )
    }

    /** The due label as the notification shows it: "due today", "due in 3 days", "due 20 Mar". */
    fun dueLabel(dueDate: LocalDate, today: LocalDate): String = DisplayFormatters.dueLabel(dueDate, today).lowercase()

    /** "₹12,345 · due tomorrow" over "HDFC Bank card bill", with the minimum due and the due date in the expanded text. */
    fun bill(amount: String, dueDate: LocalDate?, minimumDue: String?, bank: String, today: LocalDate): AlertText {
        val due = dueDate?.let { dueLabel(it, today) }
        val minimum = minimumDue?.let { "Minimum due ${DisplayFormatters.rupees(it)}" }
        return AlertText(
            title = DisplayFormatters.rupees(amount) + (due?.let { " · $it" } ?: ""),
            text = "$bank card bill",
            bigText = listOfNotNull("$bank card bill", minimum, due?.replaceFirstChar { it.uppercase() }).joinToString("\n"),
            publicTitle = "Card bill",
            publicText = "Unlock to see the amount"
        )
    }

    /** The line under a timed reminder's title: where a deposit's reminder leads, else its amount and repeat, else "Due today". */
    fun reminderText(reminder: Reminder, managed: Boolean): String =
        if (managed) "Open Investments" else listOfNotNull(
            reminder.amount?.let { DisplayFormatters.rupees(it) },
            if (reminder.repeatsMonthly) "every month" else null
        ).joinToString(" · ").ifEmpty { "Due today" }
}
