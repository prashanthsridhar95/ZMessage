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

/**
 * Checks what the model makes of a text the person spoke: each line must stay a version of what they said (no link, no number they did
 * not say, nothing about codes, not much longer than what they said), differ from it, and there are at most [MAX_VERSIONS], no repeats.
 */
object AiTidyGuard {
    const val MAX_VERSIONS = 2
    private const val GROWTH = 1.5
    private const val SLACK = 12
    private val SECRET = Regex("(?i)\\b(otp|pin|password|passcode|cvv)\\b")
    private val LABEL = Regex("^\\s*(?:[-*•]|\\d+[.)]|(?i:tidied|tidy|shorter|short|version \\d)\\s*:)\\s*")
    private val LOOSE = Regex("[^\\p{L}\\p{N}]+")

    fun parse(reply: String, spoken: String): List<String> =
        reply.lineSequence()
            .map { it.replace(LABEL, "").trim().trim('"', '“', '”').trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { accept(it, spoken) }
            .distinctBy { loose(it) }
            .take(MAX_VERSIONS)
            .toList()

    fun accept(line: String, spoken: String): String? {
        if (line.length > spoken.length * GROWTH + SLACK) return null
        if (line.contains("http", ignoreCase = true) || line.contains("www.", ignoreCase = true)) return null
        if (SECRET.containsMatchIn(line) && !SECRET.containsMatchIn(spoken)) return null
        if (!NumberGuard.onlyAllowed(line, listOf(spoken))) return null
        if (loose(line) == loose(spoken) && line == spoken) return null
        return line
    }

    private fun loose(text: String) = text.lowercase().replace(LOOSE, " ").trim()
}

/**
 * "Tidy what you say": a text the person dictated, written out on this phone the way they would have typed it (punctuation, capitals, the
 * filler words and false starts of speech gone) and a shorter version, as chips over the reply box. A chip only replaces the box; the
 * person still reads it and presses Send.
 */
class AiTidier(private val gateway: AiGateway, private val cache: AiCache) {
    private fun keyOf(spoken: String) = AiKeys.of("tidy", spoken)

    fun eligible(spoken: String): Boolean = spoken.trim().length >= MIN_CHARS

    fun known(spoken: String): List<String>? =
        cache.get(keyOf(spoken))?.let { AiTidyGuard.parse(it, spoken) }?.takeIf { it.isNotEmpty() }

    suspend fun suggest(spoken: String): List<String> {
        if (!eligible(spoken)) return emptyList()
        known(spoken)?.let { return it }
        return when (val r = gateway.run(AiPrompts.tidy(spoken), maxTokens = TOKENS)) {
            is AiResult.Failure -> emptyList()
            is AiResult.Text -> AiTidyGuard.parse(r.text, spoken).also { ok ->
                if (ok.isNotEmpty()) cache.put(keyOf(spoken), ok.joinToString("\n"))
            }
        }
    }

    private companion object {
        const val MIN_CHARS = 4
        const val TOKENS = 160
    }
}
