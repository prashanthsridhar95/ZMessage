package com.zyke.message.data.phone

import android.content.Context
import com.zyke.message.domain.phone.NetworkCallerNames
import com.zyke.message.domain.phone.NetworkNames
import com.zyke.message.domain.suite.SuiteLinks

/**
 * The CNAP names the network sent, kept in the private `network_caller_names` preferences (left out of backups: they describe this phone's
 * callers): one entry per number key, the name and when it was last heard, at most [NetworkNames.MAX_KEPT] (the oldest go first). A name
 * that did not change is not written again. Every read and write is guarded; nothing is logged.
 */
class PrefsNetworkCallerNames(context: Context) : NetworkCallerNames {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val lock = Any()

    override fun remember(number: String, name: String) {
        val key = SuiteLinks.numberKey(number) ?: return
        val clean = NetworkNames.clean(number, name) ?: return
        synchronized(lock) {
            runCatching {
                if (read(key)?.first == clean) return
                val edit = prefs.edit().putString(key, clean + SEP + System.currentTimeMillis())
                val all = prefs.all
                if (all.size >= NetworkNames.MAX_KEPT) {
                    all.entries.sortedBy { (it.value as? String)?.substringAfterLast(SEP)?.toLongOrNull() ?: 0L }
                        .take(all.size - NetworkNames.MAX_KEPT + 1).forEach { edit.remove(it.key) }
                }
                edit.apply()
            }
        }
    }

    override fun nameFor(number: String): String? {
        val key = SuiteLinks.numberKey(number) ?: return null
        return runCatching { read(key)?.first }.getOrNull()
    }

    override fun clear() {
        runCatching { prefs.edit().clear().apply() }
    }

    private fun read(key: String): Pair<String, Long>? {
        val raw = prefs.getString(key, null) ?: return null
        val name = raw.substringBeforeLast(SEP)
        return if (name.isEmpty()) null else name to (raw.substringAfterLast(SEP).toLongOrNull() ?: 0L)
    }

    private companion object {
        const val FILE = "network_caller_names"
        const val SEP = '\u001F'
    }
}
