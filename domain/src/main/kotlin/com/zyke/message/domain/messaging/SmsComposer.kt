package com.zyke.message.domain.messaging

/** How a text will be encoded on the air: GSM 7-bit (160 characters a part) or UCS-2 (70 a part, for any other character). */
enum class SmsEncoding { GSM7, UCS2 }

/** What a draft costs: how it is encoded, how many parts the carrier will send, and how many characters are left in the last part. */
data class SmsParts(val encoding: SmsEncoding, val units: Int, val parts: Int, val remainingInPart: Int) {
    /** A counter is only worth showing once a text is getting long. */
    val showCounter: Boolean get() = units > COUNTER_AFTER

    companion object {
        const val COUNTER_AFTER = 140
    }
}

/** Why a draft cannot be sent yet. */
enum class SendProblem { NO_RECIPIENT, BAD_RECIPIENT, EMPTY_TEXT, TOO_LONG }

/** A recipient written as a person typed it, and the number to give the phone. */
data class Recipient(val number: String)

/**
 * The rules of composing a text, pure and tested: encoding detection, part counting, recipient normalising and validation.
 * Nothing here sends anything.
 */
object SmsComposer {
    const val MAX_PARTS = 10
    const val MAX_RECIPIENT_DIGITS = 15
    const val MAX_ALPHA_SENDER = 11
    /** Hard cap on what the composer accepts, so a pasted book cannot be queued. */
    const val MAX_CHARS = 1_530

    private const val GSM_SINGLE = 160
    private const val GSM_MULTI = 153
    private const val UCS_SINGLE = 70
    private const val UCS_MULTI = 67

    private const val GSM_BASIC = "@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"
    private const val GSM_EXTENDED = "\u000C^{}\\[~]|€"

    fun encodingOf(text: String): SmsEncoding =
        if (text.all { it in GSM_BASIC || it in GSM_EXTENDED }) SmsEncoding.GSM7 else SmsEncoding.UCS2

    /** Characters (GSM 7-bit: septets, an extension character such as € counts two; UCS-2: UTF-16 units) the text takes. */
    fun units(text: String): Int = when (encodingOf(text)) {
        SmsEncoding.GSM7 -> text.fold(0) { total, c -> total + if (c in GSM_EXTENDED) 2 else 1 }
        SmsEncoding.UCS2 -> text.length
    }

    fun parts(text: String): SmsParts {
        val encoding = encodingOf(text)
        val units = units(text)
        val single = if (encoding == SmsEncoding.GSM7) GSM_SINGLE else UCS_SINGLE
        val multi = if (encoding == SmsEncoding.GSM7) GSM_MULTI else UCS_MULTI
        if (units <= single) return SmsParts(encoding, units, if (units == 0) 0 else 1, single - units)
        val count = (units + multi - 1) / multi
        return SmsParts(encoding, units, count, count * multi - units)
    }

    /**
     * The number to hand to the phone, or null when [raw] is not one. A phone number keeps one leading plus and its digits (spaces, dashes,
     * dots and brackets are dropped); a short code is its digits; an alphanumeric sender id (letters, 1 to 11 characters) is kept as typed,
     * because a person may reply to a bank's header only through the composer they typed it in.
     */
    fun normaliseRecipient(raw: String): Recipient? {
        val text = raw.trim()
        if (text.isEmpty() || text.length > 40) return null
        val numeric = text.all { it.isDigit() || it in " -.()+" }
        if (numeric) {
            val plus = text.startsWith("+")
            val digits = text.filter { it.isDigit() }
            if (digits.length < 3 || digits.length > MAX_RECIPIENT_DIGITS) return null
            if (text.drop(if (plus) 1 else 0).contains('+')) return null
            return Recipient(if (plus) "+$digits" else digits)
        }
        val alpha = text.all { it.isLetterOrDigit() || it == '-' } && text.any { it.isLetter() } && text.length <= MAX_ALPHA_SENDER
        return if (alpha) Recipient(text) else null
    }

    /** Splits what a person typed or pasted ("a, b; c") into recipients; [smsto] style lists use ; or ,. Invalid pieces are returned in [Split.rejected]. */
    fun splitRecipients(raw: String): Split {
        val good = ArrayList<Recipient>()
        val bad = ArrayList<String>()
        for (piece in raw.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }) {
            val r = normaliseRecipient(piece)
            if (r == null) bad += piece else if (good.none { it.number == r.number }) good += r
        }
        return Split(good, bad)
    }

    data class Split(val recipients: List<Recipient>, val rejected: List<String>)

    /** Null when the draft may be sent to [recipient]; otherwise the first problem. */
    fun check(recipient: String, text: String): SendProblem? {
        if (recipient.isBlank()) return SendProblem.NO_RECIPIENT
        if (normaliseRecipient(recipient) == null) return SendProblem.BAD_RECIPIENT
        if (text.isBlank()) return SendProblem.EMPTY_TEXT
        if (text.length > MAX_CHARS || parts(text).parts > MAX_PARTS) return SendProblem.TOO_LONG
        return null
    }

    fun problemText(problem: SendProblem): String = when (problem) {
        SendProblem.NO_RECIPIENT -> "Add who to send to"
        SendProblem.BAD_RECIPIENT -> "That does not look like a phone number"
        SendProblem.EMPTY_TEXT -> "Write a message first"
        SendProblem.TOO_LONG -> "That message is too long to send as a text"
    }

    /** "142/153 · 2 parts": what the counter under the field says. Empty until the text is long. */
    fun counterLabel(text: String): String {
        val p = parts(text)
        if (!p.showCounter) return ""
        val per = if (p.encoding == SmsEncoding.GSM7) (if (p.parts > 1) GSM_MULTI else GSM_SINGLE) else (if (p.parts > 1) UCS_MULTI else UCS_SINGLE)
        return "${per - p.remainingInPart.coerceAtMost(per)}/$per · ${p.parts} ${if (p.parts == 1) "part" else "parts"}" + if (p.encoding == SmsEncoding.UCS2) " · special characters" else ""
    }
}
