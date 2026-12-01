package com.zyke.message.presentation.suite

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import com.zyke.message.domain.dialer.DialNumber
import com.zyke.message.domain.messaging.MessageLinks
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteNavigator
import com.zyke.message.domain.suite.SuiteOpenResult
import com.zyke.message.domain.suite.SuiteRoute
import com.zyke.message.domain.suite.SuiteRouting
import com.zyke.message.presentation.MainActivity
import com.zyke.message.presentation.dialer.WhatsAppLauncher

/**
 * Opens a [SuiteLink] or a suite app: the phone-side [SuiteNavigator], installed by the `Application` as `AppSuiteNavigator`. It asks
 * [SuiteRouting] which app owns the link, then starts an explicit intent to that app's activity (see [SuiteIntents]), the phone's own
 * app when the owner is not ready ([SuiteSystemIntents]), or the WhatsApp chat the way the dialer widget does. It starts nothing on its
 * own (only a tap calls it), never throws, and logs nothing about the link. Docs: docs/SUITE.md, section 5.
 */
class SuiteLauncher(context: Context) : SuiteNavigator {
    private val context: Context = context.applicationContext ?: context

    override fun open(link: SuiteLink): SuiteOpenResult = when (val route = SuiteRouting.route(link)) {
        is SuiteRoute.InSuite -> started(inSuiteIntent(route), SuiteOpenResult.OPENED_IN_SUITE)
        is SuiteRoute.OnPhone -> started(SuiteSystemIntents.forLink(route.link), SuiteOpenResult.OPENED_ON_PHONE)
        is SuiteRoute.WhatsAppChat -> whatsApp(route.digits)
    }

    override fun openApp(app: SuiteApps): SuiteOpenResult {
        if (!app.ready) return SuiteOpenResult.UNAVAILABLE
        val intent = if (app == SuiteApps.MESSAGES) Intent(context, MainActivity::class.java) else SuiteIntents.intentFor(context, app)
        return started(intent, SuiteOpenResult.OPENED_IN_SUITE)
    }

    override fun openAccountSettings(): Boolean =
        start(SuiteSystemIntents.accounts()) || start(SuiteSystemIntents.settings())

    private fun inSuiteIntent(route: SuiteRoute.InSuite): Intent? = when (val link = route.link) {
        is SuiteLink.Message -> Intent(context, MainActivity::class.java).setAction(MessageLinks.ACTION_COMPOSE)
            .putExtra(MessageLinks.EXTRA_COMPOSE_TO, link.number).putExtra(MessageLinks.EXTRA_COMPOSE_BODY, "")
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        else -> SuiteIntents.intentFor(context, route.app, link)
    }

    private fun whatsApp(digits: String): SuiteOpenResult {
        val app = WhatsAppLauncher.installed(context).firstOrNull()
        val opened = WhatsAppLauncher.open(context, DialNumber.chatUri(digits), app?.packageName)
        return if (opened) SuiteOpenResult.OPENED_ON_PHONE else SuiteOpenResult.UNAVAILABLE
    }

    private fun started(intent: Intent?, success: SuiteOpenResult): SuiteOpenResult =
        if (intent != null && start(intent)) success else SuiteOpenResult.UNAVAILABLE

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
