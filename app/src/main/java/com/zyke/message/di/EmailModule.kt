package com.zyke.message.di

import android.content.Context

/**
 * Bank alert emails (opt-in, off until switched on in Settings, Email alerts): the choices and the parsed alerts (private preferences, never in a
 * backup), the app password (sealed with a Keystore key, never in a backup) and the one thing that talks to a mailbox, [com.zyke.message.data.email.ImapClient],
 * built here and nowhere else. In Demo mode there is nothing to store and nothing to connect to.
 */
interface EmailParts {
    val emailAlerts: com.zyke.message.domain.email.EmailAlertRepository
    val emailCredentials: com.zyke.message.domain.email.EmailCredentialStore
    val emailSync: com.zyke.message.domain.email.EmailSync
}

internal class EmailModule(private val context: Context, private val demo: Boolean) : EmailParts {
    override val emailAlerts: com.zyke.message.domain.email.EmailAlertRepository by lazy { if (demo) com.zyke.message.domain.email.NoEmailAlerts else com.zyke.message.data.repository.EmailAlertRepositoryImpl(context) }
    override val emailCredentials: com.zyke.message.domain.email.EmailCredentialStore by lazy { if (demo) com.zyke.message.domain.email.NoEmailCredentials else com.zyke.message.data.email.EmailPasswordVault(context) }
    override val emailSync: com.zyke.message.domain.email.EmailSync by lazy {
        com.zyke.message.domain.email.EmailSync(emailAlerts, emailCredentials, if (demo) com.zyke.message.domain.email.NoMailSource else com.zyke.message.data.email.ImapClient())
    }
}
