package com.zyke.message.presentation.contacts

import com.zyke.message.domain.contacts.ContactEmail
import com.zyke.message.domain.contacts.ContactEvent
import com.zyke.message.domain.contacts.ContactPhone
import com.zyke.message.domain.contacts.EmailKind
import com.zyke.message.domain.contacts.EventKind
import com.zyke.message.domain.contacts.PartialDate
import com.zyke.message.domain.contacts.PhoneKind
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** The words the contact pages use for kinds and dates. */
internal object ContactFormat {
    fun phoneKind(kind: PhoneKind): String = when (kind) {
        PhoneKind.MOBILE -> "Mobile"
        PhoneKind.HOME -> "Home"
        PhoneKind.WORK -> "Work"
        PhoneKind.MAIN -> "Main"
        PhoneKind.OTHER -> "Other"
    }

    fun emailKind(kind: EmailKind): String = when (kind) {
        EmailKind.HOME -> "Home"
        EmailKind.WORK -> "Work"
        EmailKind.OTHER -> "Other"
    }

    fun phoneLabel(phone: ContactPhone): String = phone.label ?: phoneKind(phone.kind)

    fun emailLabel(email: ContactEmail): String = email.label ?: emailKind(email.kind)

    fun eventLabel(event: ContactEvent): String = event.label ?: if (event.kind == EventKind.ANNIVERSARY) "Anniversary" else "Date"

    /** "17 May 1990", or "17 May" when the year is not known. */
    fun date(date: PartialDate, locale: Locale = Locale.getDefault()): String {
        val month = Month.of(date.month).getDisplayName(TextStyle.FULL, locale)
        return date.year?.let { "${date.day} $month $it" } ?: "${date.day} $month"
    }
}
