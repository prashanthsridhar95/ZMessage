package com.zyke.message.presentation.phone

import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.dialer.CallingCountry
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.phone.CallType
import com.zyke.message.presentation.dialer.DialerContract
import com.zyke.message.presentation.phone.PhoneContract.State
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the keypad's list shows: groups while empty, the matches while typing, one row per number and per person. */
class PadSuggestionsTest {
    private val india = CallingCountry("IN", "India", "91")
    private val now = 1_700_000_000_000L
    private val papu = ContactSummary(1, "k1", "Papu", starred = true, primaryNumber = "+918778948123")
    private val amma = ContactSummary(2, "k2", "Amma", starred = true, primaryNumber = "+919677484215")

    private fun call(id: Long, number: String, name: String? = null) = CallLogEntry(id, number, name, CallType.OUTGOING, now - id, 30)

    private fun state(
        digits: String = "",
        favourites: List<ContactSummary> = emptyList(),
        matches: List<ContactSummary> = emptyList(),
        calls: List<CallLogEntry> = emptyList(),
        contacts: Map<String, ContactSummary> = emptyMap()
    ): State {
        val base = State(pad = DialerContract.State(digits = digits, country = india), favourites = favourites, suggestions = matches)
        return PhoneState.withLog(base, calls, contacts, now, ZoneOffset.UTC)
    }

    @Test
    fun nothingTypedListsFavouritesUnderSuggestedAndCallsUnderRecents() {
        val rows = PadSuggestions.of(state(favourites = listOf(papu, amma), calls = listOf(call(1, "+914444000111", "Garage"))))
        assertEquals(listOf("Papu", "Amma", "Garage"), rows.map { it.title })
        assertEquals(listOf(PadSection.SUGGESTED, PadSection.SUGGESTED, PadSection.RECENTS), rows.map { it.section })
    }

    @Test
    fun aNumberAppearsOnceEvenWhenItIsAFavouriteAndInTheLog() {
        val rows = PadSuggestions.of(state(favourites = listOf(papu), calls = listOf(call(1, "+91 87789 48123"))))
        assertEquals(listOf("Papu"), rows.map { it.title })
    }

    @Test
    fun aPersonWithTwoNumbersIsOneRow() {
        val other = "+914224224242"
        val rows = PadSuggestions.of(
            state(favourites = listOf(amma), calls = listOf(call(1, other)), contacts = mapOf(requireNotNull(com.zyke.message.domain.suite.SuiteLinks.numberKey(other)) to amma))
        )
        assertEquals(listOf("Amma"), rows.map { it.title })
    }

    @Test
    fun typingListsTheMatchingContactsThenTheCallsWhoseNumberHoldsTheDigits() {
        val rows = PadSuggestions.of(
            state(digits = "8778", matches = listOf(papu), calls = listOf(call(1, "+918778000000"), call(2, "+919999999999")))
        )
        assertEquals(listOf("Papu", "+918778000000"), rows.map { it.title.replace(" ", "") })
        assertTrue(rows.all { it.section == PadSection.MATCHING })
        assertNull("a number that is nobody's has no name", rows.last().name)
    }

    @Test
    fun aNumberThatIsNobodysIsTheTitleAndNeverRepeated() {
        val row = PadSuggestions.of(state(calls = listOf(call(1, "+918778000000")))).single()
        assertEquals("+918778000000", row.title.replace(" ", ""))
        assertEquals(now - 1, row.lastCallMillis)
    }

    @Test
    fun theTypedDigitsAreFoundInTheNumberAsWritten() {
        assertEquals(4..7, PadSuggestions.matchRange("+91 98765 43210", "9876"))
        assertEquals(6..10, PadSuggestions.matchRange("+91 98765 43210", "7654"))
        assertNull(PadSuggestions.matchRange("+91 98765 43210", "111"))
        assertNull(PadSuggestions.matchRange("+91 98765 43210", ""))
    }

    @Test
    fun nothingToSuggestIsAnEmptyList() {
        assertTrue(PadSuggestions.of(state(digits = "123")).isEmpty())
    }
}
