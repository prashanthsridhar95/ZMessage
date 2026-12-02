package com.zyke.message.data.phone

import android.content.Context
import android.content.SharedPreferences
import com.zyke.message.domain.phone.CallBackDismissals
import com.zyke.message.domain.phone.DismissedCallBacks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Remembers which Call back cards the person put away: for each number (its ten-digit key) the time of the newest missed call that was
 * dismissed, in its own private preferences file. It is excluded from every backup, is not read by anything else and is removed with all
 * the app's other preferences by "Delete all my data". Entries older than 60 days are dropped whenever it is read or written. Nothing is
 * logged, and a file that cannot be read is an empty list, never a crash.
 */
class CallBackDismissalStore(context: Context, private val clock: () -> Long = System::currentTimeMillis) : CallBackDismissals {
    private val prefs: SharedPreferences = (context.applicationContext ?: context).getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())

    override val dismissed: StateFlow<DismissedCallBacks> get() = state

    override fun update(change: (DismissedCallBacks) -> DismissedCallBacks) {
        val next = change(state.value).pruned(clock())
        if (next == state.value) return
        runCatching {
            prefs.edit().clear().apply { next.newest.forEach { (key, millis) -> putLong(PREFIX + key, millis) } }.apply()
        }
        state.value = next
    }

    private fun read(): DismissedCallBacks {
        val found = runCatching {
            prefs.all.mapNotNull { (key, value) ->
                (value as? Long)?.takeIf { key.startsWith(PREFIX) }?.let { key.removePrefix(PREFIX) to it }
            }.toMap()
        }.getOrDefault(emptyMap())
        return DismissedCallBacks(found).pruned(clock())
    }

    companion object {
        /** The preferences file; named here so the backup and wipe policies can pin it. */
        const val FILE = "zyke_phone_dismissed"
        private const val PREFIX = "d_"
    }
}
