package com.zyke.message.domain.contacts

/** What kind of place a contact lives in. */
enum class AccountKind { GOOGLE, SIM, DEVICE, OTHER }

/**
 * An account contacts can be saved in, as the contacts provider names it: [name] (an address, or empty for the phone itself) and [type]
 * (`com.google`, a SIM type, or empty for "only on this phone"). Zyke does not sign in to anything: the accounts are the ones the person
 * already added in Android's settings, and Google's own sync adapter syncs what is written to them.
 */
data class ContactAccount(val name: String, val type: String) {
    val kind: AccountKind
        get() = when {
            type == GOOGLE_TYPE -> AccountKind.GOOGLE
            type.contains("sim", ignoreCase = true) -> AccountKind.SIM
            name.isEmpty() && type.isEmpty() -> AccountKind.DEVICE
            else -> AccountKind.OTHER
        }

    /** What to call it on screen: the address for an account, "On this phone" for the phone itself. */
    val title: String get() = if (kind == AccountKind.DEVICE) "On this phone" else name.ifEmpty { type }

    companion object {
        const val GOOGLE_TYPE = "com.google"

        /** Contacts that belong to no account. */
        val DEVICE = ContactAccount("", "")
    }
}

/** A real month and day, with a year when known (a birthday the person did not fill the year of). */
data class PartialDate(val month: Int, val day: Int, val year: Int? = null) {
    init {
        require(month in 1..MONTHS) { "month" }
        require(day in 1..MAX_DAY) { "day" }
        require(year == null || year in MIN_YEAR..MAX_YEAR) { "year" }
    }

    companion object {
        private const val MONTHS = 12
        private const val MAX_DAY = 31
        private const val MIN_YEAR = 1
        private const val MAX_YEAR = 9999

        /** Reads `yyyy-MM-dd` or the provider's yearless `--MM-dd`; null for anything else. */
        fun parse(text: String): PartialDate? {
            val trimmed = text.trim()
            val yearless = trimmed.startsWith("--")
            val numbers = trimmed.removePrefix("--").split('-').map { it.toIntOrNull() ?: return null }
            return runCatching {
                when {
                    yearless && numbers.size == 2 -> PartialDate(numbers[0], numbers[1])
                    !yearless && numbers.size == 3 -> PartialDate(numbers[1], numbers[2], numbers[0])
                    else -> null
                }
            }.getOrNull()
        }
    }
}

enum class PhoneKind { MOBILE, HOME, WORK, MAIN, OTHER }

enum class EmailKind { HOME, WORK, OTHER }

data class ContactPhone(val number: String, val kind: PhoneKind = PhoneKind.MOBILE, val label: String? = null, val primary: Boolean = false)

data class ContactEmail(val address: String, val kind: EmailKind = EmailKind.HOME, val label: String? = null)

/** What a list row needs; the full [Contact] is fetched when one is opened. */
data class ContactSummary(
    val id: Long,
    val lookupKey: String,
    val displayName: String,
    val starred: Boolean = false,
    val hasPhoto: Boolean = false,
    val primaryNumber: String? = null,
    val accountKind: AccountKind = AccountKind.DEVICE
) {
    /** The letter a list is sectioned under: the first letter of the name, or `#` for a digit, symbol or empty name. */
    val section: Char
        get() = displayName.firstOrNull { it.isLetterOrDigit() }?.takeIf { it.isLetter() }?.uppercaseChar() ?: '#'
}

/** One contact in full. */
data class Contact(
    val id: Long,
    val lookupKey: String,
    val displayName: String,
    val givenName: String = "",
    val familyName: String = "",
    val phones: List<ContactPhone> = emptyList(),
    val emails: List<ContactEmail> = emptyList(),
    val organization: String? = null,
    val note: String? = null,
    val birthday: PartialDate? = null,
    val starred: Boolean = false,
    val hasPhoto: Boolean = false,
    /** The accounts its raw contacts live in (more than one after a merge). */
    val accounts: List<ContactAccount> = emptyList(),
    val addresses: List<ContactAddress> = emptyList(),
    /** Dates other than the birthday (an anniversary, a custom date). */
    val events: List<ContactEvent> = emptyList(),
    val websites: List<String> = emptyList(),
    /** The ids of the [ContactGroup]s (labels) it belongs to. */
    val groupIds: List<Long> = emptyList()
) {
    /** The number to call first: the one marked primary, else the first. */
    val primaryNumber: String? get() = (phones.firstOrNull { it.primary } ?: phones.firstOrNull())?.number

    fun summary(): ContactSummary = ContactSummary(
        id, lookupKey, displayName, starred, hasPhoto, primaryNumber, accounts.firstOrNull()?.kind ?: AccountKind.DEVICE
    )
}

