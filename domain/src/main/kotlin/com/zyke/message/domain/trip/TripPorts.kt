package com.zyke.message.domain.trip

import com.zyke.message.domain.flight.BookedFlight
import com.zyke.message.domain.train.BookedTrain

/**
 * What a screen asks of the live trip notification (the alarm, the in-flight or on-train notification) without knowing how it is
 * built: the implementation is in `notifications` and is installed by the `Application`, like the other ports.
 */
interface TripTrackingPort<in T> {
    /** Home or a trip screen is in front: write the trips found in texts down for the alarm, set it, and start the notification if one is due. */
    fun onForeground(fromTexts: List<T>)

    /** A trip was added by hand: it is tracked again if it had been stopped, the alarm follows it and the notification starts if it is due. */
    fun manualSaved(key: String)

    /** A switch or the list of trips changed: set the one alarm again. */
    fun rearm()
}

/** Tracking that does nothing: what a preview, a test and the demo see. */
object NoTripTracking : TripTrackingPort<Any?> {
    override fun onForeground(fromTexts: List<Any?>) = Unit
    override fun manualSaved(key: String) = Unit
    override fun rearm() = Unit
}

/** What the phone's own settings say about Live Updates and the lock screen, and the buttons that open them. */
interface LiveUpdatesPort {
    /** True or false on Android 16 or later; null when there is nothing to say. */
    fun canPost(): Boolean?

    /** The phone hides notification content on the lock screen, which wins over the app's own switch. */
    fun lockScreenHidesContent(): Boolean

    fun openSettings(): Boolean
    fun openLockScreenSettings(): Boolean
}

/** No system pages to read or open. */
object NoLiveUpdates : LiveUpdatesPort {
    override fun canPost(): Boolean? = null
    override fun lockScreenHidesContent(): Boolean = false
    override fun openSettings(): Boolean = false
    override fun openLockScreenSettings(): Boolean = false
}

/** The trip notification ports of the process; [install]ed by the `Application`, inert until then. */
object AppTripTracking {
    @Volatile
    var flights: TripTrackingPort<BookedFlight> = NoTripTracking
        private set

    @Volatile
    var trains: TripTrackingPort<BookedTrain> = NoTripTracking
        private set

    @Volatile
    var liveUpdates: LiveUpdatesPort = NoLiveUpdates
        private set

    fun install(flights: TripTrackingPort<BookedFlight>, trains: TripTrackingPort<BookedTrain>, liveUpdates: LiveUpdatesPort) {
        this.flights = flights
        this.trains = trains
        this.liveUpdates = liveUpdates
    }
}
