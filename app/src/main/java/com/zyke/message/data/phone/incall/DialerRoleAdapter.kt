package com.zyke.message.data.phone.incall

import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.TelecomManager
import androidx.core.app.NotificationManagerCompat
import com.zyke.message.domain.phone.incall.DialerRole

/**
 * Whether Zyke Phone is the phone's default phone app: the dialer role ([RoleManager.ROLE_DIALER]) on Android 10 and later, the telecom
 * default-dialer package before. Reads only: the request to become it is made by the page's button, through the system's own screen.
 */
class DialerRoleAdapter(context: Context) : DialerRole {
    private val app: Context = context.applicationContext ?: context

    override fun isDefault(): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            app.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        } else {
            (app.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager)?.defaultDialerPackage == app.packageName
        }
    }.getOrDefault(false)

    override fun isAvailable(): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            app.getSystemService(RoleManager::class.java)?.isRoleAvailable(RoleManager.ROLE_DIALER) == true
        } else {
            app.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        }
    }.getOrDefault(false)

    override fun callAlertsAllowed(): Boolean =
        runCatching { NotificationManagerCompat.from(app).areNotificationsEnabled() }.getOrDefault(true)
}
