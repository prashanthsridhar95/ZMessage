package com.zyke.message.presentation.messaging

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony

/**
 * The system's own request to become the default messaging app: the SMS role on Android 10 and later, the change-default screen before.
 * Only the "Make Zyke my default" button of the Default messaging app page asks for it, for a result; Zyke never starts it by itself.
 */
object DefaultSmsRequest {
    /** The intent to launch for a result, or null when this phone offers no choice of messaging app. */
    fun intent(context: Context): Intent? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(RoleManager::class.java)?.takeIf { it.isRoleAvailable(RoleManager.ROLE_SMS) }
                ?.createRequestRoleIntent(RoleManager.ROLE_SMS)
        } else {
            Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, context.packageName)
        }
    }.getOrNull()
}
