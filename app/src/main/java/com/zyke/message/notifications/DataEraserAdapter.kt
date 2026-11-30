package com.zyke.message.notifications

import android.content.Context
import com.zyke.message.data.DataWipe
import com.zyke.message.data.demo.DemoMode
import com.zyke.message.domain.privacy.DataEraser

/**
 * "Delete all my data" ([DataEraser]): stops what the deleted setup had switched on (the morning digest alarm, the live receiver, flight and
 * train tracking), then has [DataWipe] delete every file and key. Nothing happens in Demo mode, which has nothing real on disk.
 */
class DataEraserAdapter(context: Context) : DataEraser {
    private val app = context.applicationContext

    override fun eraseAll() {
        if (DemoMode.active) return
        runCatching { DigestScheduler(app).apply(false) }
        runCatching { LiveAlerts.setEnabled(app, false) }
        runCatching { FlightTrackingControl.cancelAll(app) }
        runCatching { TrainTrackingControl.cancelAll(app) }
        DataWipe.wipe(app)
    }
}
