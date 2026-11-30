package com.zyke.message.presentation.home

import com.zyke.message.domain.balance.InMemoryBalanceCheck
import com.zyke.message.domain.cards.InMemoryCardLimits
import com.zyke.message.domain.home.HomeLayout
import com.zyke.message.domain.home.HomeLayoutRepository
import com.zyke.message.domain.home.PaidBill
import com.zyke.message.domain.home.PaidBillRepository
import com.zyke.message.domain.markets.WatchSettings
import com.zyke.message.domain.markets.WatchlistRepository
import com.zyke.message.domain.model.AppSettings
import com.zyke.message.domain.repository.LearnedTemplateRepository
import com.zyke.message.domain.repository.SettingsRepository
import com.zyke.message.domain.teach.LearnedTemplate
import com.zyke.message.domain.teach.TemplateGroups
import com.zyke.message.domain.triage.TriageRepository
import com.zyke.message.domain.triage.TriageSettings
import com.zyke.message.presentation.home.HomeSetupContract.Intent
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeSetupViewModelTest {
    private class Layout : HomeLayoutRepository {
        val flow = MutableStateFlow(HomeLayout.CALM)
        override val layout: StateFlow<HomeLayout> = flow
        override fun save(layout: HomeLayout) { flow.value = layout }
    }

    private class Triage : TriageRepository {
        val flow = MutableStateFlow(TriageSettings())
        override val settings: StateFlow<TriageSettings> = flow
        override val restored: StateFlow<Set<Long>> = MutableStateFlow(emptySet())
        override fun save(settings: TriageSettings) { flow.value = settings }
        override fun restore(messageId: Long) = Unit
        override fun unrestore(messageId: Long) = Unit
    }

    private class Paid : PaidBillRepository {
        val flow = MutableStateFlow<List<PaidBill>>(emptyList())
        override val bills: StateFlow<List<PaidBill>> = flow
        override fun record(bill: PaidBill) { flow.value = listOf(bill) + flow.value.filter { it.key != bill.key } }
        override fun remove(key: String) { flow.value = flow.value.filter { it.key != key } }
    }

    private class Taught : LearnedTemplateRepository {
        val flow = MutableStateFlow<List<LearnedTemplate>>(emptyList())
        override val templates: StateFlow<List<LearnedTemplate>> = flow
        override fun add(template: LearnedTemplate, index: Int) {
            val rest = flow.value.filter { it.id != template.id }
            flow.value = rest.toMutableList().also { it.add(index.coerceIn(0, rest.size), template) }
        }
        override fun remove(id: String) { flow.value = flow.value.filter { it.id != id } }
    }

    private class Watch : WatchlistRepository {
        val flow = MutableStateFlow(WatchSettings())
        override val watch: StateFlow<WatchSettings> = flow
        override fun save(settings: WatchSettings) { flow.value = settings }
    }

    private class Settings : SettingsRepository {
        val flow = MutableStateFlow(AppSettings())
        override val settings: StateFlow<AppSettings> = flow
        override fun setScreenProtection(enabled: Boolean) = Unit
        override fun setThemeMode(mode: com.zyke.message.domain.model.ThemeMode) = Unit
        override fun setFetchLogos(enabled: Boolean) = Unit
        override fun setLiveAlerts(enabled: Boolean) = Unit
        override fun setAppLock(enabled: Boolean) = Unit
        override fun setMorningDigest(enabled: Boolean) = Unit
    }

    private val layout = Layout()
    private val triage = Triage()
    private val limits = InMemoryCardLimits()
    private val paid = Paid()
    private val taught = Taught()
    private val watch = Watch()
    private val settings = Settings()

    private fun viewModel() = HomeSetupViewModel(layout, triage, limits, paid, taught, watch, settings, InMemoryBalanceCheck())

    private fun format(id: String) = LearnedTemplate(id, "bank", "pay (\\d+)", TemplateGroups(1), isReceived = false)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun startsCalmWithNothingChosen() {
        val state = viewModel().state.value
        assertTrue(state.layout.isCalm)
        assertFalse(state.marketWatchOn)
        assertTrue(state.cardLimits.isEmpty() && state.paidBills.isEmpty() && state.taughtFormats.isEmpty())
        assertNull(state.lowBalanceFloor)
        assertNull(state.balanceRefresh)
    }

    @Test fun theLayoutAndTheDeckOrderAreSavedAndShown() {
        val model = viewModel()
        val own = HomeLayout.CALM.with(com.zyke.message.domain.home.HomeSection.entries.first(), true)
        model.onIntent(Intent.SaveLayout(own))
        assertEquals(own, layout.flow.value)
        assertEquals(own, model.state.value.layout)
        val deck = TriageSettings().moved(TriageSettings().orderedIds().first(), 1)
        model.onIntent(Intent.SaveTriage(deck))
        assertEquals(deck, model.state.value.triage)
    }

    @Test fun aCardLimitIsSetAndTakenAway() {
        val model = viewModel()
        model.onIntent(Intent.SetCardLimit("hdfc-5580", 50_000L))
        assertEquals(50_000L, model.state.value.cardLimits["hdfc-5580"])
        model.onIntent(Intent.ClearCardLimit("hdfc-5580"))
        assertTrue(model.state.value.cardLimits.isEmpty())
    }

    @Test fun aBillMarkedPaidIsKeptAndCanBeBroughtBack() {
        val model = viewModel()
        val bill = PaidBill("paid:rent", "attn:rent", "Rent", BigDecimal("20000"), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 2))
        model.onIntent(Intent.RecordPaidBill(bill))
        assertEquals(listOf(bill), model.state.value.paidBills)
        model.onIntent(Intent.RemovePaidBill("paid:rent"))
        assertTrue(model.state.value.paidBills.isEmpty())
    }

    @Test fun aTaughtFormatIsAddedAtItsPlaceAndRemoved() {
        val model = viewModel()
        model.onIntent(Intent.AddTaughtFormat(format("a")))
        model.onIntent(Intent.AddTaughtFormat(format("b")))
        model.onIntent(Intent.AddTaughtFormat(format("c"), 0))
        assertEquals(listOf("c", "a", "b"), model.state.value.taughtFormats.map { it.id })
        model.onIntent(Intent.RemoveTaughtFormat("a"))
        assertEquals(listOf("c", "b"), model.state.value.taughtFormats.map { it.id })
    }

    @Test fun marketWatchAndTheBalanceFloorFollowTheirSettings() {
        val model = viewModel()
        watch.flow.value = WatchSettings(enabled = true)
        settings.flow.value = AppSettings(lowBalanceFloor = BigDecimal("5000"))
        assertTrue(model.state.value.marketWatchOn)
        assertEquals(BigDecimal("5000"), model.state.value.lowBalanceFloor)
    }
}
