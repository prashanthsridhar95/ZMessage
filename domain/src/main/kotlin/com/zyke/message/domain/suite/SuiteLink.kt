package com.zyke.message.domain.suite

import java.time.LocalDate

/**
 * A request from one place in Zyke to another ("call this number", "open this contact", "add an event on this day"). Pure values, so a
 * screen, a notification or a widget can build one and [SuiteNavigator] (on the phone) decides which app shows it. Build them with
 * [SuiteLinks], which normalises and validates; the constructors do not. Equality is by value, so a link is a safe state or map key.
 */
sealed interface SuiteLink {
    /** Place a call (or open the dial pad with it filled in). [number] is [SuiteLinks.dial]'s normal form. */
    data class Dial(val number: String) : SuiteLink

    /** Open Zyke Message's compose screen to [number]. */
    data class Message(val number: String) : SuiteLink

    /** Open a WhatsApp chat; [digits] is the international number with no plus (`919876543210`). */
    data class WhatsApp(val digits: String) : SuiteLink

    /** Show one contact. */
    data class Contact(val ref: ContactRef) : SuiteLink

    /** Start a new contact, optionally with a number and a name already filled in. */
    data class NewContact(val number: String? = null, val name: String? = null) : SuiteLink

    /** Show one calendar event ([id] is the calendar provider's event id). */
    data class Event(val id: Long) : SuiteLink

    /** Start a new event; every field is optional. [startMillis] is epoch milliseconds. */
    data class NewEvent(val startMillis: Long? = null, val title: String? = null, val note: String? = null) : SuiteLink

    /** Show one day of the calendar. */
    data class Day(val date: LocalDate) : SuiteLink
}

/** How a contact is named in a link: by the provider's row id, or by its lookup key (which survives a sync or a merge). */
sealed interface ContactRef {
    data class Id(val value: Long) : ContactRef
    data class LookupKey(val value: String) : ContactRef
}
