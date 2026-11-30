package com.zyke.message.domain.messaging

/**
 * A key that is the same for a message however many times it is delivered (a replayed broadcast, SMS_RECEIVED and SMS_DELIVER both
 * arriving): the sender, the sending time the network stamped on it (seconds, so a re-delivery rounds to the same second) and the text.
 * The key is a hash; it holds no text and is never logged.
 */
object SmsDedupe {
    fun key(address: String, body: String, dateSentMillis: Long): String =
        "${address.trim().lowercase()}|${dateSentMillis / 1000}|${body.hashCode()}|${body.length}"
}

/** The last few keys seen by this process: [firstTime] is true once per key. Thread-safe; bounded. */
class RecentKeys(private val capacity: Int = 64) {
    private val seen = LinkedHashSet<String>()

    @Synchronized
    fun firstTime(key: String): Boolean {
        if (!seen.add(key)) return false
        while (seen.size > capacity) seen.remove(seen.first())
        return true
    }
}
