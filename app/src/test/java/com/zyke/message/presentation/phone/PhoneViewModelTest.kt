package com.zyke.message.presentation.phone

import com.zyke.message.domain.contacts.NoContactsRepository
import com.zyke.message.domain.dialer.InMemoryDialerPreferences
import com.zyke.message.domain.dialer.WhatsAppApp
import com.zyke.message.domain.phone.CallBackDismissals
import com.zyke.message.domain.phone.CallCapability
import com.zyke.message.domain.phone.CallFilter
import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.phone.CallLogRepository
import com.zyke.message.domain.phone.CallPlacer
import com.zyke.message.domain.phone.CallType
import com.zyke.message.domain.phone.InMemoryCallBackDismissals
import com.zyke.message.domain.phone.InMemoryPhoneSystem
import com.zyke.message.domain.phone.PlaceCallResult
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteNavigator
import com.zyke.message.domain.suite.SuiteOpenResult
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.presentation.phone.PhoneContract.Dialog
import com.zyke.message.presentation.phone.PhoneContract.Effect
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.Tab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.contacts.ContactsReader
import com.zyke.message.domain.contacts.Contact
import com.zyke.message.domain.contacts.ContactGroup
import com.zyke.message.domain.contacts.ContactAccount
import com.zyke.message.domain.suite.SuiteLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeLog(entries: List<CallLogEntry>) : CallLogRepository {
    val all = MutableStateFlow(entries)
    var deleted: List<Long> = emptyList()
    var cleared = false
    var seen = false
    /** The phone's call log has not answered yet (a first read still on its way). */
    var hold = false
    override fun observeRecents(limit: Int): Flow<List<CallLogEntry>> = if (hold) kotlinx.coroutines.flow.MutableSharedFlow() else all
    override fun observeHistory(number: String): Flow<List<CallLogEntry>> = all.map { it }
    override suspend fun clear(): Boolean { cleared = true; all.value = emptyList(); return true }
    override suspend fun delete(ids: List<Long>): Boolean { deleted = ids; all.value = all.value.filter { it.id !in ids }; return true }
    override suspend fun markSeen() { seen = true }
}

/** A contacts provider whose saved numbers the test changes; [lookups] counts how often History asked. */
private class FakeContacts(var saved: Map<String, ContactSummary>) : ContactsReader {
    var lookups = 0
    override fun observeContacts(): Flow<List<ContactSummary>> = MutableStateFlow(emptyList())
    override fun observeFavourites(): Flow<List<ContactSummary>> = MutableStateFlow(emptyList())
    override suspend fun search(query: String, limit: Int): List<ContactSummary> = emptyList()
    override suspend fun get(id: Long): Contact? = null
    override suspend fun getByLookupKey(lookupKey: String): Contact? = null
    override suspend fun findByNumber(number: String): ContactSummary? = saved[number]
    override suspend fun groups(): List<ContactGroup> = emptyList()
    override suspend fun accounts(): List<ContactAccount> = emptyList()
    override suspend fun findByNumbers(numbers: List<String>): Map<String, ContactSummary> {
        lookups++
        return numbers.mapNotNull { n -> saved[n]?.let { n to it } }.toMap()
    }
}

private class FakePlacer(var capability: CallCapability) : CallPlacer {
    val placed = mutableListOf<String>()
    override fun capability(): CallCapability = capability
    override fun place(number: String): PlaceCallResult { placed += number; return PlaceCallResult.PLACED }
}

