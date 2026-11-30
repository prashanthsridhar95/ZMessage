package com.zyke.message.data.sms

import android.app.role.RoleManager
import android.content.Context
import android.os.Build
import android.provider.Telephony
import com.zyke.message.domain.messaging.SmsRole

/**
 * Whether Zyke is the phone's default SMS app, (the SMS role, [RoleManager.ROLE_SMS], on Android 10 and later). The request to become it is made by the page's button only.
 */
class DefaultSmsRole(context: Context) : SmsRole {
    private val appContext: Context = context.applicationContext ?: context

    override fun isDefault(): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appContext.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(appContext) == appContext.packageName
        }
    }.getOrDefault(false)

    override fun isAvailable(): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appContext.getSystemService(RoleManager::class.java)?.isRoleAvailable(RoleManager.ROLE_SMS) == true
        } else {
            appContext.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TELEPHONY)
        }
    }.getOrDefault(false)
}
