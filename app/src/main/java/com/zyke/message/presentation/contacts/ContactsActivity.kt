package com.zyke.message.presentation.contacts

import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.zyke.message.ZykeMessagesApplication
import com.zyke.message.domain.suite.AppSuiteNavigator
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.presentation.suite.SuiteAppActivity

/**
 * The Contacts app (docs/SUITE.md): not exported, with a task of its own; its launcher icon is the `ContactsLauncher` alias. As an entry
 * point it is the one place that reads the container: it hands the screens a [ContactsDeps] of domain ports and the [SuiteLink] it was
 * opened with (a contact to show, or a number to save).
 */
class ContactsActivity : SuiteAppActivity(SuiteApps.CONTACTS) {
    override fun onCreate(savedInstanceState: Bundle?) {
        // After a rotation the page the link opened is already on the saved stack: do not open it a second time.
        if (savedInstanceState != null) setIntent(Intent(intent).replaceExtras(Bundle()))
        super.onCreate(savedInstanceState)
    }

    @Composable
    override fun Content(link: SuiteLink?) {
        val deps = remember {
            val container = (application as ZykeMessagesApplication).container
            ContactsDeps(
                repository = container.contacts, settings = container.contactsSettings, files = container.contactFiles,
                navigator = AppSuiteNavigator, callLog = container.callLog,
                permissions = ContactsPermissionStates(this, container.contactsSettings), demo = container.demo,
                messagePreviews = container.messagePreviews, calendar = container.deviceCalendar,
                blocker = container.numberBlocker
            )
        }
        ContactsApp(deps, link)
    }
}
