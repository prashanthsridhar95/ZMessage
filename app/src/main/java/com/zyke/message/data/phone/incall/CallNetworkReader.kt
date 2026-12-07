package com.zyke.message.data.phone.incall

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telecom.Call
import android.telecom.PhoneAccountHandle
import android.telephony.TelephonyManager
import com.zyke.message.domain.phone.incall.CallNetwork
import com.zyke.message.domain.phone.incall.CallNetworks

/**
 * How a call is carried, for the line under its status: Wi-Fi Calling when the phone marks the call so, else the network type the call
 * reports, else the voice network of the call's SIM (that last one needs the phone-state permission Zyke Phone already asks for, for the
 * SIMs; without it the line is simply not shown). Read for the screen only; nothing is stored or logged.
 */
internal class CallNetworkReader(private val context: Context) {
    fun of(details: Call.Details): CallNetwork? = CallNetworks.of(
        wifi = details.hasProperty(Call.Details.PROPERTY_WIFI),
        networkType = reported(details) ?: voiceNetworkOf(details.accountHandle)
    )

    fun hdVoice(details: Call.Details): Boolean = details.hasProperty(Call.Details.PROPERTY_HIGH_DEF_AUDIO)

    /** The network type the call itself carries in its extras (Android 11 and later, where the carrier's service sets it). */
    private fun reported(details: Call.Details): Int? =
        runCatching { details.extras?.getInt(EXTRA_CALL_NETWORK_TYPE, UNKNOWN) }.getOrNull()?.takeIf { it > UNKNOWN }

    @SuppressLint("MissingPermission") // checked first; a refusal anyway is caught
    private fun voiceNetworkOf(handle: PhoneAccountHandle?): Int? {
        if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return null
        return try {
            val telephony = context.getSystemService(TelephonyManager::class.java) ?: return null
            val forSim = handle?.let { telephony.createForPhoneAccountHandle(it) } ?: telephony
            forSim.voiceNetworkType.takeIf { it > UNKNOWN }
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalStateException) {
            null
        }
    }

    private companion object {
        /** `TelecomManager.EXTRA_CALL_NETWORK_TYPE`, by its value. */
        const val EXTRA_CALL_NETWORK_TYPE = "android.telecom.extra.CALL_NETWORK_TYPE"
        const val UNKNOWN = 0
    }
}
