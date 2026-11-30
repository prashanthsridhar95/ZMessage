package com.zyke.message.presentation.flights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.flight.BookedFlight
import com.zyke.message.domain.flight.FlightLiveSource
import com.zyke.message.domain.flight.FlightLookup
import com.zyke.message.domain.flight.ManualFlight
import com.zyke.message.domain.flight.ManualFlightRepository
import com.zyke.message.domain.trip.TripTrackingPort
import com.zyke.message.presentation.flights.FlightsContract.Effect
import com.zyke.message.presentation.flights.FlightsContract.Intent
import com.zyke.message.presentation.flights.FlightsContract.Lookup
import com.zyke.message.presentation.flights.FlightsContract.State
import com.zyke.message.presentation.mvi.MviViewModel
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * Holds what the flight card, the flight sheet, the form for a flight added by hand and the Settings switches show, and does what
 * they ask: switch live status on or off (the alarm follows), ask the live source, save and remove hand-made flights (with Undo) and
 * look a new one up. The live source asks the internet only when live status is on and never in the demo; this class adds nothing to that.
 */
class FlightsViewModel(
    private val source: FlightLiveSource,
    private val manual: ManualFlightRepository,
    private val tracking: TripTrackingPort<BookedFlight>,
    private val demo: Boolean
) : MviViewModel<State, Intent, Effect>(
    State(
        liveEnabled = source.liveEnabled.value, trackingEnabled = source.trackingEnabled.value, lockScreenDetails = source.lockScreenDetails.value,
        live = source.live.value, manual = manual.flights.value, demo = demo
    )
) {
    init {
        follow(source.live) { copy(live = it) }
        follow(source.liveEnabled) { copy(liveEnabled = it) }
        follow(source.trackingEnabled) { copy(trackingEnabled = it) }
        follow(source.lockScreenDetails) { copy(lockScreenDetails = it) }
        follow(manual.flights) { copy(manual = it) }
    }

    private fun <T> follow(flow: Flow<T>, patch: State.(T) -> State) {
        viewModelScope.launch { flow.collect { value -> reduce { patch(this, value) } } }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.SetLiveEnabled -> {
                source.setLiveEnabled(intent.on)
                tracking.rearm()
            }
            is Intent.SetTrackingEnabled -> {
                source.setTrackingEnabled(intent.on)
                tracking.rearm()
            }
            is Intent.SetLockScreenDetails -> source.setLockScreenDetails(intent.on)
            is Intent.Refresh -> viewModelScope.launch { source.refresh(intent.flights, intent.zone, intent.manual) }
            is Intent.HomeShown -> if (!demo) tracking.onForeground(intent.fromTexts)
            is Intent.LookUp -> lookUp(intent.flight, intent.zone)
            Intent.ResetLookup -> reduce { copy(lookup = Lookup.Idle) }
            is Intent.Save -> save(intent.flight, intent.added)
            is Intent.Remove -> remove(intent.flight)
            is Intent.UndoRemove -> {
                manual.save(intent.flight)
                tracking.rearm()
            }
        }
    }

    private fun lookUp(flight: BookedFlight, zone: ZoneId) {
        reduce { copy(lookup = Lookup.Looking) }
        viewModelScope.launch {
            val answer = source.lookup(flight, zone)
            val result = if (answer is FlightLookup.Found) Lookup.Found(answer.status) else Lookup.Unconfirmed
            // The form may have been changed or closed while the answer was on its way: then it means nothing.
            reduce { if (lookup is Lookup.Looking) copy(lookup = result) else this }
        }
    }

    private fun save(flight: ManualFlight, added: Boolean) {
        manual.save(flight)
        tracking.manualSaved(flight.key)
        emitEffect(Effect.Saved(added))
    }

    private fun remove(flight: ManualFlight) {
        val removed = manual.remove(flight.id) ?: return
        tracking.rearm()
        emitEffect(Effect.Removed(removed))
    }

    class Factory(
        private val source: FlightLiveSource,
        private val manual: ManualFlightRepository,
        private val tracking: TripTrackingPort<BookedFlight>,
        private val demo: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = FlightsViewModel(source, manual, tracking, demo) as T
    }
}
