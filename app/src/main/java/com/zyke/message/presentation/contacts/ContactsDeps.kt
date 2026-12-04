package com.zyke.message.presentation.contacts

import com.zyke.message.domain.calendar.CalendarRepository
import com.zyke.message.domain.calendar.NoCalendarRepository
import com.zyke.message.domain.contacts.ContactFiles
import com.zyke.message.domain.contacts.ContactsRepository
import com.zyke.message.domain.contacts.ContactsSettings
import com.zyke.message.domain.contacts.MessagePreviewSource
import com.zyke.message.domain.contacts.NoMessagePreviews
import com.zyke.message.domain.phone.CallLogRepository
import com.zyke.message.domain.phone.NoNumberBlocker
import com.zyke.message.domain.phone.NumberBlocker
import com.zyke.message.domain.suite.SuiteNavigator
import com.zyke.message.domain.suite.SuitePermissionStates

/** Everything the Contacts screens' view models are built from: domain ports only, assembled once by [ContactsActivity]. */
class ContactsDeps(
    val repository: ContactsRepository,
    val settings: ContactsSettings,
    val files: ContactFiles,
    val navigator: SuiteNavigator,
    val callLog: CallLogRepository,
    val permissions: SuitePermissionStates,
    val demo: Boolean,
    /** The last texts with a number, from Zyke Message's own inbox (the contact page's "Messages" tray). */
    val messagePreviews: MessagePreviewSource = NoMessagePreviews,
    /** The phone's calendar, read only to show the upcoming events that name a contact. */
    val calendar: CalendarRepository = NoCalendarRepository,
    /** The phone's own blocked-numbers list, for Block contact. */
    val blocker: NumberBlocker = NoNumberBlocker
)
