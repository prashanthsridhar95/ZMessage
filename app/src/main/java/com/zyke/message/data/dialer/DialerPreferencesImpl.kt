package com.zyke.message.data.dialer

import android.content.Context
import com.zyke.message.domain.dialer.DialerPreferences
import com.zyke.message.domain.dialer.WhatsAppApp

/**
 * What the WhatsApp dialer remembers, in a small private preference file: the country the chip starts on and, when both WhatsApp
 * and WhatsApp Business are installed, which one the person picked. Never a phone number: nothing the person dials is stored.
 * In Demo mode the context is the demo's, so this is in memory and goes nowhere.
 */
class DialerPreferencesImpl(context: Context) : DialerPreferences {
    private val prefs = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    override fun countryIso(): String? = runCatching { prefs.getString(KEY_COUNTRY, null) }.getOrNull()

    override fun setCountryIso(iso: String) {
        prefs.edit().putString(KEY_COUNTRY, iso).apply()
    }

    override fun app(): WhatsAppApp? = runCatching { WhatsAppApp.fromPackage(prefs.getString(KEY_APP, null)) }.getOrNull()

    override fun setApp(app: WhatsAppApp?) {
        val editor = prefs.edit()
        if (app == null) editor.remove(KEY_APP) else editor.putString(KEY_APP, app.packageName)
        editor.apply()
    }

    companion object {
        const val NAME = "dialer_prefs"
        private const val KEY_COUNTRY = "country_iso"
        private const val KEY_APP = "whatsapp_package"
    }
}
