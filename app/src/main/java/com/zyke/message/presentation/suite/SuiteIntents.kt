package com.zyke.message.presentation.suite

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.zyke.message.domain.messaging.MessageLinks
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.domain.suite.SuitePackages
import com.zyke.message.presentation.MainActivity
import com.zyke.message.presentation.calendar.CalendarActivity
import com.zyke.message.presentation.contacts.ContactsActivity
import com.zyke.message.presentation.phone.PhoneActivity

/**
 * The two ends of an explicit intent to a suite app's activity: [intentFor] puts a [SuiteLink] on it (as the string extras of
 * [SuiteLinks.encode]) and [linkOf] reads it back, validating again with [SuiteLinks.decode]. The activities are not exported, so only this
 * app's own code can send one. A suite app held by one of the other two Zyke apps (see [SuitePackages]) is reached through that app's
 * link door instead ([doorIntent]; the door is [SuiteLinkActivity], guarded by a signature permission), and the link is decoded and
 * validated again there. Nothing here logs or stores a link.
 */
object SuiteIntents {
    private const val KIND = SuiteLinks.INTENT_KIND
    private const val PREFIX = SuiteLinks.INTENT_PREFIX

    /** The activity of [app], or null for Messages (its screen is `MainActivity`, reached by its own links). */
    fun activityOf(app: SuiteApps): Class<out Activity>? = when (app) {
        SuiteApps.MESSAGES -> null
        SuiteApps.PHONE -> PhoneActivity::class.java
        SuiteApps.CONTACTS -> ContactsActivity::class.java
        SuiteApps.CALENDAR -> CalendarActivity::class.java
    }

    /** An intent that opens [app]'s home, or, with a [link], the screen for it; null when [app] has no activity of its own. */
    fun intentFor(context: Context, app: SuiteApps, link: SuiteLink? = null): Intent? {
        val target = activityOf(app) ?: return null
        return withLink(Intent(context, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), link)
    }

    /**
     * The intent that opens Zyke Message in this app: the compose screen for a [SuiteLink.Message], the conversation with [threadAddress]
     * when one is given, or the inbox.
     */
    fun messagesIntent(context: Context, link: SuiteLink? = null, threadAddress: String? = null): Intent {
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return when {
            link is SuiteLink.Message -> intent.setAction(MessageLinks.ACTION_COMPOSE)
                .putExtra(MessageLinks.EXTRA_COMPOSE_TO, link.number).putExtra(MessageLinks.EXTRA_COMPOSE_BODY, "")
            threadAddress != null -> intent.putExtra(MessageLinks.EXTRA_THREAD_ADDRESS, threadAddress)
            else -> intent
        }
    }

    /** An intent to the link door of the Zyke app that holds [app] (another package), for [app]'s home or, with a [link], its screen. */
    fun doorIntent(app: SuiteApps, link: SuiteLink? = null): Intent {
        val intent = Intent().setClassName(SuitePackages.of(app), SuitePackages.LINK_DOOR)
            .putExtra(SuitePackages.EXTRA_APP, app.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return withLink(intent, link)
    }

    /** This app's home screen: Zyke Message's inbox, Zyke Phone's dial screen or Zyke Calendar, whichever this app is. */
    fun home(context: Context): Intent {
        val app = SuitePackages.appsIn(context.packageName).minOrNull() ?: SuiteApps.MESSAGES
        return (if (app == SuiteApps.MESSAGES) null else intentFor(context, app)) ?: messagesIntent(context)
    }

    /** The link door's [doorIntent] for the conversation with [address] in Zyke Message. */
    fun messagesDoorIntent(address: String): Intent = doorIntent(SuiteApps.MESSAGES).putExtra(MessageLinks.EXTRA_THREAD_ADDRESS, address)

    private fun withLink(intent: Intent, link: SuiteLink?): Intent {
        if (link != null) {
            val wire = SuiteLinks.encode(link)
            intent.putExtra(KIND, wire.kind)
            wire.extras.forEach { (key, value) -> intent.putExtra(PREFIX + key, value) }
        }
        return intent
    }

    /** The link [intent] carries, or null when it has none or it is not valid. */
    fun linkOf(intent: Intent?): SuiteLink? {
        if (intent == null) return null
        val kind = intent.getStringExtra(KIND)
        val extras = SuiteLinks.EXTRA_KEYS.associateWith { intent.getStringExtra(PREFIX + it) }
        return SuiteLinks.decode(kind, extras)
    }
}
