package com.zyke.message.domain.alerts

import com.zyke.message.domain.reminders.Reminder
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class LiveAlertTextTest {
    private val today = LocalDate.of(2025, 3, 5)

    @Test
    fun aSixDigitCodeIsSpacedInTwoGroups() {
        assertEquals("123 456", LiveAlertText.spacedCode("123456"))
        assertEquals("1234", LiveAlertText.spacedCode("1234"))
        assertEquals("12345678", LiveAlertText.spacedCode("12345678"))
    }

    @Test
    fun theCodeAlertNamesTheSenderAndNeverTheCodeOutsideItsTitle() {
        val said = LiveAlertText.code("123456", "HDFC Bank", paymentAmount = null, hidden = false)
        assertEquals("123 456", said.title)
        assertEquals("From HDFC Bank · tap to copy", said.text)
        assertEquals("From HDFC Bank.\nTap to copy the code, then paste it where it is asked for.\nNever share it with anyone.", said.bigText)
        assertEquals("One-time code", said.publicTitle)
        assertEquals("Unlock to see it", said.publicText)
    }

    @Test
    fun aPaymentAmountIsNamedUnlessAmountsAreHidden() {
        assertEquals("From Swiggy for ₹500 · tap to copy", LiveAlertText.code("123456", "Swiggy", "500", hidden = false).text)
        assertEquals("From Swiggy for an amount · tap to copy", LiveAlertText.code("123456", "Swiggy", "500", hidden = true).text)
    }

    @Test
    fun theBillAlertCarriesTheAmountTheDueDateAndTheMinimum() {
        val said = LiveAlertText.bill("500", today.plusDays(1), "50", "HDFC Bank", today)
        assertEquals("₹500 · due tomorrow", said.title)
        assertEquals("HDFC Bank card bill", said.text)
        assertEquals("HDFC Bank card bill\nMinimum due ₹50\nDue tomorrow", said.bigText)
        assertEquals("Card bill", said.publicTitle)
        assertEquals("Unlock to see the amount", said.publicText)
    }

    @Test
    fun aBillWithNoDueDateOrMinimumIsJustTheAmountAndTheBank() {
        val said = LiveAlertText.bill("500", null, null, "ICICI Bank", today)
        assertEquals("₹500", said.title)
        assertEquals("ICICI Bank card bill", said.bigText)
    }

    @Test
    fun dueLabelsAreLowerCased() {
        assertEquals("due today", LiveAlertText.dueLabel(today, today))
        assertEquals("due in 3 days", LiveAlertText.dueLabel(today.plusDays(3), today))
    }

    @Test
    fun aReminderSaysItsAmountAndRepeatOrJustThatItIsDue() {
        val rent = Reminder(id = "r1", title = "Rent", amount = java.math.BigDecimal("500"), date = today, repeatsMonthly = true)
        assertEquals("₹500 · every month", LiveAlertText.reminderText(rent, managed = false))
        assertEquals("Due today", LiveAlertText.reminderText(Reminder(id = "r2", title = "Call", date = today), managed = false))
        assertEquals("Open Investments", LiveAlertText.reminderText(rent, managed = true))
    }
}
