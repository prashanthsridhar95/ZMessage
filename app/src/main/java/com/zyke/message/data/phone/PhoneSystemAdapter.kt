package com.zyke.message.data.phone

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.zyke.message.domain.phone.PhoneSystem
import com.zyke.message.domain.suite.SuitePermission

/** [PhoneSystem] over the package manager and the permission check; the one place that knows how Android answers. */
class PhoneSystemAdapter(context: Context, private val prefs: PhonePrefs) : PhoneSystem {
    private val app: Context = context.applicationContext ?: context

    override fun granted(permission: SuitePermission): Boolean =
        ContextCompat.checkSelfPermission(app, permission.androidName) == PackageManager.PERMISSION_GRANTED

    override fun asked(permission: SuitePermission): Boolean = prefs.asked(permission.name)

    override fun markAsked(permissions: List<SuitePermission>) = prefs.markAsked(permissions.map { it.name })

    override fun hasTelephony(): Boolean = app.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
}
