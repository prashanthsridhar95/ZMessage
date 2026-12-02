package com.zyke.message.domain.calendar

import com.zyke.message.domain.flight.BookedFlight
import com.zyke.message.domain.train.BookedTrain
import java.time.LocalDate
import java.time.LocalTime

enum class TripMode(val label: String) { FLIGHT("Flight"), TRAIN("Train") }

/** A flight or train of Zyke Message's trips, drawn read only on the calendar. Opening it opens Zyke Message. */
data class TripItem(
    val id: String,
    val mode: TripMode,
    val date: LocalDate,
    val time: LocalTime?,
    val title: String,
    val subtitle: String
)

/** Where the calendar's "Trips" layer comes from: the flights and trains Zyke Message found in texts or the person added by hand. */
interface TripsPlanSource {
    suspend fun trips(from: LocalDate, toExclusive: LocalDate): List<TripItem>
}

object NoTripsPlanSource : TripsPlanSource {
    override suspend fun trips(from: LocalDate, toExclusive: LocalDate): List<TripItem> = emptyList()
}

/** Turns booked flights and trains into [TripItem]s inside a window of days. Pure. */
object TripItems {
    fun flights(flights: List<BookedFlight>, from: LocalDate, toExclusive: LocalDate): List<TripItem> =
        flights.filter { inWindow(it.date, from, toExclusive) }.map { flight ->
            val route = listOfNotNull(flight.origin?.label, flight.destination?.label).joinToString(" to ")
            TripItem(
                id = "flight-${flight.key}", mode = TripMode.FLIGHT, date = flight.date, time = flight.newDeparture ?: flight.departure,
                title = listOf(flight.code, route).filter { it.isNotBlank() }.joinToString(" "),
                subtitle = listOfNotNull(
                    flight.airline.name.takeIf { it.isNotBlank() }, flight.terminal?.let { "Terminal $it" }, flight.gate?.let { "Gate $it" }
                ).joinToString(", ").ifBlank { TripMode.FLIGHT.label }
            )
        }

    fun trains(trains: List<BookedTrain>, from: LocalDate, toExclusive: LocalDate): List<TripItem> =
        trains.filter { inWindow(it.date, from, toExclusive) }.map { train ->
            val route = listOfNotNull(train.from?.label, train.to?.label).joinToString(" to ")
            TripItem(
                id = "train-${train.number}-${train.date}", mode = TripMode.TRAIN, date = train.date,
                time = train.newDeparture ?: train.departure,
                title = listOfNotNull(train.number, train.name).joinToString(" ") + if (route.isBlank()) "" else ", $route",
                subtitle = listOfNotNull(train.trainClass, train.coach?.let { "Coach $it" }, train.berth).joinToString(", ")
                    .ifBlank { TripMode.TRAIN.label }
            )
        }

    /** Both kinds, by day and time. */
    fun merged(flights: List<TripItem>, trains: List<TripItem>): List<TripItem> =
        (flights + trains).sortedWith(compareBy<TripItem>({ it.date }, { it.time == null }, { it.time }, { it.id }))

    fun byDay(items: List<TripItem>): Map<LocalDate, List<TripItem>> = items.groupBy { it.date }

    private fun inWindow(day: LocalDate, from: LocalDate, toExclusive: LocalDate) = !day.isBefore(from) && day.isBefore(toExclusive)
}

/** The trips layer wired to lambdas that read the two stores; the app passes the real ones. */
class MessagesTripsPlan(
    private val flights: suspend () -> List<BookedFlight>,
    private val trains: suspend () -> List<BookedTrain>
) : TripsPlanSource {
    override suspend fun trips(from: LocalDate, toExclusive: LocalDate): List<TripItem> =
        TripItems.merged(TripItems.flights(flights(), from, toExclusive), TripItems.trains(trains(), from, toExclusive))
}
