package com.zyke.message.presentation.flights

import com.zyke.message.domain.flight.BookedFlight
import com.zyke.message.domain.flight.FlightLive
import com.zyke.message.domain.flight.FlightLiveSource
import com.zyke.message.domain.flight.FlightLookup
import com.zyke.message.domain.flight.FlightStatusKind
import com.zyke.message.domain.flight.LiveStatus
import com.zyke.message.domain.flight.ManualFlight
import com.zyke.message.domain.flight.ManualFlightStore
import com.zyke.message.domain.trip.TripTrackingPort
import com.zyke.message.presentation.flights.FlightsContract.Effect
import com.zyke.message.presentation.flights.FlightsContract.Intent
import com.zyke.message.presentation.flights.FlightsContract.Lookup
import java.time.LocalDate
import java.time.ZoneId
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
class FlightsViewModelTest {
    private class Source : FlightLiveSource {
        override val live = MutableStateFlow(FlightLive())
        override val liveEnabled = MutableStateFlow(false)
        override val trackingEnabled = MutableStateFlow(true)
        override val lockScreenDetails = MutableStateFlow(true)
        var answer: FlightLookup? = null
        val refreshed = ArrayList<Triple<List<BookedFlight>, ZoneId, Boolean>>()
        override fun setLiveEnabled(on: Boolean) { liveEnabled.value = on }
        override fun setTrackingEnabled(on: Boolean) { trackingEnabled.value = on }
        override fun setLockScreenDetails(on: Boolean) { lockScreenDetails.value = on }
        override suspend fun lookup(flight: BookedFlight, zone: ZoneId): FlightLookup? = answer
        override suspend fun refresh(flights: List<BookedFlight>, zone: ZoneId, manual: Boolean) { refreshed += Triple(flights, zone, manual) }
    }

    private class Tracking : TripTrackingPort<BookedFlight> {
        val events = ArrayList<String>()
        override fun onForeground(fromTexts: List<BookedFlight>) { events += "foreground ${fromTexts.size}" }
        override fun manualSaved(key: String) { events += "saved $key" }
        override fun rearm() { events += "rearm" }
    }

    private val source = Source()
    private val store = ManualFlightStore()
    private val tracking = Tracking()
    private val ist = ZoneId.of("Asia/Kolkata")
    private val day = LocalDate.of(2026, 11, 12)
    private val flight = ManualFlight("m1", "6E", "2345", day)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(demo: Boolean = false) = FlightsViewModel(source, store, tracking, demo)

    @Test fun startsFromTheSourceAndTheSavedFlights() {
        source.liveEnabled.value = true
        store.save(flight)
        val state = viewModel().state.value
        assertTrue(state.liveEnabled)
        assertTrue(state.trackingEnabled)
        assertEquals(listOf(flight), state.manual)
        assertFalse(state.demo)
    }

    @Test fun followsTheSourceAsItChanges() {
        val vm = viewModel()
        val failed = FlightLive(failed = setOf("6E2345|2026-11-12"), loading = true)
        source.live.value = failed
        source.lockScreenDetails.value = false
        store.save(flight)
        assertEquals(failed, vm.state.value.live)
        assertFalse(vm.state.value.lockScreenDetails)
        assertEquals(listOf(flight), vm.state.value.manual)
    }

    @Test fun switchesChangeTheSourceAndMoveTheAlarm() {
        val vm = viewModel()
        vm.onIntent(Intent.SetLiveEnabled(true))
        assertTrue(source.liveEnabled.value)
        assertTrue(vm.state.value.liveEnabled)
        vm.onIntent(Intent.SetTrackingEnabled(false))
        assertFalse(source.trackingEnabled.value)
        vm.onIntent(Intent.SetLockScreenDetails(false))
        assertFalse(vm.state.value.lockScreenDetails)
        // The two that decide whether a notification follows the flight set the one alarm again; the lock-screen one does not.
        assertEquals(listOf("rearm", "rearm"), tracking.events)
    }

