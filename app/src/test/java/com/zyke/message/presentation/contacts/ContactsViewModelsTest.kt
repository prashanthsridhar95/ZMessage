package com.zyke.message.presentation.contacts

import com.zyke.message.domain.contacts.AccountKind
import com.zyke.message.domain.contacts.Contact
import com.zyke.message.domain.contacts.ContactAccount
import com.zyke.message.domain.contacts.ContactEmail
import com.zyke.message.domain.contacts.ContactFiles
import com.zyke.message.domain.contacts.ContactPhone
import com.zyke.message.domain.contacts.ContactsRepository
import com.zyke.message.domain.contacts.InMemoryContactsRepository
import com.zyke.message.domain.contacts.InMemoryContactsSettings
import com.zyke.message.domain.contacts.MessagePreview
import com.zyke.message.domain.contacts.MessagePreviewSource
import com.zyke.message.domain.contacts.NameOrder
import com.zyke.message.domain.contacts.NoMessagePreviews
import com.zyke.message.domain.phone.NoCallLogRepository
import com.zyke.message.domain.suite.ContactRef
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteNavigator
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteOpenResult
import com.zyke.message.domain.suite.SuitePermissionStates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ContactsViewModelsTest {
    private val google = ContactAccount("me@gmail.com", ContactAccount.GOOGLE_TYPE)

    private class FakeNavigator : SuiteNavigator {
        val links = mutableListOf<SuiteLink>()
        var accounts = 0
        override fun open(link: SuiteLink): SuiteOpenResult { links += link; return SuiteOpenResult.OPENED_IN_SUITE }
        override fun openApp(app: SuiteApps): SuiteOpenResult = SuiteOpenResult.UNAVAILABLE
        override fun openAccountSettings(): Boolean { accounts++; return true }
    }

    private class FakeFiles(var text: String? = null) : ContactFiles {
        var written: String? = null
        override suspend fun readText(location: String): String? = text
        override suspend fun writeText(location: String, text: String): Boolean { written = text; return true }
    }

    private fun person(id: Long, name: String, number: String, starred: Boolean = false) = Contact(
        id, "k$id", name, name.substringBefore(' '), name.substringAfter(' ', ""), phones = listOf(ContactPhone(number)),
        emails = listOf(ContactEmail("${name.substringBefore(' ').lowercase()}@x.com")), starred = starred, accounts = listOf(google)
    )

    private val navigator = FakeNavigator()
    private val files = FakeFiles()
    private var repo: ContactsRepository = InMemoryContactsRepository(
        listOf(person(1, "Asha Rao", "+91 98765 00001", true), person(2, "Bilal Khan", "+91 98765 00002"), person(3, "Asha Rao", "+91 98765 00003")),
        accounts = listOf(google, ContactAccount.DEVICE)
    )
    private var read = PermissionState.GRANTED
    private var write = PermissionState.GRANTED
    private val settings = InMemoryContactsSettings()

    private fun deps(demo: Boolean = false, texts: MessagePreviewSource = NoMessagePreviews) = ContactsDeps(
        repo, settings, files, navigator, NoCallLogRepository,
        SuitePermissionStates { if (it.name == "READ_CONTACTS") read else write }, demo, texts
    )

    @Before fun setUp() { Dispatchers.setMain(StandardTestDispatcher()) }

    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun theHomeAsksBeforeReadingAndLoadsOnceGranted() = runTest {
        read = PermissionState.DENIED
        val vm = ContactsHomeViewModel(deps())
        vm.onIntent(ContactsHomeContract.Intent.Started)
        advanceUntilIdle()
        assertTrue(vm.state.value.contacts.isEmpty())
        vm.onIntent(ContactsHomeContract.Intent.ContinueTapped)
        advanceUntilIdle()
        assertEquals(ContactsHomeContract.Effect.RequestRead, vm.effects.first())
        read = PermissionState.GRANTED
        vm.onIntent(ContactsHomeContract.Intent.PermissionAnswered(granted = true, showRationale = false))
        advanceUntilIdle()
        assertTrue(settings.permissionAsked)
        assertTrue(vm.state.value.granted)
        assertEquals(3, vm.state.value.contacts.size)
        assertEquals(1, vm.state.value.favourites.size)
        assertTrue(vm.state.value.loaded)
    }

    @Test fun aRefusalForGoodSendsThePersonToSettings() = runTest {
        read = PermissionState.DENIED
        val vm = ContactsHomeViewModel(deps())
        vm.onIntent(ContactsHomeContract.Intent.PermissionAnswered(granted = false, showRationale = false))
        advanceUntilIdle()
        assertEquals(PermissionState.PERMANENTLY_DENIED, vm.state.value.permission)
        vm.onIntent(ContactsHomeContract.Intent.ContinueTapped)
        advanceUntilIdle()
        assertEquals(ContactsHomeContract.Effect.OpenAppSettings, vm.effects.first())
    }

    @Test fun demoModeNeedsNoPermission() = runTest {
        read = PermissionState.DENIED
        val vm = ContactsHomeViewModel(deps(demo = true))
        assertTrue(vm.state.value.granted)
        assertTrue(vm.state.value.demo)
    }

    @Test fun searchFiltersAndTheAccountFilterNarrowsTheList() = runTest {
        val vm = ContactsHomeViewModel(deps())
        vm.onIntent(ContactsHomeContract.Intent.Started)
        advanceUntilIdle()
        vm.onIntent(ContactsHomeContract.Intent.QueryChanged("bil"))
        advanceUntilIdle()
        assertEquals(listOf("Bilal Khan"), vm.state.value.results.map { it.displayName })
        vm.onIntent(ContactsHomeContract.Intent.QueryChanged(""))
        assertTrue(vm.state.value.results.isEmpty())
        assertEquals(emptyList<AccountKind>(), vm.state.value.kinds)
        vm.onIntent(ContactsHomeContract.Intent.FilterSelected(AccountKind.SIM))
        assertTrue(vm.state.value.visible.isEmpty())
        vm.onIntent(ContactsHomeContract.Intent.FilterSelected(null))
        assertEquals(listOf('A', 'B'), vm.state.value.sections.map { it.first })
    }

    @Test fun tapsBecomeEffectsAndTheAccountPageOpens() = runTest {
        val vm = ContactsHomeViewModel(deps())
        vm.onIntent(ContactsHomeContract.Intent.AddAccountTapped)
        assertEquals(1, navigator.accounts)
        vm.onIntent(ContactsHomeContract.Intent.AddTapped)
        vm.onIntent(ContactsHomeContract.Intent.DuplicatesTapped)
        vm.onIntent(ContactsHomeContract.Intent.SettingsTapped)
        advanceUntilIdle()
        assertEquals(ContactsHomeContract.Effect.NewContact, vm.effects.first())
    }

    @Test fun theDetailCallsThroughLinksAndAsksForWriteBeforeStarring() = runTest {
        val vm = ContactDetailViewModel(deps())
        vm.onIntent(ContactDetailContract.Intent.Started(ContactRef.Id(1)))
        advanceUntilIdle()
        assertEquals("Asha Rao", vm.state.value.contact?.displayName)
        vm.onIntent(ContactDetailContract.Intent.CallTapped("+91 98765 00001"))
        vm.onIntent(ContactDetailContract.Intent.MessageTapped("+91 98765 00001"))
        assertEquals(listOf(SuiteLink.Dial("+919876500001"), SuiteLink.Message("+919876500001")), navigator.links)
        write = PermissionState.DENIED
        vm.onIntent(ContactDetailContract.Intent.StarTapped)
        advanceUntilIdle()
        assertEquals(ContactDetailContract.Effect.NeedWrite(ContactDetailContract.Intent.StarTapped), vm.effects.first())
        write = PermissionState.GRANTED
        vm.onIntent(ContactDetailContract.Intent.StarTapped)
        advanceUntilIdle()
        assertFalse(repo.get(1)?.starred ?: true)
    }

    @Test fun swipingARowCallsOrMessagesItsPrimaryNumber() = runTest {
        val vm = ContactsHomeViewModel(deps())
        vm.onIntent(ContactsHomeContract.Intent.Started)
        advanceUntilIdle()
        val asha = vm.state.value.contacts.first { it.displayName == "Asha Rao" }
        vm.onIntent(ContactsHomeContract.Intent.CallSwiped(asha))
        vm.onIntent(ContactsHomeContract.Intent.MessageSwiped(asha))
        assertEquals(listOf(SuiteLink.Dial("+919876500001"), SuiteLink.Message("+919876500001")), navigator.links)
    }

    @Test fun theDetailShowsTheLastTextsAndAsksToCopyAndOpen() = runTest {
        val texts = MessagePreviewSource { numbers, _ ->
            flowOf(listOf(MessagePreview(1, "Your bike is ready: " + numbers.size, 5, unread = true)))
        }
        val vm = ContactDetailViewModel(deps(texts = texts))
        vm.onIntent(ContactDetailContract.Intent.Started(ContactRef.Id(1)))
        advanceUntilIdle()
        assertEquals(listOf("Your bike is ready: 1"), vm.state.value.messages.map { it.text })
        vm.onIntent(ContactDetailContract.Intent.CopyTapped("Number", "+91 98765 00001"))
        assertEquals(ContactDetailContract.Effect.Copy("Number", "+91 98765 00001"), vm.effects.first())
        vm.onIntent(ContactDetailContract.Intent.AddressTapped("1 Main Road"))
        assertEquals(ContactDetailContract.Effect.OpenMap("1 Main Road"), vm.effects.first())
        vm.onIntent(ContactDetailContract.Intent.EventTapped(7))
        assertEquals(SuiteLink.Event(7), navigator.links.last())
    }

    @Test fun deletingNeedsConfirmationAndOffersUndo() = runTest {
        val vm = ContactDetailViewModel(deps())
        vm.onIntent(ContactDetailContract.Intent.Started(ContactRef.LookupKey("k2")))
        advanceUntilIdle()
        vm.onIntent(ContactDetailContract.Intent.DeleteTapped)
        assertTrue(vm.state.value.confirmDelete)
        vm.onIntent(ContactDetailContract.Intent.DeleteDismissed)
        assertFalse(vm.state.value.confirmDelete)
        vm.onIntent(ContactDetailContract.Intent.DeleteTapped)
        vm.onIntent(ContactDetailContract.Intent.DeleteConfirmed)
        advanceUntilIdle()
        val effect = vm.effects.first() as ContactDetailContract.Effect.Deleted
        assertNull(repo.get(2))
        assertEquals("Bilal", effect.restore.givenName)
        repo.create(effect.restore)
        assertEquals(3, repo.observeContacts().first().size)
    }

    @Test fun theEditorValidatesThenSavesAndKeepsWhatItDoesNotShow() = runTest {
        val vm = ContactEditorViewModel(deps())
        vm.onIntent(ContactEditorContract.Intent.Started(null, number = "+91 98765 11111", name = "Zoya"))
        advanceUntilIdle()
        assertEquals("Zoya", vm.state.value.given)
        assertEquals(google, vm.state.value.account)
        vm.onIntent(ContactEditorContract.Intent.PhoneChanged(0, "12"))
        vm.onIntent(ContactEditorContract.Intent.SaveTapped)
        advanceUntilIdle()
        assertEquals(com.zyke.message.domain.contacts.ContactDraftProblem.NUMBER_INVALID, vm.state.value.problem)
        vm.onIntent(ContactEditorContract.Intent.PhoneChanged(0, "+91 98765 11111"))
        vm.onIntent(ContactEditorContract.Intent.SaveTapped)
        advanceUntilIdle()
        assertTrue(vm.effects.first() is ContactEditorContract.Effect.Saved)
        assertEquals(4, repo.observeContacts().first().size)
    }

    @Test fun theEditorLoadsAnExistingContactAndAsksBeforeDiscarding() = runTest {
        val vm = ContactEditorViewModel(deps())
        vm.onIntent(ContactEditorContract.Intent.Started(2))
        advanceUntilIdle()
        assertEquals("Khan", vm.state.value.family)
        assertTrue(vm.state.value.editing)
        vm.onIntent(ContactEditorContract.Intent.CloseTapped)
        advanceUntilIdle()
        assertEquals(ContactEditorContract.Effect.Close, vm.effects.first())
        vm.onIntent(ContactEditorContract.Intent.FamilyChanged("Khan Jr"))
        vm.onIntent(ContactEditorContract.Intent.CloseTapped)
        assertTrue(vm.state.value.askDiscard)
        vm.onIntent(ContactEditorContract.Intent.PhoneAdded)
        vm.onIntent(ContactEditorContract.Intent.PhoneRemoved(1))
        assertEquals(1, vm.state.value.phones.size)
        vm.onIntent(ContactEditorContract.Intent.SaveTapped)
        advanceUntilIdle()
        assertEquals("Bilal Khan Jr", repo.get(2)?.displayName)
    }

    @Test fun duplicatesAreFoundAndJoinedOnlyWhenAsked() = runTest {
        val vm = DuplicatesViewModel(deps())
        vm.onIntent(DuplicatesContract.Intent.Started)
        advanceUntilIdle()
        val group = vm.state.value.groups.single()
        assertEquals("Same email address", group.reasonText)
        vm.onIntent(DuplicatesContract.Intent.KeepSeparate(group))
        assertTrue(vm.state.value.groups.isEmpty())
        vm.onIntent(DuplicatesContract.Intent.MergeTapped(group))
        advanceUntilIdle()
        assertEquals(2, repo.observeContacts().first().size)
        assertEquals(DuplicatesContract.MERGED, (vm.effects.first() as DuplicatesContract.Effect.ShowMessage).text)
    }

    @Test fun theSettingsAreKeptAndAVcardIsImportedAndExported() = runTest {
        val vm = ContactsPrefsViewModel(deps())
        vm.onIntent(ContactsPrefsContract.Intent.Started)
        advanceUntilIdle()
        vm.onIntent(ContactsPrefsContract.Intent.SortChosen(NameOrder.FAMILY_FIRST))
        vm.onIntent(ContactsPrefsContract.Intent.AccountChosen(ContactAccount.DEVICE))
        advanceUntilIdle()
        assertEquals(NameOrder.FAMILY_FIRST, settings.preferences.value.sortBy)
        assertEquals(ContactAccount.DEVICE, vm.state.value.defaultAccount)
        files.text = "BEGIN:VCARD\nFN:Gita Iyer\nTEL:+91 98765 00007\nEND:VCARD\nBEGIN:VCARD\nFN:\nEND:VCARD"
        vm.onIntent(ContactsPrefsContract.Intent.ImportPicked("file"))
        advanceUntilIdle()
        assertEquals("Imported 1 contact", (vm.effects.first() as ContactsPrefsContract.Effect.ShowMessage).text)
        vm.onIntent(ContactsPrefsContract.Intent.ExportPicked("file"))
        advanceUntilIdle()
        assertTrue(files.written.orEmpty().contains("FN:Gita Iyer"))
        assertEquals("Exported 4 contacts", (vm.effects.first() as ContactsPrefsContract.Effect.ShowMessage).text)
    }

    @Test fun screensSurviveEncodingAndLinksOpenTheRightPage() {
        val screens = listOf(
            ContactsScreen.Detail(1, ContactRef.Id(5)), ContactsScreen.Detail(2, ContactRef.LookupKey("abc")),
            ContactsScreen.Editor(3, 7), ContactsScreen.Editor(4, null, "+91 1", "Zoya"), ContactsScreen.Duplicates(5), ContactsScreen.Prefs(6)
        )
        screens.forEach { assertEquals(it, ContactsScreen.decode(it.encode())) }
        assertNull(ContactsScreen.decode("nonsense"))
        assertEquals(ContactsScreen.Detail(9, ContactRef.Id(1)), ContactsScreen.forLink(9, SuiteLink.Contact(ContactRef.Id(1))))
        assertEquals(ContactsScreen.Editor(9, null, "+91 1", null), ContactsScreen.forLink(9, SuiteLink.NewContact("+91 1")))
        assertNull(ContactsScreen.forLink(9, SuiteLink.Dial("+91 123")))
    }
}
