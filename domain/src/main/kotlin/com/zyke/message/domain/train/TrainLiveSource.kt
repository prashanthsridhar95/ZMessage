package com.zyke.message.domain.train

import com.zyke.message.domain.diag.LiveFailure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the card and the sheet know about live data, by journey key. Held in memory only. */
data class TrainLiveState(
    val statuses: Map<String, TrainLive> = emptyMap(),
    /** The last try for this journey could not reach or read the service; the status in [statuses], if any, is the last known. */
    val failed: Set<String> = emptySet(),
    /** The service answered but has no running of that train for that start day (yet). */
    val notFound: Set<String> = emptySet(),
    /** Why the last try failed, for the keys in [failed] (key rejected, limit reached, unreadable, no network...): the card words it. */
    val reasons: Map<String, LiveFailure> = emptyMap(),
    /** Journeys the service has stopped asking about: three answers in a row said the key was rejected or the limit was reached. */
    val paused: Set<String> = emptySet(),
    val loading: Boolean = false
)

/**
 * The live train status the screens read, the switches around it and the person's own data key (kept on this phone, never shown
 * whole: screens get a mask). The data layer implements it; screens see only this. Nothing here is asked of the network unless
 * live status is on and a key is saved, and never in the demo.
 */
interface TrainLiveSource {
    val live: StateFlow<TrainLiveState>

    /** Live train status is on and a key is saved. */
    val liveEnabled: StateFlow<Boolean>
    val trackingEnabled: StateFlow<Boolean>
    val hasKey: StateFlow<Boolean>

    /** How many requests went out today (Indian time); never includes the key. */
    val requestsToday: StateFlow<Int>

    fun setLiveEnabled(on: Boolean)
    fun setTrackingEnabled(on: Boolean)

    /** Saves the key; false when it is not acceptable. */
    fun saveKey(raw: String): Boolean
    fun clearKey()
    fun maskedKey(): String
    fun syncDay()

    /** Asks once about a journey being added by hand, to confirm its name and schedule; null when nothing could be asked or answered. */
    suspend fun lookup(train: BookedTrain): TrainLookup?

    /** Asks once for each of [trains] whose last answer is old enough; [manual] is a tap on Refresh. */
    suspend fun refresh(trains: List<BookedTrain>, manual: Boolean = false)
}

/** No live source: everything off, nothing asked. What a preview or a test that does not care sees. */
object NoTrainLiveSource : TrainLiveSource {
    override val live: StateFlow<TrainLiveState> = MutableStateFlow(TrainLiveState())
    override val liveEnabled: StateFlow<Boolean> = MutableStateFlow(false)
    override val trackingEnabled: StateFlow<Boolean> = MutableStateFlow(false)
    override val hasKey: StateFlow<Boolean> = MutableStateFlow(false)
    override val requestsToday: StateFlow<Int> = MutableStateFlow(0)
    override fun setLiveEnabled(on: Boolean) = Unit
    override fun setTrackingEnabled(on: Boolean) = Unit
    override fun saveKey(raw: String): Boolean = false
    override fun clearKey() = Unit
    override fun maskedKey(): String = ""
    override fun syncDay() = Unit
    override suspend fun lookup(train: BookedTrain): TrainLookup? = null
    override suspend fun refresh(trains: List<BookedTrain>, manual: Boolean) = Unit
}
