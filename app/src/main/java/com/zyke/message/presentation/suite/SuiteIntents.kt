package com.zyke.message.presentation.suite

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.presentation.calendar.CalendarActivity
import com.zyke.message.presentation.contacts.ContactsActivity
import com.zyke.message.presentation.phone.PhoneActivity

/**
 * The two ends of an explicit intent to a suite app's activity: [intentFor] puts a [SuiteLink] on it (as the string extras of
 * [SuiteLinks.encode]) and [linkOf] reads it back, validating again with [SuiteLinks.decode]. The activities are not exported, so only this
 * app's own code can send one; the check on the way in is for a bug, not for an attacker. Nothing here logs or stores a link.
 */
object SuiteIntents {
    private const val KIND = "com.zyke.message.suite.KIND"
    private const val PREFIX = "com.zyke.message.suite.EXTRA_"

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
        val intent = Intent(context, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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
