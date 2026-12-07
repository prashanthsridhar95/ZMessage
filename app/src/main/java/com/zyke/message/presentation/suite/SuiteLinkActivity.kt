package com.zyke.message.presentation.suite

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.zyke.message.domain.messaging.MessageLinks
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuitePackages

/**
 * The link door: how one Zyke app opens a screen of another (Zyke Message, Zyke Phone, Zyke Contacts, Zyke Calendar). It is the only
 * activity the four exchange, exported but guarded by [SuitePackages.LINK_PERMISSION] (protection level "signature"), so only an app
 * signed with the same key can start it. It has no screen: it reads which suite app the intent is for, refuses one this app does not
 * hold, decodes and validates the link again ([SuiteIntents.linkOf]), starts the app's own activity and finishes. Nothing is logged.
 */
class SuiteLinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            localIntent(intent)?.let(::startActivity)
        } catch (ignored: RuntimeException) {
            // A screen that cannot open leaves the person where they were.
        }
        finish()
    }

    private fun localIntent(from: Intent?): Intent? {
        val app = SuiteApps.fromId(from?.getStringExtra(SuitePackages.EXTRA_APP)) ?: return null
        if (!SuitePackages.isLocal(app, packageName)) return null
        val link = SuiteIntents.linkOf(from)
        if (app != SuiteApps.MESSAGES) return SuiteIntents.intentFor(this, app, link)
        val address = from?.getStringExtra(MessageLinks.EXTRA_THREAD_ADDRESS)?.takeIf { it.isNotBlank() && it.length <= MAX_ADDRESS }
        return SuiteIntents.messagesIntent(this, link, address)
    }

    private companion object {
        const val MAX_ADDRESS = 64
    }
}
