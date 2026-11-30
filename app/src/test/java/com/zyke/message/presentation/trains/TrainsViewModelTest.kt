package com.zyke.message.presentation.trains

import com.zyke.message.domain.train.BookedTrain
import com.zyke.message.domain.train.ManualTrain
import com.zyke.message.domain.train.ManualTrainStore
import com.zyke.message.domain.train.TrainLive
import com.zyke.message.domain.train.TrainLiveSource
import com.zyke.message.domain.train.TrainLiveState
import com.zyke.message.domain.train.TrainLookup
import com.zyke.message.domain.trip.TripTrackingPort
import com.zyke.message.presentation.trains.TrainsContract.Effect
import com.zyke.message.presentation.trains.TrainsContract.Intent
import com.zyke.message.presentation.trains.TrainsContract.Lookup
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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
class TrainsViewModelTest {
    private class Source : TrainLiveSource {
        override val live = MutableStateFlow(TrainLiveState())
        override val liveEnabled = MutableStateFlow(false)
        override val trackingEnabled = MutableStateFlow(true)
        override val hasKey = MutableStateFlow(false)
        override val requestsToday = MutableStateFlow(0)
        var key: String? = null
        var answer: TrainLookup? = null
        var syncs = 0
        val refreshed = ArrayList<Pair<List<BookedTrain>, Boolean>>()
        override fun setLiveEnabled(on: Boolean) { if (on && !hasKey.value) return; liveEnabled.value = on }
        override fun setTrackingEnabled(on: Boolean) { trackingEnabled.value = on }
        override fun saveKey(raw: String): Boolean {
            if (raw.length < 8) return false
            key = raw
            hasKey.value = true
            return true
        }
        override fun clearKey() { key = null; hasKey.value = false; liveEnabled.value = false }
        override fun maskedKey(): String = key?.let { "••••" + it.takeLast(4) }.orEmpty()
        override fun syncDay() { syncs += 1 }
        override suspend fun lookup(train: BookedTrain): TrainLookup? = answer
        override suspend fun refresh(trains: List<BookedTrain>, manual: Boolean) { refreshed += trains to manual }
    }

    private class Tracking : TripTrackingPort<BookedTrain> {
        val events = ArrayList<String>()
        override fun onForeground(fromTexts: List<BookedTrain>) { events += "foreground ${fromTexts.size}" }
        override fun manualSaved(key: String) { events += "saved $key" }
        override fun rearm() { events += "rearm" }
    }

    private val source = Source()
    private val store = ManualTrainStore()
    private val tracking = Tracking()
    private val day = LocalDate.of(2026, 11, 12)
    private val train = ManualTrain("m1", "12633", day)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(demo: Boolean = false) = TrainsViewModel(source, store, tracking, demo)

    @Test fun startsFromTheSourceAndTheSavedJourneys() {
        source.saveKey("abcdefgh12")
        source.liveEnabled.value = true
        store.save(train)
        val state = viewModel().state.value
        assertTrue(state.liveEnabled)
        assertTrue(state.hasKey)
        assertEquals("••••gh12", state.maskedKey)
        assertEquals(listOf(train), state.manual)
    }

    @Test fun theKeyNeverReachesTheState_onlyAMask() {
        val vm = viewModel()
        vm.onIntent(Intent.SaveKey("abcdefgh12"))
        assertFalse(vm.state.value.toString().contains("abcdefgh12"))
        assertFalse(Intent.SaveKey("abcdefgh12").toString().contains("abcdefgh12"))
    }

    @Test fun aKeptKeyShowsAMask_bumpsTheVersion_andMovesTheAlarm() {
        val vm = viewModel()
        vm.onIntent(Intent.SaveKey("abcdefgh12"))
        assertTrue(vm.state.value.hasKey)
        assertEquals("••••gh12", vm.state.value.maskedKey)
        assertEquals(1, vm.state.value.keyVersion)
        assertEquals(listOf("rearm"), tracking.events)
        vm.onIntent(Intent.SaveKey("zyxwvuts99"))
        assertEquals("••••ts99", vm.state.value.maskedKey)
        assertEquals(2, vm.state.value.keyVersion)
    }

