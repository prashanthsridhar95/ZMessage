package com.zyke.message.domain.ai

/**
 * Checks the short replies the model suggests for a text from a person. Each is one short line with no link, no number the text
 * does not have, and nothing that asks for or gives a code; at most [MAX_REPLIES], no repeats.
 */
object AiReplyGuard {
    const val MAX_REPLIES = 3
    const val MAX_CHARS = 60
    private val SECRET = Regex("(?i)\\b(otp|pin|password|passcode|cvv)\\b")
    private val BULLET = Regex("^\\s*(?:[-*•]|\\d+[.)])\\s*")

    /** The replies in the model's answer (one per line), checked; empty when none is usable. */
    fun parse(reply: String, body: String): List<String> =
        reply.lineSequence()
            .map { it.replace(BULLET, "").trim().trim('"', '“', '”').trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { accept(it, body) }
            .distinctBy { it.lowercase() }
            .take(MAX_REPLIES)
            .toList()

    fun accept(line: String, body: String): String? {
        if (line.length > MAX_CHARS) return null
        if (line.contains("http", ignoreCase = true) || line.contains("www.", ignoreCase = true)) return null
        if (SECRET.containsMatchIn(line)) return null
        if (!NumberGuard.onlyAllowed(line, listOf(body))) return null
        if (line.endsWith(":")) return null
        return line
    }
}

/**
 * "Reply ideas": up to three short replies to a text from a person, written on this phone, shown as chips over the reply box. A chip only
 * fills the box; the person still edits and presses Send. Never for a sender id (a bank or a shop cannot be answered) or a one-time code.
 */
class AiReplier(private val gateway: AiGateway, private val cache: AiCache) {
    private fun keyOf(sender: String, body: String) = AiKeys.of("reply", "$sender|$body")

    /** A number from a person (digits, at least [MIN_DIGITS]) and a text with something to answer, that is not a code. */
    fun eligible(sender: String, body: String): Boolean {
        val digits = sender.count { it.isDigit() }
        if (digits < MIN_DIGITS || sender.any { it.isLetter() }) return false
        val text = body.trim()
        return text.length >= MIN_BODY && !CODE.containsMatchIn(text)
    }

    fun known(sender: String, body: String): List<String>? =
        cache.get(keyOf(sender, body))?.let { AiReplyGuard.parse(it, body) }?.takeIf { it.isNotEmpty() }

    suspend fun suggest(sender: String, body: String): List<String> {
        if (!eligible(sender, body)) return emptyList()
        known(sender, body)?.let { return it }
        return when (val r = gateway.run(AiPrompts.replies(body), maxTokens = TOKENS)) {
            is AiResult.Failure -> emptyList()
            is AiResult.Text -> AiReplyGuard.parse(r.text, body).also { ok ->
                if (ok.isNotEmpty()) cache.put(keyOf(sender, body), ok.joinToString("\n"))
            }
        }
    }

    private companion object {
        const val MIN_DIGITS = 6
        const val MIN_BODY = 2
        const val TOKENS = 80
        val CODE = Regex("(?i)\\b(otp|one.time|verification code|passcode)\\b")
    }
}
