package com.zyke.message.domain.phone.incall

/** How a call is carried: over Wi-Fi, over 5G or 4G data (VoNR, VoLTE), or on the older 3G and 2G voice networks. */
enum class CallNetwork(val label: String) {
    WIFI("Wi-Fi Calling"),
    VONR("VoNR · 5G"),
    VOLTE("VoLTE · 4G"),
    LEGACY_3G("3G"),
    LEGACY_2G("2G")
}

/**
 * Reads the network type a call is on (the numbers of `android.telephony.TelephonyManager.NETWORK_TYPE_*`, kept here as plain numbers so
 * `:domain` knows no Android type) and says it in words for the call screen.
 */
object CallNetworks {
    private const val IWLAN = 18
    private const val NR = 20
    private val lte = setOf(13, 19) // LTE, LTE carrier aggregation
    private val threeG = setOf(3, 5, 6, 8, 9, 10, 12, 14, 15, 17) // UMTS, EVDO 0/A/B, HSDPA, HSUPA, HSPA, eHRPD, HSPA+, TD-SCDMA
    private val twoG = setOf(1, 2, 4, 7, 11, 16) // GPRS, EDGE, CDMA, 1xRTT, iDEN, GSM

    /** [wifi]: the phone marks the call as a Wi-Fi call; [networkType]: the network the call (or else the phone's voice) is on. */
    fun of(wifi: Boolean, networkType: Int?): CallNetwork? = when {
        wifi || networkType == IWLAN -> CallNetwork.WIFI
        networkType == NR -> CallNetwork.VONR
        networkType in lte -> CallNetwork.VOLTE
        networkType in threeG -> CallNetwork.LEGACY_3G
        networkType in twoG -> CallNetwork.LEGACY_2G
        else -> null
    }

    /** The line under the call's status, "VoLTE · 4G · HD voice"; null while it is not known or the call is not connected yet. */
    fun line(call: CallInfo): String? {
        val network = call.network ?: return null
        if (call.state != CallState.Active && call.state != CallState.Holding && call.state != CallState.Dialing) return null
        return if (call.hdVoice && network != CallNetwork.LEGACY_2G) "${network.label} · $HD" else network.label
    }

    const val HD = "HD voice"
}
