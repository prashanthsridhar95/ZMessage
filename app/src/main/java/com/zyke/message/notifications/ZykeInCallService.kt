package com.zyke.message.notifications

import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.InCallService
import androidx.annotation.RequiresApi
import androidx.core.app.ServiceCompat
import com.zyke.message.ZykeMessagesApplication
import com.zyke.message.data.phone.incall.CallGuard
import com.zyke.message.data.phone.incall.CallVibrator
import com.zyke.message.data.phone.incall.ProximityScreen
import com.zyke.message.data.phone.incall.TelecomCallBridge
import com.zyke.message.domain.phone.incall.CallCueRules
import com.zyke.message.domain.phone.incall.InCallLaunchRules
import com.zyke.message.domain.phone.incall.InCallNotificationPlan
import com.zyke.message.domain.phone.incall.InCallOverlays
import com.zyke.message.domain.phone.incall.InCallSnapshot
import com.zyke.message.domain.phone.incall.ProximityRules
import com.zyke.message.domain.phone.recording.AppRecording
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * The phone's call service for Zyke Phone, bound by the system only while Zyke Phone is the default phone app (the manifest keeps every
 * other app out with BIND_INCALL_SERVICE). It does three things: hands each call and the sound to the [TelecomCallBridge], posts the call
 * notifications from the domain's plan, and opens the in-call screen when a call starts going out. Every callback runs inside [CallGuard]: a
 * bug here must never take down the call service (a crashing default dialer breaks calls). It logs only counts, never a number or a name.
 */
