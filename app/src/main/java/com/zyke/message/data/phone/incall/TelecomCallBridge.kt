package com.zyke.message.data.phone.incall

import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState as TelecomAudio
import android.telecom.CallEndpoint
import android.telecom.InCallService
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import androidx.annotation.RequiresApi
import com.zyke.message.domain.phone.AppNetworkCallerNames
import com.zyke.message.domain.phone.incall.CallAccount
import com.zyke.message.domain.phone.incall.CallAudioRoute
import com.zyke.message.domain.phone.incall.CallAudioState
import com.zyke.message.domain.phone.incall.CallController
import com.zyke.message.domain.phone.incall.CallDirection
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.InCallRepository
import com.zyke.message.domain.phone.incall.InCallSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The process-wide link between the phone's call service ([com.zyke.message.notifications.ZykeInCallService]) and the rest of the app: it keeps the
 * `android.telecom.Call` objects, turns them into the domain's [InCallSnapshot] and carries out the person's commands on them. It exists for the
 * life of the process and holds no call until the phone binds the service, which it does only while Zyke Phone is the default phone app.
 *
 * Everything runs on the main thread (the service's callbacks, a tap). Every entry and every command is wrapped in [CallGuard]: a refusal or a
 * bug is noted by kind and never crashes the service. Nothing here logs a number or a name, and nothing is stored: calls live in memory only.
 */
@Suppress("TooManyFunctions")
class TelecomCallBridge private constructor(context: Context) : InCallRepository, CallController {
    private val app: Context = context.applicationContext ?: context
    private val state = MutableStateFlow(InCallSnapshot())
    private val calls = LinkedHashMap<Call, TrackedCall>()
    private var service: InCallService? = null
    private var audio = CallAudioState()
    /** The Bluetooth devices the call can use, described, when Android lets the app read them ([BluetoothOutputs]); empty otherwise. */
    private var devices: List<Pair<BluetoothDevice, CallAudioRoute.Bluetooth>> = emptyList()
    /** Android 14's outputs for the call (`CallEndpoint`), kept untyped so this class loads on older phones; see [CallEndpoints]. */
    private var endpoints: List<Any> = emptyList()
    private var activeEndpoint: Any? = null
    private var counter = 0
    /** The ringer is quiet for the call ringing now; cleared once nothing rings. */
    private var silenced = false
    private val networks = CallNetworkReader(app)

    override val snapshot: StateFlow<InCallSnapshot> get() = state

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call?, state: Int) = CallGuard.run("state") { refresh() }
        override fun onDetailsChanged(call: Call?, details: Call.Details?) = CallGuard.run("details") { refresh() }
        override fun onParentChanged(call: Call?, parent: Call?) = CallGuard.run("parent") { refresh() }
        override fun onChildrenChanged(call: Call?, children: MutableList<Call>?) = CallGuard.run("children") { refresh() }
        override fun onConferenceableCallsChanged(call: Call?, conferenceableCalls: MutableList<Call>?) =
            CallGuard.run("conferenceable") { refresh() }
        override fun onConnectionEvent(call: Call?, event: String?, extras: android.os.Bundle?) = CallGuard.run("event") {
            val tracked = call?.let { calls[it] } ?: return@run
            when (event) {
                android.telecom.Connection.EVENT_CALL_REMOTELY_HELD -> tracked.remotelyHeld = true
                android.telecom.Connection.EVENT_CALL_REMOTELY_UNHELD -> tracked.remotelyHeld = false
                else -> return@run
            }
            refresh()
        }
    }

    /** The service came up: from now on commands reach the phone. */
    @Suppress("DEPRECATION")
    fun attach(service: InCallService) {
        this.service = service
        audioChanged(service.callAudioState)
    }

    /** The service went down: every call is gone with it. */
    fun detach() {
        calls.keys.forEach { runCatching { it.unregisterCallback(callback) } }
        calls.clear()
        service = null
        audio = CallAudioState()
        devices = emptyList()
        endpoints = emptyList()
        activeEndpoint = null
        state.value = InCallSnapshot()
    }

    fun added(call: Call) {
        counter += 1
        val direction = if (TelecomCallMapper.isIncoming(call)) CallDirection.INCOMING else CallDirection.OUTGOING
        calls[call] = TrackedCall("call-$counter", direction, System.currentTimeMillis())
        // A phone already on silent never rings: Silence has nothing to do from the start.
        if (direction == CallDirection.INCOMING && ringerOff()) silenced = true
        call.registerCallback(callback)
        refresh()
    }

    /** Telecom silenced the ringer: a volume key, a watch, or Zyke's own Silence. */
    fun ringerSilenced() {
        silenced = true
        refresh()
    }

    private fun ringerOff(): Boolean = runCatching {
        val sound = app.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
        sound?.ringerMode == android.media.AudioManager.RINGER_MODE_SILENT
    }.getOrDefault(false)

    fun removed(call: Call) {
        call.unregisterCallback(callback)
        calls.remove(call)
        refresh()
    }

    fun audioChanged(raw: TelecomAudio?) {
        devices = BluetoothOutputs.of(app, raw)
        audio = TelecomCallMapper.audio(raw, devices.map { it.second }, BluetoothOutputs.active(app, raw))
        refresh()
    }

    /** Android 14 and later: the outputs the phone offers, each Bluetooth device by its name. */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun endpointsChanged(available: List<CallEndpoint>) {
        endpoints = available
        refresh()
    }

    /** Android 14 and later: the output the sound is on now. */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun endpointChanged(active: CallEndpoint) {
        activeEndpoint = active
        refresh()
    }

    private fun shownAudio(): CallAudioState =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            CallEndpoints.named(
                audio, endpoints.filterIsInstance<CallEndpoint>(), activeEndpoint as? CallEndpoint, BluetoothOutputs.kinds(devices)
            )
        } else {
            audio
        }

    private fun refresh() {
        val now = System.currentTimeMillis()
        val idOf: (Call) -> String? = { calls[it]?.id }
        val infos = calls.map { (call, tracked) ->
            if (tracked.endedAt == 0L && TelecomCallMapper.rawState(call) == Call.STATE_DISCONNECTED) tracked.endedAt = now
            if (TelecomCallMapper.rawState(call) == Call.STATE_SELECT_PHONE_ACCOUNT) loadChoices(tracked)
            TelecomCallMapper.info(call, tracked, idOf, networks)
        }
        // CNAP: the network's name for an incoming caller is kept (per number, on this phone) so Recents can name them later.
        infos.forEach { info ->
            val name = info.networkName
            if (name != null && info.number.isNotBlank()) runCatching { AppNetworkCallerNames.remember(info.number, name) }
        }
        if (infos.none { it.state == CallState.Ringing }) silenced = false
        state.value = InCallSnapshot(infos, shownAudio(), ringerSilenced = silenced)
        CallGuard.counts(infos.size, infos.count { it.isLive })
    }

    /** The SIMs the phone offers, when it lets this app list them (it may not: then the screen says to end the call and try again). */
    private fun loadChoices(tracked: TrackedCall) {
        if (tracked.choices.isNotEmpty()) return
        val telecom = app.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return
        val handles = runCatching { telecom.callCapablePhoneAccounts.orEmpty() }.getOrDefault(emptyList())
        tracked.handles = handles
        tracked.choices = handles.mapIndexed { index, handle ->
            val label = runCatching { telecom.getPhoneAccount(handle)?.label?.toString() }.getOrNull()?.takeIf { it.isNotBlank() }
            CallAccount(index.toString(), label ?: "SIM ${index + 1}")
        }
    }

    private fun callOf(callId: String): Call? = calls.entries.firstOrNull { it.value.id == callId }?.key

    private inline fun onCall(callId: String, step: String, crossinline block: (Call) -> Unit) =
        CallGuard.run(step) { callOf(callId)?.let { block(it) } }

    override fun answer(callId: String) = onCall(callId, "answer") { it.answer(VideoProfile.STATE_AUDIO_ONLY) }
    override fun reject(callId: String) = onCall(callId, "reject") { it.reject(false, null) }
    override fun rejectWithMessage(callId: String, text: String) = onCall(callId, "reject-with-message") { it.reject(true, text) }
    override fun hangUp(callId: String) = onCall(callId, "hang-up") { it.disconnect() }
    override fun hold(callId: String) = onCall(callId, "hold") { it.hold() }
    override fun unhold(callId: String) = onCall(callId, "unhold") { it.unhold() }
    override fun playDtmf(callId: String, key: Char) = onCall(callId, "dtmf") { it.playDtmfTone(key) }
    override fun stopDtmf(callId: String) = onCall(callId, "dtmf-stop") { it.stopDtmfTone() }
    override fun postDialContinue(callId: String, proceed: Boolean) = onCall(callId, "post-dial") { it.postDialContinue(proceed) }
    override fun split(callId: String) = onCall(callId, "split") { it.splitFromConference() }

    override fun merge(callId: String) = onCall(callId, "merge") { call ->
        if (call.details?.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) == true) {
            call.mergeConference()
        } else {
            call.conferenceableCalls.orEmpty().firstOrNull()?.let { call.conference(it) }
        }
    }

    override fun swap(callId: String) = onCall(callId, "swap") { call ->
        if (call.details?.can(Call.Details.CAPABILITY_SWAP_CONFERENCE) == true) call.swapConference() else call.unhold()
    }

    override fun chooseAccount(callId: String, accountId: String) = onCall(callId, "choose-account") { call ->
        val handle = calls[call]?.handles?.getOrNull(accountId.toIntOrNull() ?: -1)
        if (handle != null) call.phoneAccountSelected(handle, false)
    }

    @Suppress("DEPRECATION")
    override fun setMuted(muted: Boolean) = CallGuard.run("mute") { service?.setMuted(muted) }

    @Suppress("DEPRECATION")
    override fun setAudioRoute(route: CallAudioRoute) = CallGuard.run("route") {
        val target = service ?: return@run
        val byRoute = { target.setAudioRoute(TelecomCallMapper.maskOf(route)) }
        val device = (route as? CallAudioRoute.Bluetooth)?.deviceName
        // A named Bluetooth device (Android 14 and later) is asked for by name, so the sound goes to that headset and not just "Bluetooth".
        val named = device != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            CallEndpoints.request(target, endpoints.filterIsInstance<CallEndpoint>(), device, byRoute)
        // Before Android 14, a device known by name (Nearby devices allowed) is asked for itself, so it is not the phone's pick (a watch).
        val known = devices.firstOrNull { device != null && it.second.deviceName == device }?.first
            ?.takeIf { !named && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P }
        when {
            named -> Unit
            known != null -> target.requestBluetoothAudio(known)
            else -> byRoute()
        }
    }

    override fun silenceRinger() = CallGuard.run("silence") {
        (app.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager)?.silenceRinger()
        ringerSilenced()
    }

    /** Opens Zyke Phone's keypad so the person can call a second number; the phone puts the first call on hold when it starts. */
    override fun addCall() = CallGuard.run("add-call") {
        app.startActivity(Intent().setClassName(app, PHONE_ACTIVITY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    companion object {
        private const val PHONE_ACTIVITY = "com.zyke.message.presentation.phone.PhoneActivity"

        @Volatile private var instance: TelecomCallBridge? = null

        /** The one bridge of the process (the `Application` installs it as the call ports; the call service attaches to it). */
        fun of(context: Context): TelecomCallBridge =
            instance ?: synchronized(this) { instance ?: TelecomCallBridge(context).also { instance = it } }
    }
}
