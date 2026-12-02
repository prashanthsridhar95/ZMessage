package com.zyke.message.domain.suite

import com.zyke.message.domain.dialer.DialNumber
import java.time.LocalDate

/** What is sent for a link between two activities: a [kind] and plain string [extras] (no platform type crosses the port). */
data class SuiteWire(val kind: String, val extras: Map<String, String>)

/** What a message sender's number offers: each action is null when it does not apply (a sender such as `AX-HDFCBK` is not a number). */
data class SenderActions(
    val dial: SuiteLink.Dial?,
    val message: SuiteLink.Message?,
    val whatsApp: SuiteLink.WhatsApp?,
    val saveContact: SuiteLink.NewContact?
) {
    val any: Boolean get() = dial != null || message != null || whatsApp != null || saveContact != null
}

/**
 * Builds, compares and (de)serialises [SuiteLink]s. Numbers are normalised with the same rules as the WhatsApp dialer ([DialNumber]):
 * what a person typed or a sender sent becomes one form (`+` and digits), so two spellings of a number give equal links. Everything is a
 * pure function; invalid input gives null, never an exception, because it comes from texts and from other apps' intents.
 */
object SuiteLinks {
    /** The intent extra that names the kind of link, and the prefix of the extras that carry its fields (one wire format for every sender). */
    const val INTENT_KIND = "com.zyke.message.suite.KIND"
    const val INTENT_PREFIX = "com.zyke.message.suite.EXTRA_"

    const val MIN_DIAL_DIGITS = 3
    const val MAX_TITLE = 200
    const val MAX_NOTE = 2000
    const val MAX_NAME = 100

    /** The digits two numbers are compared by: the last ten (so `+91 98765 43210` equals `098765 43210`), or all of a short number. */
    private const val KEY_DIGITS = 10

    /** ` ext. 12` or ` x12` at the end of a written number: the one place letters are allowed. */
    private val EXTENSION_TAIL = Regex("""(?i)\s*(ext\.?|x)\s*\d+\s*$""")

    const val KIND_DIAL = "dial"
    const val KIND_MESSAGE = "message"
    const val KIND_WHATSAPP = "whatsapp"
    const val KIND_CONTACT = "contact"
    const val KIND_NEW_CONTACT = "new_contact"
    const val KIND_EVENT = "event"
    const val KIND_NEW_EVENT = "new_event"
    const val KIND_DAY = "day"

    const val EXTRA_NUMBER = "number"
    const val EXTRA_DIGITS = "digits"
    const val EXTRA_ID = "id"
    const val EXTRA_LOOKUP_KEY = "lookup_key"
    const val EXTRA_NAME = "name"
    const val EXTRA_START = "start"
    const val EXTRA_TITLE = "title"
    const val EXTRA_NOTE = "note"
    const val EXTRA_DATE = "date"

    /** Every extra name a link can carry, so an intent reader can collect them all and hand them to [decode]. */
    val EXTRA_KEYS: List<String> = listOf(
        EXTRA_NUMBER, EXTRA_DIGITS, EXTRA_ID, EXTRA_LOOKUP_KEY, EXTRA_NAME, EXTRA_START, EXTRA_TITLE, EXTRA_NOTE, EXTRA_DATE
    )