class ZykeInCallService : InCallService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var notifier: InCallNotifier? = null
    private var proximity: ProximityScreen? = null
    private var vibrator: CallVibrator? = null
    private var last = InCallSnapshot()
    private var lastPlan = InCallNotificationPlan()
    private var inForeground = false
    private var startWindowEnds = 0L

    override fun onCreate() {
        super.onCreate()
        // Three independent steps: a failure in one (a notification channel, say) must never keep the calls from reaching the screen.
        CallGuard.run("attach") { TelecomCallBridge.of(this).attach(this) }
        CallGuard.run("notifier") { notifier = InCallNotifier(this, ::foreground) }
        CallGuard.run("proximity") { proximity = ProximityScreen(this) }
        CallGuard.run("vibrator") {
            val container = (application as? ZykeMessagesApplication)?.container
            vibrator = CallVibrator(this) { container?.settings?.settings?.value?.hapticFeedback ?: true }
        }
        CallGuard.run("watch-proximity") {
            // The display goes dark near the ear only for a call on the earpiece with nothing open over it; every other state lets go.
            val calls = TelecomCallBridge.of(this).snapshot
            scope.launch {
                val wanted = combine(calls, InCallOverlays.isOpen) { snapshot, open -> ProximityRules.shouldTurnScreenOff(snapshot, open) }
                wanted.collect { off -> CallGuard.run("proximity-set") { proximity?.set(off) } }
            }
        }
        CallGuard.run("watch") {
            // A coroutine that throws would end the process: every snapshot is handled inside the guard.
            val calls = TelecomCallBridge.of(this).snapshot
            scope.launch { calls.collect { snapshot -> CallGuard.run("update") { changed(snapshot) } } }
        }
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallGuard.run("added") { TelecomCallBridge.of(this).added(call) }
    }

    /** Telecom silenced the ringer (a volume key, a watch): the Silence button says Silenced. */
    override fun onSilenceRinger() {
        super.onSilenceRinger()
        CallGuard.run("silenced") { TelecomCallBridge.of(this).ringerSilenced() }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallGuard.run("removed") { TelecomCallBridge.of(this).removed(call) }
    }

    /** Android 14 and later: the outputs for the call, each Bluetooth device by its name (shown in the sound panel). */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onAvailableCallEndpointsChanged(availableEndpoints: List<CallEndpoint>) {
        super.onAvailableCallEndpointsChanged(availableEndpoints)
        CallGuard.run("endpoints") { TelecomCallBridge.of(this).endpointsChanged(availableEndpoints) }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        super.onCallEndpointChanged(callEndpoint)
        CallGuard.run("endpoint") { TelecomCallBridge.of(this).endpointChanged(callEndpoint) }
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        CallGuard.run("audio") { TelecomCallBridge.of(this).audioChanged(audioState) }
    }

    override fun onDestroy() {
        CallGuard.run("destroy") {
            notifier?.cancelAll()
            proximity?.release()
            InCallOverlays.set(false)
            scope.cancel()
            TelecomCallBridge.of(this).detach()
        }
        super.onDestroy()
    }

    private fun changed(snapshot: InCallSnapshot) {
        val before = last
        last = snapshot
        val plan = InCallLaunchRules.plan(snapshot)
        if (plan != lastPlan) {
            lastPlan = plan
            CallGuard.run("notify") { notifier?.update(plan) }
        }
        photosFor(plan)
        startsInTheEarpiece(before, snapshot)
        CallCueRules.cue(before, snapshot)?.let { cue -> CallGuard.run("cue") { vibrator?.play(cue) } }
        if (!snapshot.hasLive) CallGuard.run("proximity-off") { proximity?.set(false) }
        if (InCallLaunchRules.opensForOutgoing(before, snapshot)) openScreen()
        CallGuard.run("recording") { recordingFollows(snapshot) }
    }

    /**
     * The caller's contact photo for the call notification: read once per number, off the main thread, and the notification posted again
     * with it. Until it is read (or when there is none) the notification shows the name alone.
     */
    private fun photosFor(plan: InCallNotificationPlan) {
        val numbers = listOfNotNull(plan.incoming?.number, plan.ongoing?.number).filter { it.isNotBlank() && !NotificationPhotos.known(it) }
        if (numbers.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            CallGuard.run("photos") {
                val found = numbers.map { NotificationPhotos.load(it) }.any { it != null }
                if (found) launch(Dispatchers.Main) { CallGuard.run("notify-photo") { notifier?.update(lastPlan) } }
            }
        }
    }

    /**
     * A call that is placed or answered starts on connected headphones, else in the earpiece: never on the speaker the last call left on,
     * never on a watch ([InCallLaunchRules.startRoute]). The phone reports the sound (and a headset connects its audio) a moment after the
     * call begins, so the first [START_WINDOW_MS] are watched, and the move is made once.
     */
    private fun startsInTheEarpiece(before: InCallSnapshot, snapshot: InCallSnapshot) {
        val now = SystemClock.elapsedRealtime()
        if (InCallLaunchRules.callBegins(before, snapshot)) startWindowEnds = now + START_WINDOW_MS
        val route = InCallLaunchRules.startRoute(snapshot, starting = now <= startWindowEnds) ?: return
        startWindowEnds = 0L
        CallGuard.run("start-route") { TelecomCallBridge.of(this).setAudioRoute(route) }
    }

    /**
     * The recording of a call is started by the automatic mode, and stopped when its call ends, by the one coordinator that checks the person's
     * consent and the microphone permission first. With the mode off (the default) this does nothing. A failure never reaches the call.
     */
    private fun recordingFollows(snapshot: InCallSnapshot) {
        scope.launch {
            runCatching {
                AppRecording.coordinator.onSnapshot(snapshot)
                if (!snapshot.hasLive) AppRecording.coordinator.sweep()
            }
        }
    }

    /**
     * Makes this service a foreground service (type phone call) with the ongoing call's [notification], or stops being one (null). That is how
     * Android lets the call-style notification with Hang up and the timer show in the status bar while the person is in another app. Android may
     * refuse (an old phone without the type, a background-start rule): false, and the notifier posts the plain notification instead.
     */
    private fun foreground(id: Int, notification: android.app.Notification?): Boolean {
        if (notification == null) {
            if (inForeground) ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            inForeground = false
            return true
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL else 0
        return try {
            ServiceCompat.startForeground(this, id, notification, type)
            inForeground = true
            true
        } catch (refused: IllegalStateException) {
            false
        } catch (refused: SecurityException) {
            false
        } catch (refused: IllegalArgumentException) {
            false
        }
    }

    /** Brings the in-call screen forward for a call that is going out; an incoming call comes with its full-screen notification instead. */
    private fun openScreen() {
        val intent = Intent().setClassName(this, IN_CALL_ACTIVITY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        CallGuard.run("open-screen") { startActivity(intent) }
    }

    private companion object {
        const val START_WINDOW_MS = 3_000L
        const val IN_CALL_ACTIVITY = "com.zyke.message.presentation.phone.incall.InCallActivity"
    }
}