/** A postal address as one written block of text; [label] is the person's own name for it ("Home", "Work") when there is one. */
data class ContactAddress(val formatted: String, val label: String? = null)

enum class EventKind { ANNIVERSARY, OTHER }

/** A date on a contact besides the birthday. */
data class ContactEvent(val date: PartialDate, val kind: EventKind = EventKind.OTHER, val label: String? = null)

/** A contact group, called a label in Google Contacts. */
data class ContactGroup(val id: Long, val title: String, val account: ContactAccount, val memberCount: Int = 0)

/** Everything the editor collects. [id] null creates; otherwise the contact is updated. */
data class ContactDraft(
    val id: Long? = null,
    val givenName: String = "",
    val familyName: String = "",
    val phones: List<ContactPhone> = emptyList(),
    val emails: List<ContactEmail> = emptyList(),
    val organization: String? = null,
    val note: String? = null,
    val birthday: PartialDate? = null,
    /** Where a NEW contact is saved; ignored when updating. Null: the person's chosen default account. */
    val account: ContactAccount? = null,
    /** Rows the editor does not show. A create writes them (a restored contact keeps them); an update leaves the stored ones alone. */
    val addresses: List<ContactAddress> = emptyList(),
    val events: List<ContactEvent> = emptyList(),
    val websites: List<String> = emptyList()
)

/** Why a draft cannot be saved. */
enum class ContactDraftProblem { EMPTY, NUMBER_INVALID, EMAIL_INVALID, TOO_MANY_ENTRIES }

/** The checks the editor and the repository share. */
object ContactDrafts {
    const val MAX_ENTRIES = 20

    /** What is wrong with [draft], or null when it can be saved. A contact needs a name, a number, an email or an organisation. */
    fun problem(draft: ContactDraft): ContactDraftProblem? = when {
        draft.phones.size > MAX_ENTRIES || draft.emails.size > MAX_ENTRIES -> ContactDraftProblem.TOO_MANY_ENTRIES
        draft.phones.any { !numberLooksValid(it.number) } -> ContactDraftProblem.NUMBER_INVALID
        draft.emails.any { !emailLooksValid(it.address) } -> ContactDraftProblem.EMAIL_INVALID
        isEmpty(draft) -> ContactDraftProblem.EMPTY
        else -> null
    }

    fun isEmpty(draft: ContactDraft): Boolean = draft.givenName.isBlank() && draft.familyName.isBlank() && draft.phones.isEmpty() &&
        draft.emails.isEmpty() && draft.organization.isNullOrBlank()

    /** The name shown for a draft that has no name (its number, else its email, else the organisation). */
    fun displayName(draft: ContactDraft): String {
        val name = listOf(draft.givenName, draft.familyName).filter { it.isNotBlank() }.joinToString(" ") { it.trim() }
        return name.ifEmpty { draft.phones.firstOrNull()?.number ?: draft.emails.firstOrNull()?.address ?: draft.organization.orEmpty() }
    }

    private fun numberLooksValid(number: String): Boolean {
        val digits = number.count { it.isDigit() }
        return digits in MIN_DIGITS..MAX_DIGITS && number.all { it.isDigit() || it in NUMBER_PUNCTUATION }
    }

    private fun emailLooksValid(address: String): Boolean {
        val at = address.indexOf('@')
        val dot = address.indexOf('.', at)
        return at > 0 && at == address.lastIndexOf('@') && dot > at + 1 && !address.endsWith(".") && address.none { it.isWhitespace() }
    }

    private const val MIN_DIGITS = 3
    private const val MAX_DIGITS = 20
    private const val NUMBER_PUNCTUATION = "+-() .*#,;"
}

/** What deleting a contact needs to be undone: the same contact written again, in the account it lived in. */
object ContactRestore {
    /** The draft that brings [contact] back (name, numbers, emails, organisation, note, dates, addresses), in its first account. */
    fun draftOf(contact: Contact): ContactDraft = ContactDraft(
        givenName = contact.givenName, familyName = contact.familyName, phones = contact.phones, emails = contact.emails,
        organization = contact.organization, note = contact.note, birthday = contact.birthday,
        account = contact.accounts.firstOrNull(), addresses = contact.addresses, events = contact.events, websites = contact.websites
    )
}