    @Test fun aKeyThatCannotBeKeptChangesNothing() {
        val vm = viewModel()
        vm.onIntent(Intent.SaveKey("short"))
        assertFalse(vm.state.value.hasKey)
        assertEquals(0, vm.state.value.keyVersion)
        assertTrue(tracking.events.isEmpty())
    }

    @Test fun clearingTheKeyTurnsLiveStatusOff_andMovesTheAlarm() {
        val vm = viewModel()
        vm.onIntent(Intent.SaveKey("abcdefgh12"))
        vm.onIntent(Intent.SetLiveEnabled(true))
        assertTrue(vm.state.value.liveEnabled)
        vm.onIntent(Intent.ClearKey)
        assertFalse(vm.state.value.hasKey)
        assertFalse(vm.state.value.liveEnabled)
        assertEquals("", vm.state.value.maskedKey)
    }

    @Test fun theSwitchNeedsAKey_exceptInTheDemoWhichHasNone() {
        val vm = viewModel()
        assertFalse(vm.state.value.canSwitchLive)
        vm.onIntent(Intent.SaveKey("abcdefgh12"))
        assertTrue(vm.state.value.canSwitchLive)
        assertFalse(viewModel(demo = true).state.value.canSwitchLive)
        assertTrue(viewModel(demo = true).state.value.liveOn)
    }

    @Test fun theFormNeverLooksUpInTheDemo() {
        source.saveKey("abcdefgh12")
        source.liveEnabled.value = true
        assertTrue(viewModel().state.value.canLookUp)
        assertFalse(viewModel(demo = true).state.value.canLookUp)
    }

    @Test fun settingsBringsTheDaysCountUpToDate() {
        val vm = viewModel()
        vm.onIntent(Intent.SettingsShown)
        source.requestsToday.value = 7
        assertEquals(1, source.syncs)
        assertEquals(7, vm.state.value.requestsToday)
    }

    @Test fun refreshAsksTheSourceAndKeepsTheManualFlag() {
        val vm = viewModel()
        vm.onIntent(Intent.Refresh(listOf(train.toBooked())))
        vm.onIntent(Intent.Refresh(listOf(train.toBooked()), manual = true))
        assertEquals(listOf(false, true), source.refreshed.map { it.second })
    }

    @Test fun homeStartsTheNotificationOnlyOutsideTheDemo() {
        viewModel().onIntent(Intent.HomeShown(listOf(train.toBooked())))
        viewModel(demo = true).onIntent(Intent.HomeShown(listOf(train.toBooked())))
        assertEquals(listOf("foreground 1"), tracking.events)
    }

    @Test fun savingKeepsTheJourney_tracksIt_andSaysSo() = runTest {
        val vm = viewModel()
        vm.onIntent(Intent.Save(train, added = false))
        assertEquals(listOf(train), vm.state.value.manual)
        assertEquals(listOf("saved ${train.key}"), tracking.events)
        assertEquals(Effect.Saved(added = false), vm.effects.first())
    }

    @Test fun removingOffersUndo_andUndoBringsTheJourneyBack() = runTest {
        store.save(train)
        val vm = viewModel()
        vm.onIntent(Intent.Remove(train))
        assertTrue(vm.state.value.manual.isEmpty())
        assertEquals(Effect.Removed(train), vm.effects.first())
        vm.onIntent(Intent.UndoRemove(train))
        assertEquals(listOf(train), store.trains.value)
    }

    @Test fun aLookUpKeepsWhatItFound_orLeavesTheJourneySavable() {
        val found = TrainLive(trainName = "KANYAKUMARI EXP")
        source.answer = TrainLookup.Found(found)
        val vm = viewModel()
        vm.onIntent(Intent.LookUp(train.toBooked()))
        assertEquals(Lookup.Found(found), vm.state.value.lookup)
        source.answer = TrainLookup.NotFound
        vm.onIntent(Intent.LookUp(train.toBooked()))
        assertEquals(Lookup.Unconfirmed, vm.state.value.lookup)
        vm.onIntent(Intent.ResetLookup)
        assertEquals(Lookup.Idle, vm.state.value.lookup)
    }
}
