package com.zyke.message.data.phone.incall

import android.content.Context
import android.os.PowerManager
import com.zyke.message.domain.phone.incall.NearEarScreen

/**
 * [NearEarScreen] over the phone's proximity wake lock (`PROXIMITY_SCREEN_OFF_WAKE_LOCK`): while it is held, the display goes dark when the
 * phone is against the ear and lights again when it is taken away. Used for nothing else: the lock level is checked with
 * `isWakeLockLevelSupported` first (a phone without a proximity sensor simply keeps its screen on), it is released with
 * `RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY` so the screen does not flash on while the phone is still at the ear, it has a time limit as a last
 * resort, and every step is guarded: a refusal never reaches the call. [release] is called on every way out (call over, held, speaker,
 * Bluetooth, an open panel, the service going down).
 */
class ProximityScreen(context: Context) : NearEarScreen {
    private val power = context.applicationContext?.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private var lock: PowerManager.WakeLock? = null

    override fun set(off: Boolean) {
        if (off) hold() else letGo()
    }

    override fun release() = letGo()

    private fun hold() {
        if (lock?.isHeld == true) return
        try {
            val manager = power ?: return
            if (!manager.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) return
            val created = lock ?: manager.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, TAG).also {
                it.setReferenceCounted(false)
                lock = it
            }
            created.acquire(MAX_HOLD_MS)
        } catch (ignored: RuntimeException) {
            CallGuard.failed("proximity-hold", ignored)
        }
    }

    private fun letGo() {
        try {
            lock?.takeIf { it.isHeld }?.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY)
        } catch (ignored: RuntimeException) {
            CallGuard.failed("proximity-release", ignored)
        }
    }

    private companion object {
        const val TAG = "zyke:proximity"

        /** No call lasts this long without the lock being renewed by the next change; it only guards against a lock that is never released. */
        const val MAX_HOLD_MS = 4L * 60L * 60L * 1000L
    }
}
