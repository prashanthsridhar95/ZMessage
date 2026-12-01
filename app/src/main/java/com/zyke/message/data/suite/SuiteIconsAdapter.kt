package com.zyke.message.data.suite

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.zyke.message.domain.demo.AppDemo
import com.zyke.message.domain.suite.IconComponentState
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteIconRules
import com.zyke.message.domain.suite.SuiteIconState
import com.zyke.message.domain.suite.SuiteIcons

/**
 * Shows and hides the launcher icons of the suite apps by enabling or disabling their `<activity-alias>` (`PackageManager`), with
 * `DONT_KILL_APP` so the app keeps running. It only reads and writes the component setting; every decision is [SuiteIconRules]. A phone
 * or launcher that refuses leaves the icon as it was. Demo mode never changes the real launcher. Docs: docs/SUITE.md, section 7.
 */
class SuiteIconsAdapter(context: Context) : SuiteIcons {
    private val context: Context = context.applicationContext ?: context

    override fun state(app: SuiteApps): SuiteIconState = SuiteIconRules.iconState(app, read(app))

    override fun setShown(app: SuiteApps, shown: Boolean): Boolean {
        if (!app.iconCanBeHidden || !app.ready || AppDemo.active) return false
        return write(app, SuiteIconRules.forChoice(shown))
    }

    override fun reconcile() {
        if (AppDemo.active) return
        SuiteApps.entries.forEach { app ->
            SuiteIconRules.reconciled(app, read(app))?.let { write(app, it) }
        }
    }

    private fun read(app: SuiteApps): IconComponentState {
        val name = app.aliasName ?: return IconComponentState.ENABLED
        val setting = try {
            context.packageManager.getComponentEnabledSetting(ComponentName(context, name))
        } catch (_: IllegalArgumentException) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        }
        return when (setting) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> IconComponentState.ENABLED
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> IconComponentState.MANIFEST_DEFAULT
            else -> IconComponentState.DISABLED
        }
    }

    private fun write(app: SuiteApps, target: IconComponentState): Boolean {
        val name = app.aliasName ?: return false
        val setting = if (target == IconComponentState.ENABLED) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        return try {
            context.packageManager.setComponentEnabledSetting(ComponentName(context, name), setting, PackageManager.DONT_KILL_APP)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }
}
