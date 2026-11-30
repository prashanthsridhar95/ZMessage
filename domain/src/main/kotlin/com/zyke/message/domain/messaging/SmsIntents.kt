package com.zyke.message.domain.messaging

/** What an incoming sms:/smsto:/mms:/mmsto: intent asked for: a number to start from and a draft. It never sends anything. */
data class ComposeDraft(val recipient: String, val body: String) {
    companion object {
        val EMPTY = ComposeDraft("", "")
    }
}

/**
 * Reads the address of a messaging intent safely. Other apps can start the compose screen with anything, so everything is checked
 * here: the scheme must be one of the four, the recipient must be a valid number or sender id, the text is cut to [SmsComposer.MAX_CHARS]
 * and stripped of control characters. The result only fills in the draft; the person still has to press Send.
 */
object SmsIntents {
    private val schemes = setOf("sms", "smsto", "mms", "mmsto")
    private const val MAX_URI = 2_000

    /** [uri] is the intent's data as a string (or null), [bodyExtra] the sms_body / android.intent.extra.TEXT extra. */
    fun parse(uri: String?, bodyExtra: CharSequence?): ComposeDraft {
        val body = clean(bodyExtra?.toString().orEmpty())
        val text = uri?.take(MAX_URI)?.trim().orEmpty()
        val scheme = text.substringBefore(':', "").lowercase()
        if (scheme !in schemes) return ComposeDraft("", body)
        var rest = text.substringAfter(':').removePrefix("//").substringBefore('?').substringBefore('#')
        rest = percentDecode(rest)
        val split = SmsComposer.splitRecipients(rest)
        val queryBody = text.substringAfter('?', "").split('&').firstOrNull { it.startsWith("body=", ignoreCase = true) }?.substringAfter('=')?.let { clean(percentDecode(it)) }.orEmpty()
        return ComposeDraft(split.recipients.joinToString(", ") { it.number }, body.ifEmpty { queryBody })
    }

    fun clean(text: String): String = text.filter { it == '\n' || !it.isISOControl() }.take(SmsComposer.MAX_CHARS)

    /** %XX decoding without java.net, so a bad escape is kept as it is instead of throwing. */
    private fun percentDecode(text: String): String {
        if ('%' !in text) return text
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            val hex = if (c == '%' && i + 2 < text.length) text.substring(i + 1, i + 3).toIntOrNull(16) else null
            if (hex != null) { out.write(hex); i += 3 } else { out.write(c.toString().toByteArray(Charsets.UTF_8)); i++ }
        }
        return out.toString(Charsets.UTF_8.name())
    }
}
