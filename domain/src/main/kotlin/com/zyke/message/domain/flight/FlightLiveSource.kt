package com.zyke.message.domain.flight

import com.zyke.message.domain.diag.LiveFailure
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the card and the sheet know about live data, by flight key. Held in memory only. */
data class FlightLive(
    val statuses: Map<String, LiveStatus> = emptyMap(),
    /** The last try for this flight could not reach or read the service; the status in [statuses], if any, is the last known. */
    val failed: Set<String> = emptySet(),
    /** The service answered but has no flight of that number on that day (yet). */
    val notFound: Set<String> = emptySet(),
    /** Why the last try failed, for the keys in [failed] (blocked, unreadable, no network...): the card words it. */
    val reasons: Map<String, LiveFailure> = emptyMap(),
    val loading: Boolean = false
)

/**
 * The live flight status the screens read and the three switches around it (live status, the notification while flying and the
 * lock-screen details). The data layer implements it; screens see only this. Nothing here is asked of the network unless live
 * status is on, and never in the demo.
 */
interface FlightLiveSource {
    val live: StateFlow<FlightLive>
    val liveEnabled: StateFlow<Boolean>
    val trackingEnabled: StateFlow<Boolean>
    val lockScreenDetails: StateFlow<Boolean>

    fun setLiveEnabled(on: Boolean)
    fun setTrackingEnabled(on: Boolean)
    fun setLockScreenDetails(on: Boolean)

    /** Asks once about a flight being added by hand, to confirm its route and times; null when nothing could be asked or answered. */
    suspend fun lookup(flight: BookedFlight, zone: ZoneId): FlightLookup?

    /** Asks once for each of [flights] whose last answer is old enough; [manual] is a tap on Refresh. */
    suspend fun refresh(flights: List<BookedFlight>, zone: ZoneId, manual: Boolean = false)
}

/** No live source: everything off, nothing asked. What a preview or a test that does not care sees. */
object NoFlightLiveSource : FlightLiveSource {
    override val live: StateFlow<FlightLive> = MutableStateFlow(FlightLive())
    override val liveEnabled: StateFlow<Boolean> = MutableStateFlow(false)
    override val trackingEnabled: StateFlow<Boolean> = MutableStateFlow(false)
    override val lockScreenDetails: StateFlow<Boolean> = MutableStateFlow(true)
    override fun setLiveEnabled(on: Boolean) = Unit
    override fun setTrackingEnabled(on: Boolean) = Unit
    override fun setLockScreenDetails(on: Boolean) = Unit
    override suspend fun lookup(flight: BookedFlight, zone: ZoneId): FlightLookup? = null
    override suspend fun refresh(flights: List<BookedFlight>, zone: ZoneId, manual: Boolean) = Unit
}
