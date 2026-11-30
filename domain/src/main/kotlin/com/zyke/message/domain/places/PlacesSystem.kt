package com.zyke.message.domain.places

/**
 * What the spending places screens ask of the phone without knowing how it is asked: what is allowed, whether the text receiver is
 * enabled, and a name for a position. Nothing here asks the phone for a position; that happens only when a purchase text arrives.
 * The implementation is in `notifications` and is installed by the `Application`, like the other ports.
 */
interface PlacesSystem {
    /** The text receiver is switched on or off to follow the app's settings (it is on only while something needs it). */
    fun refreshReceiver()

    /** Fine or coarse location is allowed. */
    fun hasLocationPermission(): Boolean

    /** (fine or coarse, background or not needed): what the phone has granted. */
    fun permissionFacts(): Pair<Boolean, Boolean>

    /** The phone's own Location switch is on. */
    fun locationServicesOn(): Boolean

    /** The app may receive texts. */
    fun canHearTexts(): Boolean

    /** The text receiver is enabled. */
    fun receiverOn(): Boolean

    /** A street or area name for a position, best effort; null when there is none. Only asked when the person allows names. */
    suspend fun nameOf(lat: Double, lon: Double): String?
}

/** Nothing is allowed and nothing is named: what a preview and a test see. */
object NoPlacesSystem : PlacesSystem {
    override fun refreshReceiver() = Unit
    override fun hasLocationPermission(): Boolean = false
    override fun permissionFacts(): Pair<Boolean, Boolean> = false to false
    override fun locationServicesOn(): Boolean = false
    override fun canHearTexts(): Boolean = false
    override fun receiverOn(): Boolean = false
    override suspend fun nameOf(lat: Double, lon: Double): String? = null
}

/** The one places system of the process; [install]ed by the `Application`, [NoPlacesSystem] until then. */
object AppPlaces {
    @Volatile
    var system: PlacesSystem = NoPlacesSystem
        private set

    fun install(system: PlacesSystem) {
        this.system = system
    }
}