    /** [raw] as a dialable number: an optional leading `+` and digits, no spaces or dashes, extension tail dropped. Null when it is not a number. */
    fun normalizeNumber(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || EXTENSION_TAIL.replace(trimmed, "").any { it.isLetter() }) return null
        val kept = DialNumber.fromPaste(trimmed)
        val digits = kept.count { it.isDigit() }
        return kept.takeIf { digits >= MIN_DIAL_DIGITS }
    }

    /** The key two spellings of one number share, or null when [raw] is not a number. */
    fun numberKey(raw: String): String? = normalizeNumber(raw)?.filter { it.isDigit() }?.takeLast(KEY_DIGITS)

    /** Whether [a] and [b] are the same phone number written differently. */
    fun sameNumber(a: String, b: String): Boolean {
        val keyA = numberKey(a) ?: return false
        return keyA == numberKey(b)
    }

    fun dial(raw: String): SuiteLink.Dial? = normalizeNumber(raw)?.let { SuiteLink.Dial(it) }

    fun message(raw: String): SuiteLink.Message? = normalizeNumber(raw)?.let { SuiteLink.Message(it) }

    /**
     * A WhatsApp link for [raw]. A number with a plus or `00` carries its own country; any other needs [defaultCountryCode] (digits only),
     * and without one there is no link. Plausibility is [DialNumber]'s.
     */
    fun whatsApp(raw: String, defaultCountryCode: String? = null): SuiteLink.WhatsApp? {
        val normal = normalizeNumber(raw) ?: return null
        val international = normal.startsWith("+") || normal.startsWith("00")
        val country = defaultCountryCode?.takeIf { it.isNotEmpty() && it.all { ch -> ch.isDigit() } }
        if (!international && country == null) return null
        return DialNumber.international(normal, country.orEmpty())?.let { SuiteLink.WhatsApp(it) }
    }

    fun contactById(id: Long): SuiteLink.Contact? = if (id > 0) SuiteLink.Contact(ContactRef.Id(id)) else null

    fun contactByLookupKey(key: String): SuiteLink.Contact? =
        key.trim().takeIf { it.isNotEmpty() }?.let { SuiteLink.Contact(ContactRef.LookupKey(it)) }

    /** A new-contact link; the number is normalised (dropped when it is not one) and the name trimmed and capped. */
    fun newContact(number: String? = null, name: String? = null): SuiteLink.NewContact =
        SuiteLink.NewContact(number?.let { normalizeNumber(it) }, name?.trim()?.take(MAX_NAME)?.takeIf { it.isNotEmpty() })

    fun event(id: Long): SuiteLink.Event? = if (id > 0) SuiteLink.Event(id) else null

    fun newEvent(startMillis: Long? = null, title: String? = null, note: String? = null): SuiteLink.NewEvent = SuiteLink.NewEvent(
        startMillis?.takeIf { it >= 0 },
        title?.trim()?.take(MAX_TITLE)?.takeIf { it.isNotEmpty() },
        note?.trim()?.take(MAX_NOTE)?.takeIf { it.isNotEmpty() }
    )

    fun day(date: LocalDate): SuiteLink.Day = SuiteLink.Day(date)

    /** Everything a message from [address] offers. [defaultCountryCode] is the WhatsApp dialer's chosen country, digits only, or null. */
    fun senderActions(address: String, defaultCountryCode: String? = null): SenderActions {
        val number = normalizeNumber(address) ?: return SenderActions(null, null, null, null)
        return SenderActions(dial(number), message(number), whatsApp(number, defaultCountryCode), newContact(number))
    }

    /** The link as a kind and string extras, for an intent. [decode] is its inverse. */
    fun encode(link: SuiteLink): SuiteWire = when (link) {
        is SuiteLink.Dial -> SuiteWire(KIND_DIAL, mapOf(EXTRA_NUMBER to link.number))
        is SuiteLink.Message -> SuiteWire(KIND_MESSAGE, mapOf(EXTRA_NUMBER to link.number))
        is SuiteLink.WhatsApp -> SuiteWire(KIND_WHATSAPP, mapOf(EXTRA_DIGITS to link.digits))
        is SuiteLink.Contact -> SuiteWire(KIND_CONTACT, contactExtras(link.ref))
        is SuiteLink.NewContact -> SuiteWire(KIND_NEW_CONTACT, presentOnly(EXTRA_NUMBER to link.number, EXTRA_NAME to link.name))
        is SuiteLink.Event -> SuiteWire(KIND_EVENT, mapOf(EXTRA_ID to link.id.toString()))
        is SuiteLink.NewEvent -> SuiteWire(
            KIND_NEW_EVENT, presentOnly(EXTRA_START to link.startMillis?.toString(), EXTRA_TITLE to link.title, EXTRA_NOTE to link.note)
        )
        is SuiteLink.Day -> SuiteWire(KIND_DAY, mapOf(EXTRA_DATE to link.date.toString()))
    }

    /** The link a [kind] and [extras] describe, validated again; null for an unknown kind or any bad value. */
    fun decode(kind: String?, extras: Map<String, String?>): SuiteLink? = when (kind) {
        KIND_DIAL -> extras[EXTRA_NUMBER]?.let { dial(it) }
        KIND_MESSAGE -> extras[EXTRA_NUMBER]?.let { message(it) }
        KIND_WHATSAPP -> extras[EXTRA_DIGITS]?.takeIf { DialNumber.isPlausible(it) }?.let { SuiteLink.WhatsApp(it) }
        KIND_CONTACT -> extras[EXTRA_ID]?.toLongOrNull()?.let { contactById(it) }
            ?: extras[EXTRA_LOOKUP_KEY]?.let { contactByLookupKey(it) }
        KIND_NEW_CONTACT -> newContact(extras[EXTRA_NUMBER], extras[EXTRA_NAME])
        KIND_EVENT -> extras[EXTRA_ID]?.toLongOrNull()?.let { event(it) }
        KIND_NEW_EVENT -> newEvent(extras[EXTRA_START]?.toLongOrNull(), extras[EXTRA_TITLE], extras[EXTRA_NOTE])
        KIND_DAY -> extras[EXTRA_DATE]?.let { text -> runCatching { LocalDate.parse(text) }.getOrNull() }?.let { day(it) }
        else -> null
    }

    private fun contactExtras(ref: ContactRef): Map<String, String> = when (ref) {
        is ContactRef.Id -> mapOf(EXTRA_ID to ref.value.toString())
        is ContactRef.LookupKey -> mapOf(EXTRA_LOOKUP_KEY to ref.value)
    }

    private fun presentOnly(vararg pairs: Pair<String, String?>): Map<String, String> =
        pairs.mapNotNull { (key, value) -> value?.let { key to it } }.toMap()
}
