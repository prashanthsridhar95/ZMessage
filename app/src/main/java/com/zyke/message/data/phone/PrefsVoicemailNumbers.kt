package com.zyke.message.data.phone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.TelephonyManager
import com.zyke.message.domain.phone.VoicemailNumbers

/**
 * The voicemail number: the one typed in Zyke Phone's settings (this app's private storage, nothing else kept), else the one the SIM gives
 * the phone (needs Phone access, which the default phone app holds).
 */
class PrefsVoicemailNumbers(context: Context) : VoicemailNumbers {
    private val app = context.applicationContext ?: context
    private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    override fun typed(): String? = prefs.getString(KEY, null)?.takeIf { it.isNotBlank() }

    override fun save(number: String?) {
        prefs.edit().apply { if (number.isNullOrBlank()) remove(KEY) else putString(KEY, number.trim()) }.apply()
    }

    override fun fromSim(): String? {
        if (app.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return null
        val telephony = app.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return null
        return try {
            telephony.voiceMailNumber?.takeIf { it.isNotBlank() }
        } catch (_: SecurityException) {
            null
        } catch (_: UnsupportedOperationException) {
            null
        }
    }

    private companion object {
        const val PREFS = "zyke_voicemail"
        const val KEY = "number"
    }
}
