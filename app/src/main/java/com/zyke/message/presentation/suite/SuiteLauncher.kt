package com.zyke.message.presentation.suite

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.zyke.message.domain.dialer.DialNumber
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteNavigator
import com.zyke.message.domain.suite.SuiteOpenResult
import com.zyke.message.domain.suite.SuitePackages
import com.zyke.message.domain.suite.SuiteRoute
import com.zyke.message.domain.suite.SuiteRouting
import com.zyke.message.presentation.dialer.WhatsAppLauncher

/**
 * Opens a [SuiteLink] or a suite app: the phone-side [SuiteNavigator], installed by the `Application` as `AppSuiteNavigator`. It asks
 * [SuiteRouting] which app owns the link, then starts that app's activity: directly when this app holds it ([SuiteIntents]), through the
 * link door of the Zyke app that holds it otherwise ([SuiteIntents.doorIntent], see [SuitePackages]), and the phone's own app when that
 * Zyke app is not installed or the owner is not ready ([SuiteSystemIntents]); or the WhatsApp chat the way the dialer widget does. It
 * starts nothing on its own (only a tap calls it), never throws, and logs nothing about the link. Docs: docs/SUITE.md, section 5.
 */
class SuiteLauncher(context: Context) : SuiteNavigator {
    private val context: Context = context.applicationContext ?: context

    override fun open(link: SuiteLink): SuiteOpenResult = when (val route = SuiteRouting.route(link)) {
        is SuiteRoute.InSuite -> when {
            start(inSuiteIntent(route.app, route.link)) -> SuiteOpenResult.OPENED_IN_SUITE
            else -> started(onPhone(route.link), SuiteOpenResult.OPENED_ON_PHONE)
        }
        is SuiteRoute.OnPhone -> started(onPhone(route.link), SuiteOpenResult.OPENED_ON_PHONE)
        is SuiteRoute.WhatsAppChat -> whatsApp(route.digits)
    }

    override fun openApp(app: SuiteApps): SuiteOpenResult {
        if (!app.ready) return SuiteOpenResult.UNAVAILABLE
        return if (start(inSuiteIntent(app, null))) SuiteOpenResult.OPENED_IN_SUITE else SuiteOpenResult.UNAVAILABLE
    }

    override fun openAccountSettings(): Boolean =
        start(SuiteSystemIntents.accounts()) || start(SuiteSystemIntents.settings())

    /** [app]'s own activity when this app holds it, else the door of the Zyke app that does (a missing app's door does not resolve). */
    private fun inSuiteIntent(app: SuiteApps, link: SuiteLink?): Intent? = when {
        !SuitePackages.isLocal(app, context.packageName) -> SuiteIntents.doorIntent(app, link)
        app == SuiteApps.MESSAGES -> SuiteIntents.messagesIntent(context, link)
        else -> SuiteIntents.intentFor(context, app, link)
    }

    /** The phone's own app for [link]; a message with Zyke Message missing goes to whichever app the phone uses for texts. */
    private fun onPhone(link: SuiteLink): Intent? = when (link) {
        is SuiteLink.Message -> Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", link.number, null))
        else -> SuiteSystemIntents.forLink(link)
    }

    private fun whatsApp(digits: String): SuiteOpenResult {
        val app = WhatsAppLauncher.installed(context).firstOrNull()
        val opened = WhatsAppLauncher.open(context, DialNumber.chatUri(digits), app?.packageName)
        return if (opened) SuiteOpenResult.OPENED_ON_PHONE else SuiteOpenResult.UNAVAILABLE
    }

    private fun started(intent: Intent?, success: SuiteOpenResult): SuiteOpenResult =
        if (start(intent)) success else SuiteOpenResult.UNAVAILABLE

    private fun start(intent: Intent?): Boolean = intent != null && try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
