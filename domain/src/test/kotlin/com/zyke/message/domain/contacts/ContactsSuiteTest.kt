package com.zyke.message.domain.contacts

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactsSuiteTest {
    private val google = ContactAccount("me@gmail.com", ContactAccount.GOOGLE_TYPE)
    private val sim = ContactAccount("SIM", "com.android.sim")

    @Test fun holdersAnswerLikeTheNullObjectsUntilSomethingIsInstalled() = runBlocking {
        AppContacts.install(NoContactsRepository)
        assertNull(AppContacts.findByNumber("+919876500001"))
        assertTrue(AppContacts.search("a").isEmpty())
        assertTrue(AppContacts.findByNumbers(listOf("+919876500001")).isEmpty())
        assertNull(AppContactPhotos.photo(1, true))
        AppContacts.install(DemoContacts.repository())
        assertEquals("Asha Rao", AppContacts.findByNumber("098765 00001")?.displayName)
        assertEquals(setOf("+91 98765 00002"), AppContacts.findByNumbers(listOf("+91 98765 00002", "12")).keys)
        AppContactPhotos.install(object : ContactPhotoSource {
            override suspend fun photo(contactId: Long, thumbnail: Boolean): ByteArray = byteArrayOf(contactId.toByte())
        })
        assertEquals(1, AppContactPhotos.photo(1, false)?.size)
        AppContacts.install(NoContactsRepository)
        AppContactPhotos.install(NoContactPhotos)
    }

    @Test fun theDefaultAccountPrefersTheChoiceThenGoogleThenThePhone() {
        val accounts = listOf(ContactAccount.DEVICE, sim, google)
        assertEquals(google, ContactAccounts.defaultFor(ContactsPreferences(), accounts))
        assertEquals(ContactAccount.DEVICE, ContactAccounts.defaultFor(ContactsPreferences(defaultAccount = ContactAccount.DEVICE), accounts))
        assertEquals(google, ContactAccounts.defaultFor(ContactsPreferences(defaultAccount = ContactAccount("gone", "x")), accounts))
        assertEquals(ContactAccount.DEVICE, ContactAccounts.defaultFor(ContactsPreferences(), listOf(sim)))
        assertEquals(listOf(ContactAccount.DEVICE, google), ContactAccounts.writable(accounts))
        assertEquals(listOf(google, ContactAccount.DEVICE, sim), ContactAccounts.ordered(accounts))
    }

    @Test fun settingsAreKeptAndChanged() {
        val settings = InMemoryContactsSettings()
        settings.update { it.copy(sortBy = NameOrder.FAMILY_FIRST) }
        assertEquals(NameOrder.FAMILY_FIRST, settings.preferences.value.sortBy)
        NoContactsSettings.update { it.copy(sortBy = NameOrder.FAMILY_FIRST) }
        assertEquals(NameOrder.GIVEN_FIRST, NoContactsSettings.preferences.value.sortBy)
    }

    @Test fun initialsTintAndSectionsAreStable() {
        assertEquals("AR", ContactPresentation.initials("Asha Rao"))
        assertEquals("A", ContactPresentation.initials("asha"))
        assertEquals("AK", ContactPresentation.initials("Asha Kumar Rao-Khan"))
        assertEquals("#", ContactPresentation.initials("+91 98765"))
        assertEquals(ContactPresentation.tintIndex("Asha"), ContactPresentation.tintIndex(" asha "))
        assertTrue(ContactPresentation.tintIndex("Zed") in 0 until ContactPresentation.TINT_COUNT)
        val rows = listOf("Bo", "Al", "+91 1", "Ann").mapIndexed { i, n -> ContactSummary(i.toLong(), "k$i", n) }
        val sections = ContactPresentation.sections(rows)
        assertEquals(listOf('A', 'B', '#'), sections.map { it.first })
        assertEquals(listOf("Al", "Ann"), sections.first().second.map { it.displayName })
        assertEquals("Asha Rao", ContactPresentation.displayName("Rao, Asha", NameOrder.GIVEN_FIRST))
        assertEquals("Rao, Asha", ContactPresentation.displayName("Rao, Asha", NameOrder.FAMILY_FIRST))
        assertEquals("Asha", ContactPresentation.displayName("Asha", NameOrder.FAMILY_FIRST))
        assertEquals("Rao", ContactPresentation.displayName("Rao,", NameOrder.GIVEN_FIRST))
    }

    @Test fun theInMemoryRepositoryCreatesUpdatesStarsSearchesAndMerges() = runBlocking {
        val repo = InMemoryContactsRepository(accounts = listOf(google))
        val saved = repo.create(ContactDraft(givenName = "Zoya", phones = listOf(ContactPhone("+91 98765 11111")))) as ContactSaveResult.Saved
        assertEquals("Zoya", repo.get(saved.id)?.displayName)
        assertEquals(saved.id, repo.getByLookupKey(saved.lookupKey)?.id)
        assertEquals(saved.id, repo.findByNumber("9876511111")?.id)
        assertEquals(1, repo.search("11111").size)
        assertEquals(1, repo.search("zo").size)
        assertTrue(repo.search("  ").isEmpty())
        assertTrue(repo.create(ContactDraft()) is ContactSaveResult.Invalid)
        assertTrue(repo.update(ContactDraft(givenName = "x")) is ContactSaveResult.Invalid)
        assertEquals(ContactSaveResult.Failed, repo.update(ContactDraft(id = 99, givenName = "x")))
        repo.update(ContactDraft(id = saved.id, givenName = "Zoya", familyName = "Ali"))
        assertEquals("Zoya Ali", repo.get(saved.id)?.displayName)
        assertTrue(repo.setStarred(saved.id, true))
        assertFalse(repo.setStarred(99, true))
        assertEquals(1, repo.observeFavourites().first().size)
        val other = repo.create(ContactDraft(givenName = "Zoya", familyName = "Ali", emails = listOf(ContactEmail("z@x.com")))) as ContactSaveResult.Saved
        assertEquals(1, repo.mergeSuggestions().size)
        assertFalse(repo.merge(listOf(saved.id)))
        assertTrue(repo.merge(listOf(saved.id, other.id)))
        assertEquals(1, repo.observeContacts().first().size)
        assertTrue(repo.setGroupMember(repo.observeContacts().first().first().id, 7, true))
        assertEquals(1, repo.membersOf(7).size)
        assertTrue(repo.delete(repo.observeContacts().first().first().id))
        assertFalse(repo.delete(5))
        assertEquals(listOf(google), repo.accounts())
        assertTrue(repo.groups().isEmpty())
    }

    @Test fun vCardsRoundTrip() {
        val contact = Contact(
            1, "k", "Asha; Rao", givenName = "Asha", familyName = "Rao; Jr", organization = "Acme, Inc", note = "Line one\nLine two",
            phones = listOf(ContactPhone("+91 98765 00001", PhoneKind.MOBILE), ContactPhone("022 1234", PhoneKind.WORK)),
            emails = listOf(ContactEmail("asha@example.com", EmailKind.WORK)), birthday = PartialDate(5, 17, 1990)
        )
        val text = VCards.write(listOf(contact, contact.copy(birthday = PartialDate(2, 3))))
        val back = VCards.parse(text)
        assertEquals(2, back.size)
        val first = back.first()
        assertEquals("Asha", first.givenName)
        assertEquals("Rao; Jr", first.familyName)
        assertEquals("Acme, Inc", first.organization)
        assertEquals("Line one\nLine two", first.note)
        assertEquals(listOf(PhoneKind.MOBILE, PhoneKind.WORK), first.phones.map { it.kind })
        assertEquals(EmailKind.WORK, first.emails.single().kind)
        assertEquals(PartialDate(5, 17, 1990), first.birthday)
        assertEquals(PartialDate(2, 3), back[1].birthday)
    }

    @Test fun vCardsAreReadLeniently() {
        val text = "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Dev Patel\r\nTEL;TYPE=HOME:+91 98765\r\n 00004\r\nBDAY:19900517\r\nEND:VCARD\r\n" +
            "BEGIN:VCARD\r\nFN:\r\nEND:VCARD\r\nBEGIN:VCARD\r\nitem1.EMAIL;TYPE=INTERNET:dev@example.com\r\nEND:VCARD\r\nnoise"
        val drafts = VCards.parse(text)
        assertEquals(2, drafts.size)
        assertEquals("Dev", drafts[0].givenName)
        assertEquals("Patel", drafts[0].familyName)
        assertEquals("+91 9876500004", drafts[0].phones.single().number)
        assertEquals(PartialDate(5, 17, 1990), drafts[0].birthday)
        assertEquals("dev@example.com", drafts[1].emails.single().address)
        assertTrue(VCards.parse("").isEmpty())
    }

    @Test fun demoContactsAreMadeUpAndComplete() {
        val people = DemoContacts.sample()
        assertTrue(people.size >= 5)
        assertTrue(people.all { it.phones.isNotEmpty() && it.lookupKey.startsWith("demo") })
        assertTrue(people.any { it.starred })
    }
}

class ContactRestoreTest {
    @Test fun aDeletedContactComesBackInItsAccountWithWhatItHeld() = kotlinx.coroutines.runBlocking {
        val google = ContactAccount("me@gmail.com", ContactAccount.GOOGLE_TYPE)
        val original = Contact(
            3, "k", "Asha Rao", "Asha", "Rao", phones = listOf(ContactPhone("+91 98765 00001")), accounts = listOf(google),
            addresses = listOf(ContactAddress("1 Main Road")), websites = listOf("https://example.com"),
            events = listOf(ContactEvent(PartialDate(1, 2), EventKind.ANNIVERSARY))
        )
        val draft = ContactRestore.draftOf(original)
        assertEquals(google, draft.account)
        val repo = InMemoryContactsRepository(accounts = listOf(google))
        val saved = repo.create(draft) as ContactSaveResult.Saved
        val back = repo.get(saved.id)
        assertEquals("Asha Rao", back?.displayName)
        assertEquals(listOf(google), back?.accounts)
        assertTrue(NoContactFiles.readText("x") == null && !NoContactFiles.writeText("x", "y"))
    }
}
