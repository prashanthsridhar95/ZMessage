package com.zyke.message.data.phone.incall

import android.os.Build
import android.os.OutcomeReceiver
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.InCallService
import androidx.annotation.RequiresApi
import com.zyke.message.domain.phone.incall.BluetoothKind
import com.zyke.message.domain.phone.incall.CallAudioRoute
import com.zyke.message.domain.phone.incall.CallAudioState

/**
 * Android 14's call endpoints: the outputs the phone offers for a call, each with the name it shows (a Bluetooth headset's own name), handed
 * to the default phone app with no Bluetooth permission. Before Android 14 a Bluetooth output has no name the app may read without asking for
 * nearby devices, so it stays "Bluetooth" there. Names are shown on the call screen only; nothing is stored or logged.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
internal object CallEndpoints {
    /**
     * [audio] with one Bluetooth output per named device, in place of the plain "Bluetooth", and the device the sound is on now. [kinds]
     * says what each named device is when its class could be read ([BluetoothOutputs]); otherwise its name tells.
     */
    fun named(
        audio: CallAudioState,
        available: List<CallEndpoint>,
        active: CallEndpoint?,
        kinds: Map<String, BluetoothKind> = emptyMap()
    ): CallAudioState {
        val bluetooth = { endpoint: CallEndpoint ->
            val name = nameOf(endpoint)
            name?.let(kinds::get)?.let { CallAudioRoute.Bluetooth(name, it) } ?: CallAudioRoute.Bluetooth(name)
        }
        val devices = available.filter { it.endpointType == CallEndpoint.TYPE_BLUETOOTH }.map(bluetooth)
        if (devices.isEmpty()) return audio
        val others = audio.available.filterNot { it is CallAudioRoute.Bluetooth }
        val speaker = others.indexOf(CallAudioRoute.Speaker).takeIf { it >= 0 } ?: others.size
        val routes = others.take(speaker) + devices + others.drop(speaker)
        val route = if (active?.endpointType == CallEndpoint.TYPE_BLUETOOTH) bluetooth(active) else audio.route
        return audio.copy(route = route, available = routes)
    }

    /**
     * Sends the sound to the Bluetooth device called [name]. False when no such device is offered (the caller then asks for "Bluetooth",
     * which is the phone's own choice of device); when the phone refuses the change, [fallback] runs.
     */
    fun request(service: InCallService, available: List<CallEndpoint>, name: String, fallback: () -> Unit): Boolean {
        val endpoint = available.firstOrNull { it.endpointType == CallEndpoint.TYPE_BLUETOOTH && nameOf(it) == name } ?: return false
        service.requestCallEndpointChange(
            endpoint, service.mainExecutor,
            object : OutcomeReceiver<Void, CallEndpointException> {
                override fun onResult(result: Void?) = Unit
                override fun onError(error: CallEndpointException) = CallGuard.run("endpoint-refused") { fallback() }
            }
        )
        return true
    }

    private fun nameOf(endpoint: CallEndpoint): String? = endpoint.endpointName.toString().trim().takeIf { it.isNotEmpty() }
}
