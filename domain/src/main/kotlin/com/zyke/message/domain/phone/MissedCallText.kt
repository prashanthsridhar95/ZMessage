package com.zyke.message.domain.phone

import com.zyke.message.domain.suite.SuiteLinks

/** The words of the missed-call notification, and the one number its Call back and Message act on (null when several people called). */
data class MissedCallCopy(val title: String, val text: String, val number: String?)

/**
 * What the missed-call notification says, the way Google's Phone app says it: one caller is named in the title ("Asha Rao", "Missed call"
 * or "3 missed calls"); several callers are counted ("4 missed calls") and the first few named. A caller's name is the saved contact's,
 * else the call log's, else the network's (CNAP), else the number; a hidden number is "Unknown caller".
 */
object MissedCallText {
    private const val NAMED = 3
    const val UNKNOWN = "Unknown caller"

    /** [calls] newest first; [nameOf] gives a saved contact's name for a number. Null when there is nothing to say. */
    fun of(calls: List<CallLogEntry>, nameOf: (String) -> String?): MissedCallCopy? {
        if (calls.isEmpty()) return null
        val who = { call: CallLogEntry ->
            call.number.takeIf { it.isNotBlank() }?.let(nameOf) ?: call.name ?: call.networkName ?: call.number.ifBlank { UNKNOWN }
        }
        val callers = calls.distinctBy { SuiteLinks.numberKey(it.number) ?: it.number }
        val count = if (calls.size == 1) "Missed call" else "${calls.size} missed calls"
        if (callers.size == 1) {
            val call = calls.first()
            return MissedCallCopy(who(call), count, call.number.takeIf { it.isNotBlank() })
        }
        val names = callers.map(who)
        val more = names.size - NAMED
        val text = names.take(NAMED).joinToString(", ") + if (more > 0) " and $more more" else ""
        return MissedCallCopy(count, text, null)
    }
}
