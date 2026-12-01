package com.zyke.message.domain.contacts

/**
 * vCard 3.0 for the system file picker: [write] turns contacts into the text of a `.vcf` file, [parse] reads one back into drafts the
 * person can review and save. Pure text in, pure text out; reading and writing the file is `data`'s job. Photos are not carried.
 */
object VCards {
    private const val MAX_CARDS = 5000

    fun write(contacts: List<Contact>): String = contacts.joinToString("") { card(it) }

    private fun card(c: Contact): String {
        val lines = ArrayList<String>()
        lines += "BEGIN:VCARD"
        lines += "VERSION:3.0"
        lines += "N:${escape(c.familyName)};${escape(c.givenName)};;;"
        lines += "FN:${escape(c.displayName)}"
        c.organization?.takeIf { it.isNotBlank() }?.let { lines += "ORG:${escape(it)}" }
        c.phones.forEach { lines += "TEL;TYPE=${phoneType(it.kind)}:${escape(it.number)}" }
        c.emails.forEach { lines += emailLine(it) }
        c.birthday?.let { lines += "BDAY:${dateText(it)}" }
        c.note?.takeIf { it.isNotBlank() }?.let { lines += "NOTE:${escape(it)}" }
        lines += "END:VCARD"
        return lines.joinToString("") { it + "\r\n" }
    }

    /** The contacts in [text], at most [MAX_CARDS]; a card that is broken or empty is skipped, never an error. */
    fun parse(text: String): List<ContactDraft> {
        val drafts = ArrayList<ContactDraft>()
        var current: MutableList<Pair<String, String>>? = null
        for (line in unfold(text)) {
            val upper = line.trim().uppercase()
            when {
                upper == "BEGIN:VCARD" -> current = ArrayList()
                upper == "END:VCARD" -> {
                    current?.let { draftOf(it) }?.let { drafts += it }
                    current = null
                    if (drafts.size >= MAX_CARDS) return drafts
                }
                else -> current?.add(line.substringBefore(':') to line.substringAfter(':', ""))
            }
        }
        return drafts
    }

    private fun draftOf(props: List<Pair<String, String>>): ContactDraft? {
        var draft = ContactDraft()
        for ((head, value) in props) {
            val name = head.substringBefore(';').uppercase().substringAfterLast('.')
            val types = head.substringAfter(';', "").uppercase()
            draft = when (name) {
                "N" -> splitName(value).let { (family, given) -> draft.copy(familyName = family, givenName = given) }
                "FN" -> if (draft.givenName.isEmpty() && draft.familyName.isEmpty()) fromFormatted(draft, unescape(value)) else draft
                "TEL" -> draft.copy(phones = draft.phones + ContactPhone(unescape(value).trim(), phoneKind(types)))
                "EMAIL" -> draft.copy(emails = draft.emails + ContactEmail(unescape(value).trim(), emailKind(types)))
                "ORG" -> draft.copy(organization = unescape(value.substringBefore(';')).trim().ifEmpty { null })
                "NOTE" -> draft.copy(note = unescape(value).trim().ifEmpty { null })
                "BDAY" -> draft.copy(birthday = birthdayOf(value))
                else -> draft
            }
        }
        val clean = draft.copy(
            phones = draft.phones.filter { it.number.isNotEmpty() }.take(ContactDrafts.MAX_ENTRIES),
            emails = draft.emails.filter { it.address.isNotEmpty() }.take(ContactDrafts.MAX_ENTRIES)
        )
        return clean.takeUnless { ContactDrafts.isEmpty(it) }
    }

    private fun splitName(value: String): Pair<String, String> {
        val parts = splitUnescaped(value)
        return unescape(parts.getOrElse(0) { "" }).trim() to unescape(parts.getOrElse(1) { "" }).trim()
    }

    private fun fromFormatted(draft: ContactDraft, formatted: String): ContactDraft {
        val words = formatted.trim().split(' ').filter { it.isNotEmpty() }
        return when {
            words.isEmpty() -> draft
            words.size == 1 -> draft.copy(givenName = words.first())
            else -> draft.copy(givenName = words.dropLast(1).joinToString(" "), familyName = words.last())
        }
    }

    private fun birthdayOf(value: String): PartialDate? {
        val v = value.trim()
        val dashed = BASIC_DATE.find(v)?.destructured?.let { (y, m, d) -> "$y-$m-$d" } ?: v
        return PartialDate.parse(dashed.take(DATE_LENGTH))
    }

    private fun dateText(date: PartialDate): String {
        val md = "%02d-%02d".format(date.month, date.day)
        return date.year?.let { "%04d-$md".format(it) } ?: "--$md"
    }

    private fun phoneType(kind: PhoneKind) = when (kind) {
        PhoneKind.MOBILE -> "CELL"
        PhoneKind.HOME -> "HOME"
        PhoneKind.WORK -> "WORK"
        PhoneKind.MAIN -> "PREF"
        PhoneKind.OTHER -> "VOICE"
    }

    private fun emailLine(email: ContactEmail): String = when (email.kind) {
        EmailKind.HOME -> "EMAIL;TYPE=HOME:${escape(email.address)}"
        EmailKind.WORK -> "EMAIL;TYPE=WORK:${escape(email.address)}"
        EmailKind.OTHER -> "EMAIL:${escape(email.address)}"
    }

    private fun phoneKind(types: String) = when {
        "CELL" in types -> PhoneKind.MOBILE
        "WORK" in types -> PhoneKind.WORK
        "HOME" in types -> PhoneKind.HOME
        "PREF" in types -> PhoneKind.MAIN
        else -> PhoneKind.OTHER
    }

    private fun emailKind(types: String) = when {
        "WORK" in types -> EmailKind.WORK
        "HOME" in types -> EmailKind.HOME
        else -> EmailKind.OTHER
    }

    /** Joins folded lines (a line that starts with a space or tab continues the one before) and drops blank lines. */
    private fun unfold(text: String): List<String> {
        val out = ArrayList<String>()
        for (raw in text.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
            if ((raw.startsWith(" ") || raw.startsWith("\t")) && out.isNotEmpty()) out[out.lastIndex] = out.last() + raw.drop(1)
            else if (raw.isNotBlank()) out += raw
        }
        return out
    }

    private fun splitUnescaped(value: String): List<String> {
        val parts = ArrayList<String>()
        val sb = StringBuilder()
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            when {
                ch == '\\' && i + 1 < value.length -> { sb.append(ch).append(value[i + 1]); i++ }
                ch == ';' -> { parts += sb.toString(); sb.clear() }
                else -> sb.append(ch)
            }
            i++
        }
        parts += sb.toString()
        return parts
    }

    private fun escape(text: String): String =
        text.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\r\n", "\\n").replace("\n", "\\n")

    private fun unescape(text: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '\\' && i + 1 < text.length) {
                val next = text[i + 1]
                sb.append(if (next == 'n' || next == 'N') '\n' else next)
                i++
            } else {
                sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    private val BASIC_DATE = Regex("""^(\d{4})(\d{2})(\d{2})""")
    private const val DATE_LENGTH = 10
}