private class FakeNavigator : SuiteNavigator {
    val opened = mutableListOf<SuiteLink>()
    override fun open(link: SuiteLink): SuiteOpenResult { opened += link; return SuiteOpenResult.OPENED_IN_SUITE }
    override fun openApp(app: SuiteApps): SuiteOpenResult = SuiteOpenResult.OPENED_IN_SUITE
    override fun openAccountSettings(): Boolean = true
}

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private val now = 1_800_000_000_000L
    private fun entry(id: Long, number: String, type: CallType, seen: Boolean = true) =
        CallLogEntry(id, number, null, type, now - id * 60_000, 0, seen)

    private class Rig(
        entries: List<CallLogEntry>, grants: Set<SuitePermission>, capability: CallCapability,
        val dismissals: CallBackDismissals = InMemoryCallBackDismissals(),
        contacts: ContactsReader = NoContactsRepository,
        warm: PhoneWarmStart? = null,
        holdLog: Boolean = false
    ) {
        val log = FakeLog(entries).also { it.hold = holdLog }
        val placer = FakePlacer(capability)
        val navigator = FakeNavigator()
        val system = InMemoryPhoneSystem(grants.toMutableSet())
        val prefs = InMemoryDialerPreferences(iso = "IN")
        val vm = PhoneViewModel(
            log, contacts,
            PhoneDependencies(placer, navigator, prefs, system, demo = false, installedApps = { listOf(WhatsAppApp.WHATSAPP) }, showRationale = { false },
                dismissals = dismissals),
            null, "in", "IN", clock = { 1_800_000_000_000L }, warmStart = warm
        )
        fun type(text: String) = text.forEach { vm.onIntent(Intent.Digit(it)) }
    }

    private fun rig(
        entries: List<CallLogEntry> = emptyList(),
        grants: Set<SuitePermission> = setOf(SuitePermission.READ_CALL_LOG, SuitePermission.WRITE_CALL_LOG, SuitePermission.CALL_PHONE),
        capability: CallCapability = CallCapability.DIRECT,
        dismissals: CallBackDismissals = InMemoryCallBackDismissals()
    ) = Rig(entries, grants, capability, dismissals)

    @Test fun withTheCallPermissionTheCallIsPlacedAtOnce() {
        val rig = rig()
        rig.type("9876543210")
        rig.vm.onIntent(Intent.CallTyped)
        assertEquals(listOf("9876543210"), rig.placer.placed)
        assertNull(rig.vm.state.value.dialog)
    }

    @Test fun withoutItTheFirstCallExplainsThenOpensTheDialPadAndNeverAsksAgain() {
        val rig = rig(grants = setOf(SuitePermission.READ_CALL_LOG), capability = CallCapability.DIAL_PAD)
        rig.type("9876543210")
        rig.vm.onIntent(Intent.CallTyped)
        assertTrue(rig.vm.state.value.dialog is Dialog.ExplainCall)
        assertTrue(rig.placer.placed.isEmpty())
        rig.vm.onIntent(Intent.CallWithoutPermission)
        assertEquals(listOf("9876543210"), rig.placer.placed)
        assertTrue(rig.system.asked(SuitePermission.CALL_PHONE))
        rig.vm.onIntent(Intent.CallTyped)
        assertNull(rig.vm.state.value.dialog)
        assertEquals(2, rig.placer.placed.size)
    }

    @Test fun continueOnTheExplanationAsksTheSystemForExactlyThatPermission() = runTest {
        val rig = rig(grants = setOf(SuitePermission.READ_CALL_LOG), capability = CallCapability.DIAL_PAD)
        rig.type("9876543210")
        rig.vm.onIntent(Intent.CallTyped)
        rig.vm.onIntent(Intent.AllowRequested(SuitePermission.CALL_PHONE))
        // Calling also lists the SIMs: Android shows both in its one phone dialog.
        assertEquals(Effect.Request(listOf(SuitePermission.CALL_PHONE, SuitePermission.READ_PHONE_STATE)), rig.vm.effects.first())
        rig.system.grant(SuitePermission.CALL_PHONE)
        rig.placer.capability = CallCapability.DIRECT
        rig.vm.onIntent(Intent.PermissionAnswered(listOf(SuitePermission.CALL_PHONE)))
        assertEquals(listOf("9876543210"), rig.placer.placed)
    }

    @Test fun theWhatsAppButtonOpensTheChatOfTheTypedNumberInTheCarriersCountryWithoutAsking() = runTest {
        val rig = rig()
        rig.type("9876543210")
        rig.vm.onIntent(Intent.WhatsAppTyped)
        assertEquals(Effect.LaunchWhatsApp("https://wa.me/919876543210", "com.whatsapp"), rig.vm.effects.first())
    }

    @Test fun aNumberTypedWithAPlusOpensWhatsAppWithoutAnyHintAndPasteAnswersWhenThereIsNoNumber() = runTest {
        val rig = rig()
        rig.type("5")
        rig.vm.onIntent(Intent.Clear)
        rig.vm.onIntent(Intent.Plus)
        "919876543210".forEach { rig.vm.onIntent(Intent.Digit(it)) }
        rig.vm.onIntent(Intent.WhatsAppTyped)
        assertEquals(Effect.LaunchWhatsApp("https://wa.me/919876543210", "com.whatsapp"), rig.vm.effects.first())
        rig.vm.onIntent(Intent.Clear)
        rig.vm.onIntent(Intent.Paste("nothing to dial here"))
        assertEquals(Effect.ShowMessage("No phone number on the clipboard"), rig.vm.effects.first())
        assertEquals("", rig.vm.state.value.pad.digits)
        rig.vm.onIntent(Intent.Paste("Call me on +91 98765-43210"))
        assertEquals("+919876543210", rig.vm.state.value.pad.digits)
    }

    @Test fun messageAndAddToContactsGoThroughTheSuiteLinks() {
        val rig = rig()
        rig.type("9876543210")
        rig.vm.onIntent(Intent.MessageTyped)
        rig.vm.onIntent(Intent.SaveTyped)
        assertEquals(listOf<SuiteLink>(SuiteLink.Message("9876543210"), SuiteLink.NewContact("9876543210", null)), rig.navigator.opened)
    }

    @Test fun comingBackToTheAppKeepsSavedNamesAndPictures_andPicksUpAContactSavedMeanwhile() {
        val asha = ContactSummary(7, "k7", "Asha", hasPhoto = true, primaryNumber = "9876543210")
        val contacts = FakeContacts(mapOf("9876543210" to asha))
        val rig = Rig(listOf(entry(1, "9876543210", CallType.INCOMING), entry(2, "1112223334", CallType.MISSED)),
            setOf(SuitePermission.READ_CALL_LOG), CallCapability.DIRECT, contacts = contacts)
        fun owner(number: String) = SuiteLinks.numberKey(number)?.let { rig.vm.state.value.recents.contacts[it] }
        assertEquals(asha, owner("9876543210"))
        assertNull(owner("1112223334"))
        // Saved elsewhere while the app was in the background (another account, the Contacts app): the next return finds it.
        val ravi = ContactSummary(8, "k8", "Ravi", hasPhoto = true, primaryNumber = "1112223334")
        contacts.saved = contacts.saved + ("1112223334" to ravi)
        rig.vm.onIntent(Intent.Refresh)
        // Every return keeps the saved names and pictures (it once cleared them, and every row offered "Add contact").
        assertEquals(asha, owner("9876543210"))
        assertEquals(ravi, owner("1112223334"))
        rig.vm.onIntent(Intent.Refresh)
        assertEquals(asha, owner("9876543210"))
    }

    @Test fun openingAgainDrawsWhatWasShownLastAtOnce_andAFirstOpenWaitsForTheFirstRead() {
        val warm = PhoneWarmStart()
        val grants = setOf(SuitePermission.READ_CALL_LOG)
        val first = Rig(listOf(entry(1, "9876543210", CallType.INCOMING)), grants, CallCapability.DIRECT, warm = warm)
        assertTrue(first.vm.state.value.loaded)
        assertEquals(1, warm.last?.entries?.size)
        // Opened again while the app is in memory: the log has not answered yet, and the calls are already on the screen.
        val again = Rig(emptyList(), grants, CallCapability.DIRECT, warm = warm, holdLog = true)
        assertTrue(again.vm.state.value.loaded)
        assertEquals(1, again.vm.state.value.recents.days.single().groups.size)
        // A first open (nothing in memory) is not ready until the log is read: the first frame waits for it.
        val cold = Rig(listOf(entry(1, "9876543210", CallType.INCOMING)), grants, CallCapability.DIRECT, holdLog = true)
        assertFalse(cold.vm.state.value.loaded)
    }

    @Test fun anUnreadableLogShowsNothingUntilTheCallLogIsAllowed() {
        val rig = rig(entries = listOf(entry(1, "9876543210", CallType.MISSED, seen = false)), grants = emptySet())
        assertFalse(rig.vm.state.value.access.canReadLog)
        assertTrue(rig.vm.state.value.recents.empty)
        rig.system.grant(SuitePermission.READ_CALL_LOG)
        rig.vm.onIntent(Intent.Refresh)
        assertEquals(1, rig.vm.state.value.recents.days.single().groups.size)
        assertEquals(1, rig.vm.state.value.recents.badge)
    }

    @Test fun openingRecentsKeepsNewMissedCallsHighlightedAndMarksThemSeen() {
        val rig = rig(entries = listOf(entry(1, "9876543210", CallType.MISSED, seen = false), entry(2, "1112223334", CallType.INCOMING)))
        rig.vm.onIntent(Intent.SelectTab(Tab.HISTORY))
        assertEquals(setOf(1L), rig.vm.state.value.recents.highlighted)
        assertTrue(rig.log.seen)
        rig.vm.onIntent(Intent.SelectTab(Tab.DIALER))
        assertTrue(rig.vm.state.value.recents.highlighted.isEmpty())
    }

    @Test fun theAppOpensOnTheDialerAndADialRequestFillsIt() {
        assertEquals(Tab.DIALER, rig().vm.state.value.tab)
        val rig = rig()
        rig.vm.onIntent(Intent.Link(SuiteLink.Dial("9876543210")))
        assertEquals(Tab.DIALER, rig.vm.state.value.tab)
        assertEquals("9876543210", rig.vm.state.value.pad.digits)
    }

    @Test fun aFilterChoosesTheKindOfCallHistoryShows() {
        val rig = rig(entries = listOf(entry(1, "9876543210", CallType.MISSED), entry(2, "1112223334", CallType.OUTGOING),
            entry(3, "5556667778", CallType.INCOMING)))
        assertEquals(3, rig.vm.state.value.recents.total)
        assertEquals(1, rig.vm.state.value.recents.missed)
        rig.vm.onIntent(Intent.HistoryFilter(CallFilter.OUTGOING))
        assertEquals(listOf("1112223334"), rig.vm.state.value.recents.days.flatMap { it.groups }.map { it.number })
        assertEquals(3, rig.vm.state.value.recents.total)
        rig.vm.onIntent(Intent.HistoryFilter(CallFilter.ALL))
        assertEquals(3, rig.vm.state.value.recents.days.flatMap { it.groups }.size)
    }

    @Test fun aMissedCallIsACallBackUntilDismissedOrRungBack() {
        val rig = rig(entries = listOf(entry(1, "9876543210", CallType.MISSED, seen = false), entry(2, "1112223334", CallType.INCOMING)))
        assertEquals(listOf("9876543210"), rig.vm.state.value.callBacks.map { it.number })
        rig.vm.onIntent(Intent.DismissCallBack("9876543210", now - 60_000))
        assertTrue(rig.vm.state.value.callBacks.isEmpty())
        val rungBack = rig(entries = listOf(entry(1, "9876543210", CallType.OUTGOING), entry(2, "9876543210", CallType.MISSED)))
        assertTrue(rungBack.vm.state.value.callBacks.isEmpty())
        val missedAgain = rig(entries = listOf(entry(1, "9876543210", CallType.MISSED), entry(2, "9876543210", CallType.OUTGOING)))
        assertEquals(listOf("9876543210"), missedAgain.vm.state.value.callBacks.map { it.number })
    }

    @Test fun aDismissedCallBackStaysAwayAfterARestartUntilTheyCallAgain() = runTest {
        val store = InMemoryCallBackDismissals()
        val missed = entry(1, "9876543210", CallType.MISSED)
        val first = rig(entries = listOf(missed), dismissals = store)
        first.vm.onIntent(Intent.DismissCallBack("9876543210", missed.dateMillis))
        assertEquals(Effect.ShowDismissed("9876543210", null), first.vm.effects.first())
        assertTrue(first.vm.state.value.callBacks.isEmpty())
        // A new process: a new view model over the same store and the same log.
        val restarted = rig(entries = listOf(missed), dismissals = store)
        assertTrue(restarted.vm.state.value.callBacks.isEmpty())
        // The same number in another spelling is still away; a newer miss brings it back.
        restarted.log.all.value = listOf(entry(1, "+91 98765 43210", CallType.MISSED))
        assertTrue(restarted.vm.state.value.callBacks.isEmpty())
        restarted.log.all.value = listOf(entry(0, "9876543210", CallType.MISSED)) + restarted.log.all.value
        assertEquals(listOf("9876543210"), restarted.vm.state.value.callBacks.map { it.number })
    }

    @Test fun undoBringsADismissedCallBackBack() = runTest {
        val rig = rig(entries = listOf(entry(1, "9876543210", CallType.MISSED)))
        rig.vm.onIntent(Intent.DismissCallBack("9876543210", now - 60_000))
        val effect = rig.vm.effects.first() as Effect.ShowDismissed
        assertTrue(rig.vm.state.value.callBacks.isEmpty())
        rig.vm.onIntent(Intent.UndoDismissCallBack(effect.number, effect.previous))
        assertEquals(listOf("9876543210"), rig.vm.state.value.callBacks.map { it.number })
    }

    @Test fun aDeleteHidesAtOnceAndRemovesForGoodOnlyAfterTheUndoChance() = runTest {
        val rig = rig(entries = listOf(entry(1, "9876543210", CallType.INCOMING), entry(2, "1112223334", CallType.INCOMING)))
        rig.vm.onIntent(Intent.Delete(listOf(1L)))
        val effect = rig.vm.effects.first() as Effect.ShowUndo
        assertEquals(1, rig.vm.state.value.recents.days.single().groups.size)
        assertTrue(rig.log.deleted.isEmpty())
        rig.vm.onIntent(Intent.CommitDelete(effect.token))
        assertEquals(listOf(1L), rig.log.deleted)
        assertTrue(rig.vm.state.value.pendingDelete.isEmpty())
    }

    @Test fun undoBringsTheCallBackAndAStaleTokenDoesNothing() = runTest {
        val rig = rig(entries = listOf(entry(1, "9876543210", CallType.INCOMING)))
        rig.vm.onIntent(Intent.Delete(listOf(1L)))
        val effect = rig.vm.effects.first() as Effect.ShowUndo
        assertTrue(rig.vm.state.value.recents.empty)
        rig.vm.onIntent(Intent.CommitDelete(effect.token + 1))
        assertTrue(rig.log.deleted.isEmpty())
        rig.vm.onIntent(Intent.UndoDelete(effect.token))
        assertFalse(rig.vm.state.value.recents.empty)
        rig.vm.onIntent(Intent.CommitDelete(PhoneContract.FORCE))
        assertTrue(rig.log.deleted.isEmpty())
    }

    @Test fun deletingWithoutTheWritePermissionExplainsFirstAndFinishesAfterTheAnswer() = runTest {
        val rig = rig(entries = listOf(entry(1, "9876543210", CallType.INCOMING)), grants = setOf(SuitePermission.READ_CALL_LOG))
        rig.vm.onIntent(Intent.Delete(listOf(1L)))
        assertEquals(Dialog.ExplainWrite, rig.vm.state.value.dialog)
        assertFalse(rig.vm.state.value.recents.empty)
        rig.vm.onIntent(Intent.AllowRequested(SuitePermission.WRITE_CALL_LOG))
        assertEquals(Effect.Request(listOf(SuitePermission.WRITE_CALL_LOG)), rig.vm.effects.first())
        rig.system.grant(SuitePermission.WRITE_CALL_LOG)
        rig.vm.onIntent(Intent.PermissionAnswered(listOf(SuitePermission.WRITE_CALL_LOG)))
        assertTrue(rig.vm.state.value.recents.empty)
    }

    @Test fun clearingAsksForConfirmationAndThenEmptiesTheLog() {
        val rig = rig(entries = listOf(entry(1, "9876543210", CallType.INCOMING)))
        rig.vm.onIntent(Intent.AskClear)
        assertEquals(Dialog.ConfirmClear, rig.vm.state.value.dialog)
        assertFalse(rig.log.cleared)
        rig.vm.onIntent(Intent.ConfirmClear)
        assertTrue(rig.log.cleared)
        assertNull(rig.vm.state.value.dialog)
    }

    @Test fun aDialLinkFillsThePadAndTheHistoryShowsEveryCallOfTheNumber() {
        val rig = rig(entries = listOf(entry(1, "+919876543210", CallType.INCOMING), entry(2, "09876543210", CallType.OUTGOING), entry(3, "1112223334", CallType.MISSED)))
        rig.vm.onIntent(Intent.Link(SuiteLink.Dial("+919876543210")))
        assertEquals("+919876543210", rig.vm.state.value.pad.digits)
        rig.vm.onIntent(Intent.History(PhoneContract.Target("+919876543210", null)))
        assertEquals(listOf(1L, 2L), (rig.vm.state.value.dialog as Dialog.History).target.entries.map { it.id })
    }
}
