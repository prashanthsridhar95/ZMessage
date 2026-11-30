package com.zyke.message.presentation.settings

import com.zyke.message.domain.device.CodeSharingFacts
import com.zyke.message.domain.model.AppSettings
import com.zyke.message.domain.repository.SettingsRepository
import com.zyke.message.domain.sharing.CodeSharingRepository
import com.zyke.message.domain.sharing.CodeSharingRules
import com.zyke.message.domain.sharing.CodeSharingSystem
import com.zyke.message.domain.sharing.SeenCode
import com.zyke.message.domain.sharing.SentRecord
import com.zyke.message.domain.sharing.ShareHistory
import com.zyke.message.domain.sharing.ShareLogEntry
import com.zyke.message.domain.sharing.ShareSource
import com.zyke.message.domain.sharing.ShareStatus
import com.zyke.message.domain.sharing.ShareTestResult
import com.zyke.message.domain.sharing.ShareWindow
import com.zyke.message.domain.sharing.TrustedContact
import com.zyke.message.presentation.settings.CodeSharingContract.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CodeSharingViewModelTest {
    private class Repo : CodeSharingRepository {
        val rulesFlow = MutableStateFlow(CodeSharingRules())
        override val rules: StateFlow<CodeSharingRules> = rulesFlow
        override val log: StateFlow<List<ShareLogEntry>> = MutableStateFlow(emptyList())
        override val seen: StateFlow<List<SeenCode>> = MutableStateFlow(emptyList())
        override val lastReceiverAt: StateFlow<Long> = MutableStateFlow(0L)
        override fun setEnabled(on: Boolean) { rulesFlow.value = rulesFlow.value.copy(enabled = on) }
        override fun setPausedUntil(at: Long) { rulesFlow.value = rulesFlow.value.copy(pausedUntil = at) }
        override fun setWindow(window: ShareWindow?) { rulesFlow.value = rulesFlow.value.copy(window = window) }
        override fun setSenderName(name: String) { rulesFlow.value = rulesFlow.value.copy(senderName = name) }
        override fun saveContact(contact: TrustedContact) {
            rulesFlow.value = rulesFlow.value.copy(contacts = rulesFlow.value.contacts.filter { it.id != contact.id } + contact)
        }
        override fun removeContact(id: String) { rulesFlow.value = rulesFlow.value.copy(contacts = rulesFlow.value.contacts.filter { it.id != id }) }
        override fun setContactEnabled(id: String, on: Boolean) {
            rulesFlow.value = rulesFlow.value.copy(contacts = rulesFlow.value.contacts.map { if (it.id == id) it.copy(enabled = on) else it })
        }
        override fun addLog(entry: ShareLogEntry) = Unit
        override fun updateStatus(id: String, incoming: ShareStatus) = Unit
        override fun clearLog() = Unit
        override fun addSeen(entry: SeenCode) = Unit
        override fun clearSeen() = Unit
        override fun noteReceiverFired(at: Long) = Unit
        override fun addSource(source: ShareSource) = Unit
        override fun renameSource(id: String, label: String) = Unit
        override fun removeSource(id: String) = Unit
        override fun history(now: Long): ShareHistory = ShareHistory()
        override fun remember(record: SentRecord) = Unit
    }

    private class Settings : SettingsRepository {
        val flow = MutableStateFlow(AppSettings(readingPaused = true))
        override val settings: StateFlow<AppSettings> = flow
        override fun setScreenProtection(enabled: Boolean) = Unit
        override fun setThemeMode(mode: com.zyke.message.domain.model.ThemeMode) = Unit
        override fun setFetchLogos(enabled: Boolean) = Unit
        override fun setLiveAlerts(enabled: Boolean) = Unit
        override fun setAppLock(enabled: Boolean) = Unit
        override fun setMorningDigest(enabled: Boolean) = Unit
        override fun setReadingPaused(paused: Boolean) { flow.value = flow.value.copy(readingPaused = paused) }
    }

    private class System : CodeSharingSystem {
        var prepared = 0
        var testResult = ShareTestResult.QUEUED
        override fun facts(now: Long) = CodeSharingFacts(true, 1, false, false, true, true, true)
        override fun prepareToShare() { prepared += 1 }
        override fun sendTest(contact: TrustedContact) = testResult
        override fun sendTestCode(contact: TrustedContact, serviceId: String) = "Sent to ${contact.name} from $serviceId"
    }

    private val repo = Repo()
    private val settings = Settings()
    private val system = System()
    private var resumed = 0
    private val raju = TrustedContact("c1", "Raju", "+919812345678", setOf("netflix"))
    private fun viewModel() = CodeSharingViewModel(repo, settings, system, { resumed += 1 }, io = Dispatchers.Unconfined)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun switchingOnReadiesTheReceiverAndSwitchingOffDoesNot() {
        val model = viewModel()
        assertTrue(model.state.value.readingPaused)
        model.onIntent(Intent.SetEnabled(true))
        assertTrue(model.state.value.rules.enabled)
        assertEquals(1, system.prepared)
        model.onIntent(Intent.SetEnabled(false))
        assertFalse(model.state.value.rules.enabled)
        assertEquals(1, system.prepared)
    }

    @Test fun peopleAreSavedSwitchedAndRemoved() {
        val model = viewModel()
        model.onIntent(Intent.SaveContact(raju))
        model.onIntent(Intent.SetContactEnabled("c1", false))
        assertFalse(model.state.value.rules.contacts.single().enabled)
        model.onIntent(Intent.RemoveContact("c1"))
        assertTrue(model.state.value.rules.contacts.isEmpty())
    }

    @Test fun theHoursThePauseAndTheNameAreKept() {
        val model = viewModel()
        model.onIntent(Intent.SetWindow(ShareWindow(22 * 60, 8 * 60)))
        model.onIntent(Intent.SetPausedUntil(5_000L))
        model.onIntent(Intent.SetSenderName("Me"))
        val rules = model.state.value.rules
        assertEquals(ShareWindow(22 * 60, 8 * 60), rules.window)
        assertEquals(5_000L, rules.pausedUntil)
        assertEquals("Me", rules.senderName)
    }

    @Test fun carryingOnReadingLiftsThePauseAndLooksAtWhatArrived() {
        val model = viewModel()
        model.onIntent(Intent.ResumeReading)
        assertFalse(model.state.value.readingPaused)
        assertEquals(1, resumed)
    }

    @Test fun theTestSendsAnswerThroughThePort() = runTest {
        val model = viewModel()
        assertEquals(ShareTestResult.QUEUED, model.sendTest(raju))
        system.testResult = ShareTestResult.TOO_SOON
        assertEquals(ShareTestResult.TOO_SOON, model.sendTest(raju))
        assertEquals("Sent to Raju from netflix", model.sendTestCode(raju, "netflix"))
        assertTrue(model.facts(0L).canSendTexts)
    }
}
