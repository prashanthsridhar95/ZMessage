package com.zyke.message.presentation.phone

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.presentation.suite.SuiteIntents

/**
 * The one door other apps may use: `ACTION_DIAL` with a `tel:` number (a number tapped in a web page, a contact app, a text) opens the
 * dial pad of Zyke Phone with the number filled in, and a bare `ACTION_DIAL` opens it empty. Exported, but it takes nothing but that
 * one action and the number in the intent's data, validates it with [SuiteLinks.dial] (anything that is not a plain number is
 * dropped, not passed on) and never places a call: the person still presses Call. It has no screen of its own and finishes at once.
 * Nothing in the intent is logged or stored. The activity of the app itself stays private.
 */
class PhoneDialActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val open = SuiteIntents.intentFor(this, SuiteApps.PHONE, numberLink(intent))
        // A dial request, with a number or without, is a request for the keypad: the app opens on its Dialer tab.
        if (open != null) startActivity(open.putExtra(PhoneActivity.EXTRA_OPEN_DIALER, true))
        finish()
    }

    /** The number of a `tel:` intent as a link, or null (a bare dial, another scheme, or something that is not a number). */
    private fun numberLink(request: Intent?): SuiteLink? {
        if (request?.action != Intent.ACTION_DIAL) return null
        val data: Uri = request.data ?: return null
        if (data.scheme != SCHEME_TEL) return null
        val raw = data.schemeSpecificPart?.take(MAX_RAW).orEmpty()
        return SuiteLinks.dial(Uri.decode(raw))
    }

    private companion object {
        const val SCHEME_TEL = "tel"
        const val MAX_RAW = 64
    }
}
