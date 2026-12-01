package com.zyke.message.domain.calendar

import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteLinks

/** What an event's words offer: numbers to call, a birthday's person, a place to open in a map. */
object EventLinks {
    private val phone = Regex("""(?<![\d+])\+?\d[\d\s\-().]{6,16}\d(?!\d)""")
    private val dateLike = Regex("""^\d{4}[-/.]\d{1,2}[-/.]\d{1,2}$|^\d{1,2}[-/.]\d{1,2}[-/.]\d{2,4}$""")
    private const val MIN_DIGITS = 8
    private const val MAX_DIGITS = 15
    private const val MAX_NUMBERS = 3
    private val birthdaySuffix = Regex("""(?i)['’]s\s+birthday\s*$""")
    private val birthdayPrefix = Regex("""(?i)^birthday\s*[:-]\s*""")

    /** The phone numbers in [texts] (title, notes, place), in the order found, each once, at most three. */
    fun phoneNumbers(vararg texts: String?): List<String> {
        val found = LinkedHashMap<String, String>()
        for (text in texts.filterNotNull().filter { it.isNotBlank() }) {
            for (match in phone.findAll(text)) {
                val normal = accepted(match.value.trim()) ?: continue
                found.putIfAbsent(SuiteLinks.numberKey(normal) ?: normal, normal)
            }
        }
        return found.values.take(MAX_NUMBERS)
    }

    /** The normal form of [raw] when it looks like a phone number (not a date, not too short or long), else null. */
    private fun accepted(raw: String): String? {
        val digits = raw.count { it.isDigit() }
        return if (digits !in MIN_DIGITS..MAX_DIGITS || dateLike.matches(raw)) null else SuiteLinks.normalizeNumber(raw)
    }

    fun callLink(number: String): SuiteLink.Dial? = SuiteLinks.dial(number)

    fun whatsAppLink(number: String, defaultCountryCode: String?): SuiteLink.WhatsApp? = SuiteLinks.whatsApp(number, defaultCountryCode)

    /** Whether [event] is somebody's birthday: it is on a calendar called Birthdays, or its title says so. */
    fun isBirthday(event: DeviceEvent, calendarName: String?): Boolean =
        calendarName?.contains("birthday", ignoreCase = true) == true || birthdaySuffix.containsMatchIn(event.title) ||
            birthdayPrefix.containsMatchIn(event.title)

    /** The name in a birthday title ("Asha's birthday" -> "Asha"), or the title as it is. */
    fun birthdayName(title: String): String =
        title.replace(birthdaySuffix, "").replace(birthdayPrefix, "").trim().ifEmpty { title.trim() }

    /** The text to search a map for, or null when the event has no place. */
    fun mapQuery(location: String?): String? = location?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_QUERY)

    private const val MAX_QUERY = 200
}
