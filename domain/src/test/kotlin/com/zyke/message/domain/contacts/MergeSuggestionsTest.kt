package com.zyke.message.domain.contacts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MergeSuggestionsTest {
    private fun contact(id: Long, name: String, phone: String? = null, email: String? = null) = Contact(
        id, "k$id", name, phones = listOfNotNull(phone?.let { ContactPhone(it) }), emails = listOfNotNull(email?.let { ContactEmail(it) })
    )

    @Test fun sameNumberInAnySpellingIsFound() {
        val found = MergeSuggestions.find(listOf(contact(1, "Asha", "+91 98765 43210"), contact(2, "Mum", "098765 43210"), contact(3, "Ravi", "99999 11111")))
        assertEquals(listOf(MergeSuggestion(listOf(1, 2), MergeReason.SAME_NUMBER)), found)
    }

    @Test fun sameEmailIgnoresCase() {
        val found = MergeSuggestions.find(listOf(contact(1, "A", email = "Asha@Example.com"), contact(2, "B", email = "asha@example.com")))
        assertEquals(listOf(MergeSuggestion(listOf(1, 2), MergeReason.SAME_EMAIL)), found)
    }

    @Test fun sameFullNameNeedsTwoWordsAndIgnoresCaseAndSpacing() {
        val found = MergeSuggestions.find(listOf(contact(1, "Asha  Rao"), contact(2, "asha rao"), contact(3, "Asha"), contact(4, "Asha")))
        assertEquals(listOf(MergeSuggestion(listOf(1, 2), MergeReason.SAME_NAME)), found)
    }

    @Test fun aContactIsOfferedOnlyOnceUnderTheStrongestReason() {
        val found = MergeSuggestions.find(
            listOf(contact(1, "Asha Rao", "9876543210"), contact(2, "Asha Rao", "9876543210"), contact(3, "Asha Rao", email = "x@y.com"))
        )
        assertEquals(listOf(MergeSuggestion(listOf(1, 2), MergeReason.SAME_NUMBER)), found)
    }

    @Test fun nothingIsSuggestedForDistinctPeopleOrNoContacts() {
        assertTrue(MergeSuggestions.find(emptyList()).isEmpty())
        assertTrue(MergeSuggestions.find(listOf(contact(1, "Asha Rao", "9876543210"), contact(2, "Ravi Rao", "9123456780"))).isEmpty())
    }

    @Test fun aSuggestionNeedsTwoOrderedDistinctIds() {
        for (build in listOf({ MergeSuggestion(listOf(1), MergeReason.SAME_NAME) }, { MergeSuggestion(listOf(2, 1), MergeReason.SAME_NAME) }, { MergeSuggestion(listOf(1, 1), MergeReason.SAME_NAME) })) {
            try {
                build()
                fail("expected a refusal")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message!!.isNotEmpty())
            }
        }
    }
}