    @Test fun theDemoIsAlwaysLive_butNeverLooksAFlightUpOnTheNetwork() {
        val demo = viewModel(demo = true).state.value
        assertTrue(demo.liveOn)
        assertFalse(demo.canLookUp)
        val off = viewModel().state.value
        assertFalse(off.liveOn)
        assertFalse(off.canLookUp)
        source.liveEnabled.value = true
        val on = viewModel().state.value
        assertTrue(on.liveOn)
        assertTrue(on.canLookUp)
    }

    @Test fun refreshAsksTheSourceAndKeepsTheManualFlag() {
        val vm = viewModel()
        val booked = flight.toBooked()
        vm.onIntent(Intent.Refresh(listOf(booked), ist))
        vm.onIntent(Intent.Refresh(listOf(booked), ist, manual = true))
        assertEquals(listOf(false, true), source.refreshed.map { it.third })
        assertEquals(listOf(booked), source.refreshed.first().first)
    }

    @Test fun homeStartsTheNotificationOnlyOutsideTheDemo() {
        viewModel().onIntent(Intent.HomeShown(listOf(flight.toBooked())))
        viewModel(demo = true).onIntent(Intent.HomeShown(listOf(flight.toBooked())))
        assertEquals(listOf("foreground 1"), tracking.events)
    }

    @Test fun savingKeepsTheFlight_tracksIt_andSaysSo() = runTest {
        val vm = viewModel()
        vm.onIntent(Intent.Save(flight, added = true))
        assertEquals(listOf(flight), store.flights.value)
        assertEquals(listOf(flight), vm.state.value.manual)
        assertEquals(listOf("saved ${flight.key}"), tracking.events)
        assertEquals(Effect.Saved(added = true), vm.effects.first())
    }

    @Test fun removingOffersUndo_andUndoBringsTheFlightBack() = runTest {
        store.save(flight)
        val vm = viewModel()
        vm.onIntent(Intent.Remove(flight))
        assertTrue(store.flights.value.isEmpty())
        assertEquals(Effect.Removed(flight), vm.effects.first())
        vm.onIntent(Intent.UndoRemove(flight))
        assertEquals(listOf(flight), store.flights.value)
        assertEquals(listOf("rearm", "rearm"), tracking.events)
    }

    @Test fun removingAFlightThatIsGoneSaysNothing() {
        val vm = viewModel()
        vm.onIntent(Intent.Remove(flight))
        assertTrue(tracking.events.isEmpty())
    }

    @Test fun aLookUpThatFindsTheFlightKeepsWhatItFound() {
        val status = LiveStatus(FlightStatusKind.SCHEDULED, originCode = "DEL", destinationCode = "MAA")
        source.answer = FlightLookup.Found(status)
        val vm = viewModel()
        vm.onIntent(Intent.LookUp(flight.toBooked(), ist))
        assertEquals(Lookup.Found(status), vm.state.value.lookup)
    }

    @Test fun aLookUpThatCannotConfirmLeavesTheFlightSavable() {
        source.answer = null
        val vm = viewModel()
        vm.onIntent(Intent.LookUp(flight.toBooked(), ist))
        assertEquals(Lookup.Unconfirmed, vm.state.value.lookup)
        vm.onIntent(Intent.ResetLookup)
        assertEquals(Lookup.Idle, vm.state.value.lookup)
    }

    @Test fun anAnswerThatArrivesAfterTheFormWasChangedIsDropped() = runTest {
        val gate = kotlinx.coroutines.CompletableDeferred<FlightLookup?>()
        val slow = object : FlightLiveSource by source {
            override suspend fun lookup(flight: BookedFlight, zone: ZoneId): FlightLookup? = gate.await()
        }
        val vm = FlightsViewModel(slow, store, tracking, demo = false)
        vm.onIntent(Intent.LookUp(flight.toBooked(), ist))
        assertEquals(Lookup.Looking, vm.state.value.lookup)
        vm.onIntent(Intent.ResetLookup)
        gate.complete(FlightLookup.Found(LiveStatus(FlightStatusKind.SCHEDULED)))
        assertEquals(Lookup.Idle, vm.state.value.lookup)
    }
}
