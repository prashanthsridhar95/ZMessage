package com.zyke.message.presentation.suite

import android.content.ContentUris
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import com.zyke.message.domain.suite.ContactRef
import com.zyke.message.domain.suite.SuiteLink
import java.time.ZoneId

/**
 * What the phone's own apps are asked, when the suite app that would own a link is not ready: a dial pad, the contacts and calendar apps.
 * They are plain implicit intents (no permission, no package query); a phone with no such app has nothing to open and the caller says so.
 */
object SuiteSystemIntents {
    /** The intent for [link], or null for a link the phone's own apps cannot show (Message and WhatsApp have their own routes). */
    fun forLink(link: SuiteLink): Intent? = when (link) {
        is SuiteLink.Dial -> Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", link.number, null))
        is SuiteLink.Contact -> Intent(Intent.ACTION_VIEW, contactUri(link.ref))
        is SuiteLink.NewContact -> newContact(link)
        is SuiteLink.Event -> Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, link.id))
        is SuiteLink.NewEvent -> newEvent(link)
        is SuiteLink.Day -> Intent(Intent.ACTION_VIEW, dayUri(link))
        is SuiteLink.Message, is SuiteLink.WhatsApp -> null
    }

    /** The phone's list of accounts, where a Google account is added. [settings] is the fallback when a phone has no such screen. */
    fun accounts(): Intent = Intent(Settings.ACTION_SYNC_SETTINGS)

    fun settings(): Intent = Intent(Settings.ACTION_SETTINGS)

    private fun contactUri(ref: ContactRef): Uri = when (ref) {
        is ContactRef.Id -> ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, ref.value)
        is ContactRef.LookupKey -> Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, Uri.encode(ref.value))
    }

    private fun newContact(link: SuiteLink.NewContact): Intent {
        val intent = Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)
        link.number?.let { intent.putExtra(ContactsContract.Intents.Insert.PHONE, it) }
        link.name?.let { intent.putExtra(ContactsContract.Intents.Insert.NAME, it) }
        return intent
    }

    private fun newEvent(link: SuiteLink.NewEvent): Intent {
        val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
        link.startMillis?.let { intent.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, it) }
        link.title?.let { intent.putExtra(CalendarContract.Events.TITLE, it) }
        link.note?.let { intent.putExtra(CalendarContract.Events.DESCRIPTION, it) }
        return intent
    }

    private fun dayUri(link: SuiteLink.Day): Uri {
        val millis = link.date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(millis.toString()).build()
    }
}
