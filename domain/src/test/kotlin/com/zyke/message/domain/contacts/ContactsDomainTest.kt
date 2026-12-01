package com.zyke.message.domain.contacts

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ContactsDomainTest {
    @Test fun anAccountIsClassifiedByItsType() {
        assertEquals(AccountKind.GOOGLE, ContactAccount("a@gmail.com", "com.google").kind)
        assertEquals(AccountKind.SIM, ContactAccount("SIM1", "com.android.sim").kind)
        assertEquals(AccountKind.DEVICE, ContactAccount.DEVICE.kind)
        assertEquals(AccountKind.OTHER, ContactAccount("me@work.com", "com.microsoft.exchange").kind)
        assertEquals("On this phone", ContactAccount.DEVICE.title)
        assertEquals("a@gmail.com", ContactAccount("a@gmail.com", "com.google").title)
        assertEquals("com.example", ContactAccount("", "com.example").title)
    }

    @Test fun aPartialDateIsARealMonthAndDay() {
        assertEquals(PartialDate(5, 17, 1990), PartialDate.parse("1990-05-17"))
        assertEquals(PartialDate(5, 17), PartialDate.parse("--05-17"))
        assertNull(PartialDate.parse("--13-01"))
        assertNull(PartialDate.parse("1990-05"))
        assertNull(PartialDate.parse("tomorrow"))
        assertNull(PartialDate.parse("1990-xx-17"))
        for (build in listOf({ PartialDate(0, 1) }, { PartialDate(1, 32) }, { PartialDate(1, 1, 0) })) {
            try {
                build()
                fail("expected a refusal")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message!!.isNotEmpty())
            }
        }
    }

    @Test fun aListIsSectionedByTheFirstLetter() {
        fun section(name: String) = ContactSummary(1, "k", name).section
        assertEquals('A', section("asha rao"))
        assertEquals('#', section("9 to 5 taxi"))
        assertEquals('#', section(""))
        assertEquals('R', section("(Ravi)"))
    }

    @Test fun theNumberToCallFirstIsThePrimaryOne() {
        val contact = Contact(
            1, "k", "Asha Rao", phones = listOf(ContactPhone("111111"), ContactPhone("222222", primary = true)),
            accounts = listOf(ContactAccount("a@gmail.com", "com.google")), starred = true
        )
        assertEquals("222222", contact.primaryNumber)
        assertEquals(ContactSummary(1, "k", "Asha Rao", true, false, "222222", AccountKind.GOOGLE), contact.summary())
        assertEquals("111111", contact.copy(phones = listOf(ContactPhone("111111"))).primaryNumber)
        assertNull(contact.copy(phones = emptyList()).primaryNumber)
        assertEquals(AccountKind.DEVICE, contact.copy(accounts = emptyList()).summary().accountKind)
    }

    @Test fun anEmptyDraftCannotBeSaved() {
        assertEquals(ContactDraftProblem.EMPTY, ContactDrafts.problem(ContactDraft()))
        assertTrue(ContactDrafts.isEmpty(ContactDraft(givenName = "  ", note = "just a note")))
        assertNull(ContactDrafts.problem(ContactDraft(givenName = "Asha")))
        assertNull(ContactDrafts.problem(ContactDraft(organization = "Acme")))
        assertFalse(ContactDrafts.isEmpty(ContactDraft(emails = listOf(ContactEmail("a@b.co")))))
    }

    @Test fun numbersAndEmailsAreChecked() {
        assertEquals(ContactDraftProblem.NUMBER_INVALID, ContactDrafts.problem(ContactDraft(phones = listOf(ContactPhone("AX-BANK")))))
        assertEquals(ContactDraftProblem.NUMBER_INVALID, ContactDrafts.problem(ContactDraft(phones = listOf(ContactPhone("12")))))
        assertNull(ContactDrafts.problem(ContactDraft(phones = listOf(ContactPhone("+91 (98765) 43210")))))
        assertEquals(ContactDraftProblem.EMAIL_INVALID, ContactDrafts.problem(ContactDraft(emails = listOf(ContactEmail("no-at-sign")))))
        assertEquals(ContactDraftProblem.EMAIL_INVALID, ContactDrafts.problem(ContactDraft(emails = listOf(ContactEmail("a@b")))))
        assertEquals(ContactDraftProblem.EMAIL_INVALID, ContactDrafts.problem(ContactDraft(emails = listOf(ContactEmail("a b@c.com")))))
        assertEquals(ContactDraftProblem.EMAIL_INVALID, ContactDrafts.problem(ContactDraft(emails = listOf(ContactEmail("a@@c.com")))))
        assertNull(ContactDrafts.problem(ContactDraft(emails = listOf(ContactEmail("asha@example.com")))))
    }

    @Test fun aDraftCannotHoldTooManyEntries() {
        val many = List(ContactDrafts.MAX_ENTRIES + 1) { ContactPhone("9876543210") }
        assertEquals(ContactDraftProblem.TOO_MANY_ENTRIES, ContactDrafts.problem(ContactDraft(phones = many)))
    }

    @Test fun aDraftWithoutANameIsShownByItsNumberThenEmailThenOrganisation() {
        assertEquals("Asha Rao", ContactDrafts.displayName(ContactDraft(givenName = " Asha ", familyName = "Rao")))
        assertEquals("98765", ContactDrafts.displayName(ContactDraft(phones = listOf(ContactPhone("98765")))))
        assertEquals("a@b.co", ContactDrafts.displayName(ContactDraft(emails = listOf(ContactEmail("a@b.co")))))
        assertEquals("Acme", ContactDrafts.displayName(ContactDraft(organization = "Acme")))
        assertEquals("", ContactDrafts.displayName(ContactDraft()))
    }

    @Test fun theNullRepositoryReadsNothingAndWritesNothing() = runBlocking {
        val repo: ContactsRepository = NoContactsRepository
        assertTrue(repo.observeContacts().first().isEmpty())
        assertTrue(repo.observeFavourites().first().isEmpty())
        assertTrue(repo.search("a").isEmpty())
        assertNull(repo.get(1))
        assertNull(repo.getByLookupKey("k"))
        assertNull(repo.findByNumber("+919876543210"))
        assertTrue(repo.groups().isEmpty() && repo.accounts().isEmpty() && repo.mergeSuggestions().isEmpty())
        assertEquals(ContactSaveResult.Failed, repo.create(ContactDraft(givenName = "A")))
        assertEquals(ContactSaveResult.Failed, repo.update(ContactDraft(id = 1, givenName = "A")))
        assertFalse(repo.delete(1) || repo.setStarred(1, true) || repo.merge(listOf(1, 2)))
        assertNull(NoContactPhotos.photo(1, thumbnail = true))
        assertEquals(50, ContactsReader.DEFAULT_LIMIT)
    }
}
