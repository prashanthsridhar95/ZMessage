package com.zyke.message.presentation.phone

import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.phone.CallLogEntry

/**
 * What Zyke Phone's screen showed last, kept in memory while the app's process lives, so opening the app again draws the recents, the
 * names and pictures and the favourites at once instead of an empty screen that fills a moment later. The view model starts from it and
 * reads everything again behind it. Memory only: nothing is written anywhere, and it is gone when Android ends the process.
 */
internal class PhoneWarmStart {
    class Warm(
        val entries: List<CallLogEntry>,
        val names: Map<String, ContactSummary>,
        val favourites: List<ContactSummary>,
        val contacts: List<ContactSummary>
    )

    @Volatile var last: Warm? = null

    companion object {
        /** The app's one memory, handed to the view model by [PhoneViewModel.Factory]; tests give their own or none. */
        val app = PhoneWarmStart()
    }
}
