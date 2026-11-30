package com.zyke.message.data.diag

import android.content.Context
import com.zyke.message.domain.diag.LogShareResult
import com.zyke.message.domain.diag.LogSharing

/** [LogSharing] over the crash-proof [LogShare], for the screens that offer "Share logs" (the launcher shortcut uses [LogShare] directly). */
class LogShareAdapter(context: Context) : LogSharing {
    private val app = context.applicationContext

    override fun share(): LogShareResult = when (LogShare.share(app)) {
        LogShare.Result.SHARED -> LogShareResult.SHARED
        LogShare.Result.NOTHING_YET -> LogShareResult.NOTHING_YET
        LogShare.Result.FAILED -> LogShareResult.FAILED
    }
}
