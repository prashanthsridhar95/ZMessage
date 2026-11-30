package com.zyke.message.presentation

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.zyke.message.domain.messaging.MessageLinks
import com.zyke.message.domain.messaging.SmsIntents

/**
 * The compose entry other apps reach with sms:, smsto:, mms: and mmsto: links ("Text this number"). It has no screen: it reads the number and the
 * text out of the link ([SmsIntents.parse] checks the scheme, the number and the text) and opens the app's own compose screen with them filled in.
 * Nothing is sent from here and nothing is sent without the person pressing Send in the app. It holds no container, store or view model.
 */
class ComposeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val link = intent
        val draft = runCatching {
            val body = link?.getCharSequenceExtra("sms_body") ?: link?.getCharSequenceExtra(Intent.EXTRA_TEXT)
            SmsIntents.parse(link?.data?.toString(), body)
        }.getOrDefault(com.zyke.message.domain.messaging.ComposeDraft.EMPTY)
        startActivity(
            Intent(this, MainActivity::class.java).setAction(MessageLinks.ACTION_COMPOSE)
                .putExtra(MessageLinks.EXTRA_COMPOSE_TO, draft.recipient).putExtra(MessageLinks.EXTRA_COMPOSE_BODY, draft.body)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        )
        finish()
    }
}
