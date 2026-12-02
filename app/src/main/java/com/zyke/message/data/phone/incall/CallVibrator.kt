package com.zyke.message.data.phone.incall

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import com.zyke.message.domain.phone.incall.CallCue
import com.zyke.message.domain.phone.incall.CallCuePattern

/**
 * The buzz of a call connecting, ending or failing ([CallCue]), through the phone's vibrator with the normal VIBRATE permission. It stays quiet
 * when the person turned haptic feedback off (in Zyke or in Android), when animations are turned off (the reduce-motion setting), and when
 * the phone has no vibrator. The ringing is never buzzed here: the phone's own ringer vibrates for that. A refusal is swallowed.
 */
class CallVibrator(context: Context, private val enabled: () -> Boolean) {
    private val app: Context = context.applicationContext ?: context

    fun play(cue: CallCue) {
        try {
            if (!enabled() || !systemAllows()) return
            val vibrator = vibrator() ?: return
            if (!vibrator.hasVibrator()) return
            vibrator.vibrate(VibrationEffect.createWaveform(CallCuePattern.of(cue), NO_REPEAT))
        } catch (ignored: RuntimeException) {
            CallGuard.failed("cue", ignored)
        }
    }

    private fun systemAllows(): Boolean {
        val touch = Settings.System.getInt(app.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0
        val motion = Settings.Global.getFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
        return touch && motion
    }

    @Suppress("DEPRECATION")
    private fun vibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    private companion object {
        const val NO_REPEAT = -1
    }
}
