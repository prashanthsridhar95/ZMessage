package com.zyke.message.presentation.phone.incall

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telecom.TelecomManager

/**
 * The system's own request to become the default phone app: the dialer role on Android 10 and later, the change-default-dialer screen before.
 * Only the "Make Zyke Phone my default" button of the Default phone app page asks for it, for a result; Zyke never starts it by itself.
 */
object DefaultPhoneRequest {
    /** The intent to launch for a result, or null when this phone offers no choice of phone app. */
    fun intent(context: Context): Intent? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(RoleManager::class.java)?.takeIf { it.isRoleAvailable(RoleManager.ROLE_DIALER) }
                ?.createRequestRoleIntent(RoleManager.ROLE_DIALER)
        } else {
            Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
        }
    }.getOrNull()
}
