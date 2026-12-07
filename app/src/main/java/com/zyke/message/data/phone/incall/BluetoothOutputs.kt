package com.zyke.message.data.phone.incall

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.CallAudioState as TelecomAudio
import com.zyke.message.domain.phone.incall.BluetoothKind
import com.zyke.message.domain.phone.incall.BluetoothKinds
import com.zyke.message.domain.phone.incall.CallAudioRoute

/**
 * The Bluetooth devices a call can use, each with its name and what it is (headphones or a watch, from the class it announces), read only
 * when Android lets the app: from Android 9 to 11 with the install-time Bluetooth permission, and from 12 once the person has allowed Nearby devices (asked in Zyke Phone's
 * settings, never on its own). Without it, empty, and the call screen falls back to the names Android 14 gives every phone app
 * ([CallEndpoints]). Names and kinds stay in memory for the call screen; nothing is stored or logged.
 */
internal object BluetoothOutputs {
    /** Whether the devices' names and classes may be read. */
    fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** Every Bluetooth device [raw] offers for the call, described; empty when they may not be read. */
    fun of(context: Context, raw: TelecomAudio?): List<Pair<BluetoothDevice, CallAudioRoute.Bluetooth>> {
        if (raw == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !allowed(context)) return emptyList()
        return raw.supportedBluetoothDevices.orEmpty().mapNotNull { device -> describe(device)?.let { device to it } }
    }

    /** The device the sound is on now, described; null when it is not on Bluetooth or may not be read. */
    fun active(context: Context, raw: TelecomAudio?): CallAudioRoute.Bluetooth? {
        if (raw == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        val device = raw.activeBluetoothDevice ?: return null
        return if (allowed(context)) describe(device) else null
    }

    /** What each named device is, for the names Android 14 gives the outputs. */
    fun kinds(devices: List<Pair<BluetoothDevice, CallAudioRoute.Bluetooth>>): Map<String, BluetoothKind> =
        devices.mapNotNull { (_, route) -> route.deviceName?.let { it to route.kind } }.toMap()

    @SuppressLint("MissingPermission") // checked by allowed() first; a refusal anyway is caught
    private fun describe(device: BluetoothDevice): CallAudioRoute.Bluetooth? = try {
        val name = device.name?.trim()?.takeIf { it.isNotEmpty() }
        CallAudioRoute.Bluetooth(name, BluetoothKinds.fromClass(device.bluetoothClass?.majorDeviceClass, name))
    } catch (_: SecurityException) {
        null
    }
}
