package com.zyke.message.notifications

import android.content.Context
import com.zyke.message.ZykeMessagesApplication
import com.zyke.message.domain.flight.BookedFlight
import com.zyke.message.domain.train.BookedTrain
import com.zyke.message.domain.trip.LiveUpdatesPort
import com.zyke.message.domain.trip.TripTrackingPort

/** The flight notification behind the domain port: what a screen asks of it is done by [FlightTrackingControl]. */
class FlightTrackingAdapter(context: Context) : TripTrackingPort<BookedFlight> {
    private val app = context.applicationContext

    override fun onForeground(fromTexts: List<BookedFlight>) = FlightTrackingControl.onForeground(app, fromTexts)

    override fun manualSaved(key: String) {
        val plan = (app as ZykeMessagesApplication).container.flightPlan
        // A flight that was stopped, then added again, is tracked again. Sets the alarm for it, and starts the service if it is already due.
        plan.resume(key)
        FlightTrackingControl.onForeground(app, plan.fromTexts())
    }

    override fun rearm() = FlightTrackingControl.rearm(app)
}

/** The train notification behind the domain port: what a screen asks of it is done by [TrainTrackingControl]. */
class TrainTrackingAdapter(context: Context) : TripTrackingPort<BookedTrain> {
    private val app = context.applicationContext

    override fun onForeground(fromTexts: List<BookedTrain>) = TrainTrackingControl.onForeground(app, fromTexts)

    override fun manualSaved(key: String) {
        val plan = (app as ZykeMessagesApplication).container.trainPlan
        // A journey that was stopped, then added again, is tracked again.
        plan.resume(key)
        TrainTrackingControl.onForeground(app, plan.fromTexts())
    }

    override fun rearm() = TrainTrackingControl.rearm(app)
}

/** What the phone's settings say about Live Updates and the lock screen, read and opened through [LiveUpdates]. */
class LiveUpdatesAdapter(context: Context) : LiveUpdatesPort {
    private val app = context.applicationContext

    override fun canPost(): Boolean? = LiveUpdates.canPost(app)
    override fun lockScreenHidesContent(): Boolean = LiveUpdates.lockScreenHidesContent(app)
    override fun openSettings(): Boolean = LiveUpdates.openSettings(app)
    override fun openLockScreenSettings(): Boolean = LiveUpdates.openLockScreenSettings(app)
}
