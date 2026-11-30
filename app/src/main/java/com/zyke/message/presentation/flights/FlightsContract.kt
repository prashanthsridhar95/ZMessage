package com.zyke.message.presentation.flights

import com.zyke.message.domain.flight.BookedFlight
import com.zyke.message.domain.flight.FlightLive
import com.zyke.message.domain.flight.LiveStatus
import com.zyke.message.domain.flight.ManualFlight
import java.time.ZoneId

/**
 * Flights: the live status and the switches around it (Home's card and sheet, Settings), and the flights the person adds by hand.
 * One state serves all of them; the look-up in the form is the only thing that is "in progress" here.
 */
object FlightsContract {
    data class State(
        /** Live flight status is switched on (in the demo it is always on: see [liveOn]). */
        val liveEnabled: Boolean = false,
        val trackingEnabled: Boolean = false,
        val lockScreenDetails: Boolean = true,
        val live: FlightLive = FlightLive(),
        /** The flights added by hand, soonest first. */
        val manual: List<ManualFlight> = emptyList(),
        val demo: Boolean = false,
        val lookup: Lookup = Lookup.Idle
    ) {
        /** Live status shows: switched on, or this is the demo, which makes it up. */
        val liveOn: Boolean get() = liveEnabled || demo

        /** The form may ask the live source about a flight being added. Never in the demo. */
        val canLookUp: Boolean get() = liveEnabled && !demo
    }

    /** What the look-up in the form came to; kept only while the form is open. */
    sealed interface Lookup {
        data object Idle : Lookup
        data object Looking : Lookup
        data class Found(val status: LiveStatus) : Lookup
        /** Not found, unreadable or not reachable: the flight can still be saved. */
        data object Unconfirmed : Lookup
    }

    sealed interface Intent {
        data class SetLiveEnabled(val on: Boolean) : Intent
        data class SetTrackingEnabled(val on: Boolean) : Intent
        data class SetLockScreenDetails(val on: Boolean) : Intent

        /** Ask the live source about [flights] now; [manual] is a tap on Refresh, which may ask again sooner. */
        data class Refresh(val flights: List<BookedFlight>, val zone: ZoneId, val manual: Boolean = false) : Intent

        /** Home is in front with these flights found in texts: the alarm and the notification follow. Nothing happens in the demo. */
        data class HomeShown(val fromTexts: List<BookedFlight>) : Intent

        data class LookUp(val flight: BookedFlight, val zone: ZoneId) : Intent
        data object ResetLookup : Intent
        data class Save(val flight: ManualFlight, val added: Boolean) : Intent
        data class Remove(val flight: ManualFlight) : Intent
        data class UndoRemove(val flight: ManualFlight) : Intent
    }

    sealed interface Effect {
        /** A flight was saved: say so quietly. */
        data class Saved(val added: Boolean) : Effect

        /** A flight was removed: say so, with Undo, which sends [Intent.UndoRemove]. */
        data class Removed(val flight: ManualFlight) : Effect
    }
}
