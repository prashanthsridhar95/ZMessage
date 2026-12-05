package com.zyke.message.data.suite

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.zyke.message.domain.demo.AppDemo
import com.zyke.message.domain.model.AppIconChoice
import com.zyke.message.domain.suite.IconComponentState
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuitePackages
import com.zyke.message.domain.suite.SuiteIconColours
import com.zyke.message.domain.suite.SuiteIconRules
import com.zyke.message.domain.suite.SuiteIconState
import com.zyke.message.domain.suite.SuiteIcons

/**
 * Shows, hides and recolours the launcher icons of the suite apps by enabling or disabling their `<activity-alias>` (`PackageManager`),
 * with `DONT_KILL_APP` so the app keeps running. Each app has one alias per icon colour ([SuiteIconColours]); a shown icon is exactly one
 * enabled alias, the chosen colour, which is kept in the private `suite_icons` preferences so a hidden icon comes back in it. A new colour
 * is enabled before the old one is disabled, so the icon never disappears. Every show/hide decision is [SuiteIconRules]. A phone or
 * launcher that refuses leaves the icon as it was. Demo mode never changes the real launcher. Docs: docs/SUITE.md, section 7.
 */
class SuiteIconsAdapter(context: Context) : SuiteIcons {
    private val context: Context = context.applicationContext ?: context
    private val prefs = this.context.getSharedPreferences("suite_icons", Context.MODE_PRIVATE)

    override fun state(app: SuiteApps): SuiteIconState =
        if (held(app)) SuiteIconRules.iconState(app, read(app)) else SuiteIconState.NOT_AVAILABLE

    override fun setShown(app: SuiteApps, shown: Boolean): Boolean {
        if (!app.iconCanBeHidden || !changeable(app)) return false
        return if (shown) showOnly(app, colour(app)) else SuiteIconColours.aliases(app).all { write(it, enabled = false) }
    }

    override fun reconcile() {
        if (AppDemo.active) return
        SuiteApps.entries.filter(::held).forEach(::reconcile)
    }

    private fun reconcile(app: SuiteApps) {
        val state = read(app)
        when (SuiteIconRules.reconciled(app, state)) {
            IconComponentState.ENABLED -> showOnly(app, colour(app))
            null -> if (wrongColour(app, state)) showOnly(app, colour(app))
            else -> SuiteIconColours.aliases(app).forEach { write(it, enabled = false) }
        }
    }

    /** Whether this app holds [app]'s icons: each of the three Zyke apps shows and colours only its own (see [SuitePackages]). */
    private fun held(app: SuiteApps): Boolean = SuitePackages.isLocal(app, context.packageName)

    /** Whether this app may change [app]'s icon now: finished, held here, and not in Demo mode (which never touches the launcher). */
    private fun changeable(app: SuiteApps): Boolean = app.ready && held(app) && !AppDemo.active

    /** A shown icon in a colour other than the chosen one (a restore, an update). */
    private fun wrongColour(app: SuiteApps, state: IconComponentState): Boolean {
        val recolourable = app.iconCanBeHidden && app.ready
        return recolourable && state == IconComponentState.ENABLED && enabledColour(app) != colour(app)
    }

    override fun colour(app: SuiteApps): AppIconChoice = AppIconChoice.fromStored(prefs.getString(app.id, null))

    override fun setColour(app: SuiteApps, choice: AppIconChoice): Boolean {
        if (app.aliasName == null || !changeable(app)) return false
        prefs.edit().putString(app.id, choice.id).apply()
        return if (read(app) == IconComponentState.ENABLED) showOnly(app, choice) else true
    }

    /** Enables [choice]'s alias first, then disables every other colour of [app]. */
    private fun showOnly(app: SuiteApps, choice: AppIconChoice): Boolean {
        val target = SuiteIconColours.aliasName(app, choice) ?: return false
        if (!write(target, enabled = true)) return false
        SuiteIconColours.aliases(app).filter { it != target }.forEach { write(it, enabled = false) }
        return true
    }

    /** The colour whose alias is enabled now, or null when none is. */
    private fun enabledColour(app: SuiteApps): AppIconChoice? =
        SuiteIconColours.choices.firstOrNull { choice ->
            SuiteIconColours.aliasName(app, choice)?.let(::setting) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }

    /** Shown when any colour of [app] is enabled; otherwise the state of its own alias (never touched, or hidden). */
    private fun read(app: SuiteApps): IconComponentState {
        val own = app.aliasName ?: return IconComponentState.ENABLED
        if (enabledColour(app) != null) return IconComponentState.ENABLED
        return when (setting(own)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> IconComponentState.ENABLED
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> IconComponentState.MANIFEST_DEFAULT
            else -> IconComponentState.DISABLED
        }
    }

    private fun setting(name: String): Int = try {
        context.packageManager.getComponentEnabledSetting(ComponentName(context, name))
    } catch (_: IllegalArgumentException) {
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
    }

    private fun write(name: String, enabled: Boolean): Boolean {
        val wanted = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        if (setting(name) == wanted) return true
        return try {
            context.packageManager.setComponentEnabledSetting(ComponentName(context, name), wanted, PackageManager.DONT_KILL_APP)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }
}
