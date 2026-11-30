package com.zyke.message.di

import android.content.Context

/** Live flight and train status, the journeys added by hand, and the ones found in texts. */
interface TripsParts {
    /** Live flight status: off until switched on in Settings; in the demo it is made up from the clock and never asks the network. */
    val flights: com.zyke.message.data.flights.FlightService
    /** Flights the person added by hand (in memory only in the demo, like every store here). */
    val manualFlights: com.zyke.message.domain.flight.ManualFlightRepository
    /** The flights found in texts, written down for the alarm and the tracking service; bookkeeping, not in backups. */
    val flightPlan: com.zyke.message.data.flights.FlightPlanStore
    /** Live train status: off until switched on in Settings; in the demo it is made up from the clock and never asks the network. */
    val trains: com.zyke.message.data.trains.TrainService
    /** Train journeys the person added by hand (in memory only in the demo, like every store here). */
    val manualTrains: com.zyke.message.domain.train.ManualTrainRepository
    /** The journeys found in texts, written down for the alarm and the tracking service; bookkeeping, not in backups. */
    val trainPlan: com.zyke.message.data.trains.TrainPlanStore
}

internal class TripsModule(private val context: Context, private val demo: Boolean) : TripsParts {
    override val flights by lazy { com.zyke.message.data.flights.FlightService(com.zyke.message.data.flights.FlightSettings(context), demo) }
    override val manualFlights: com.zyke.message.domain.flight.ManualFlightRepository by lazy { com.zyke.message.data.repository.ManualFlightRepositoryImpl(context) }
    override val flightPlan by lazy { com.zyke.message.data.flights.FlightPlanStore(context) }
    override val trains by lazy { com.zyke.message.data.trains.TrainService(com.zyke.message.data.trains.TrainSettings(context), demo) }
    override val manualTrains: com.zyke.message.domain.train.ManualTrainRepository by lazy { com.zyke.message.data.repository.ManualTrainRepositoryImpl(context) }
    override val trainPlan by lazy { com.zyke.message.data.trains.TrainPlanStore(context) }
}
