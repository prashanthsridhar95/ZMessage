package com.zyke.message.presentation.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable

/**
 * What the trips on Home have open: a flight's or a train's sheet, the form for a trip added by hand, and the one "Add a trip"
 * choice that asks flight or train. Kept across rotation.
 */
@Stable
internal class TripSheetState(
    flightOpenState: MutableState<String?>,
    flightEditorState: MutableState<String?>,
    trainOpenState: MutableState<String?>,
    trainEditorState: MutableState<String?>,
    tripChoiceState: MutableState<Boolean>
) {
    var flightOpen by flightOpenState

    /** The form for a flight added by hand: "new", or the id of the one being changed. */
    var flightEditor by flightEditorState
    var trainOpen by trainOpenState
    var trainEditor by trainEditorState
    var tripChoice by tripChoiceState
}

/** The trips' sheet state, and the requests that open them (a notification, the widget's "Add a trip"). */
@Composable
internal fun rememberTripSheetState(): TripSheetState {
    val flightOpen = rememberSaveable { mutableStateOf<String?>(null) }
    val flightEditor = rememberSaveable { mutableStateOf<String?>(null) }
    val trainOpen = rememberSaveable { mutableStateOf<String?>(null) }
    val trainEditor = rememberSaveable { mutableStateOf<String?>(null) }
    val tripChoice = rememberSaveable { mutableStateOf(false) }
    val trips = remember { TripSheetState(flightOpen, flightEditor, trainOpen, trainEditor, tripChoice) }
    // A flight notification opens that flight's sheet.
    val requestedFlight = com.zyke.message.presentation.flights.FlightRequests.pending.value
    LaunchedEffect(requestedFlight) {
        if (requestedFlight != null) {
            trips.flightOpen = requestedFlight
            com.zyke.message.presentation.flights.FlightRequests.pending.value = null
        }
    }
    // Trains on their day of travel, the same way; and the one "Add a trip" entry that asks flight or train.
    val requestedTrain = com.zyke.message.presentation.trains.TrainRequests.pending.value
    LaunchedEffect(requestedTrain) {
        if (requestedTrain != null) {
            trips.trainOpen = requestedTrain
            com.zyke.message.presentation.trains.TrainRequests.pending.value = null
        }
    }
    val chooseTrip = com.zyke.message.presentation.trains.TripRequests.chooseRequested.value
    LaunchedEffect(chooseTrip) {
        if (chooseTrip) {
            trips.tripChoice = true
            com.zyke.message.presentation.trains.TripRequests.chooseRequested.value = false
        }
    }
    val addFlight = com.zyke.message.presentation.flights.FlightRequests.addRequested.value
    LaunchedEffect(addFlight) {
        if (addFlight) {
            trips.flightEditor = com.zyke.message.presentation.flights.NEW_FLIGHT
            com.zyke.message.presentation.flights.FlightRequests.addRequested.value = false
        }
    }
    return trips
}

/** The sheets of the trips that are open. */
@Composable
internal fun TripSheets(
    trips: TripSheetState,
    flightsToday: com.zyke.message.presentation.flights.FlightsToday,
    trainsToday: com.zyke.message.presentation.trains.TrainsToday
) {
    trips.flightOpen?.let { key ->
        com.zyke.message.presentation.flights.FlightSheet(
            key, flightsToday, onDismiss = { trips.flightOpen = null },
            onEdit = { id -> trips.flightOpen = null; trips.flightEditor = id }
        )
    }
    trips.flightEditor?.let { id -> com.zyke.message.presentation.flights.ManualFlightSheetHost(id) { trips.flightEditor = null } }
    trips.trainOpen?.let { key ->
        com.zyke.message.presentation.trains.TrainSheet(
            key, trainsToday, onDismiss = { trips.trainOpen = null },
            onEdit = { id -> trips.trainOpen = null; trips.trainEditor = id }
        )
    }
    trips.trainEditor?.let { id -> com.zyke.message.presentation.trains.ManualTrainSheetHost(id) { trips.trainEditor = null } }
    if (trips.tripChoice) {
        com.zyke.message.presentation.trains.TripChoiceSheet(
            onFlight = { trips.tripChoice = false; trips.flightEditor = com.zyke.message.presentation.flights.NEW_FLIGHT },
            onTrain = { trips.tripChoice = false; trips.trainEditor = com.zyke.message.presentation.trains.NEW_TRAIN },
            onDismiss = { trips.tripChoice = false }
        )
    }
}
