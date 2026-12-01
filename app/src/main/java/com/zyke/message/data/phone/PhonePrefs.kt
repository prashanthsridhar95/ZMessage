package com.zyke.message.data.phone

import android.content.Context
import android.content.SharedPreferences

/**
 * The two small facts Zyke Phone remembers in its own private preference file: which permissions the person was already asked for
 * (names only, never the answer) and when they last looked at their missed calls. Never a number, a name or a call.
 */
class PhonePrefs(context: Context) {
    private val prefs: SharedPreferences = (context.applicationContext ?: context).getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun asked(name: String): Boolean = runCatching { prefs.getStringSet(KEY_ASKED,
        emptySet()).orEmpty().contains(name) }.getOrDefault(false)

    fun markAsked(names: List<String>) {
        val all = runCatching { prefs.getStringSet(KEY_ASKED, emptySet()).orEmpty() }.getOrDefault(emptySet())
        prefs.edit().putStringSet(KEY_ASKED, all + names).apply()
    }

    /** Missed calls up to this time (epoch milliseconds) have been looked at. */
    fun seenUpTo(): Long = runCatching { prefs.getLong(KEY_SEEN, 0L) }.getOrDefault(0L)

    fun setSeenUpTo(millis: Long) {
        prefs.edit().putLong(KEY_SEEN, millis).apply()
    }

    private companion object {
        const val FILE = "zyke_phone_prefs"
        const val KEY_ASKED = "asked_permissions"
        const val KEY_SEEN = "missed_seen_up_to"
    }
}
