package com.zyke.message.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.zyke.message.R
import com.zyke.message.data.phone.recording.RecordingHost
import com.zyke.message.data.phone.recording.RecordingHostCallbacks
import com.zyke.message.domain.phone.recording.AppRecording
import com.zyke.message.domain.phone.recording.RecordingCopy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * The foreground service that keeps a call recording alive (type microphone, with the notification Android requires). It records nothing
 * itself: it goes to the foreground, tells the recorder it may open the microphone ([RecordingHostCallbacks.hostReady]), and stops when the
 * recorder is done or its Stop button is tapped. Started only by the recorder, which has already checked the person's consent and the
 * microphone permission; never started by a boot, an alarm or a receiver. If Android refuses the foreground start, the recorder is told and
 * nothing is recorded. The notification names no number and no person.
 */
class CallRecordingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            scope.launch {
                runCatching { AppRecording.coordinator.stop() }
                stopSelf()
            }
            return START_NOT_STICKY
        }
        val callbacks = AppRecording.recorder as? RecordingHostCallbacks
        val promoted = runCatching { goForeground(notification(this)) }.isSuccess
        if (promoted) callbacks?.hostReady() else {
            callbacks?.hostFailed()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun goForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(ID, notification)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.zyke.message.action.STOP_CALL_RECORDING"
        private const val CHANNEL = "call_recording"
        private const val ID = 7103
        private const val IN_CALL_ACTIVITY = "com.zyke.message.presentation.phone.incall.InCallActivity"
        private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        private fun notification(context: Context): Notification {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Call recording", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shown while Zyke records a call with your microphone"
                    setShowBadge(false)
                }
            )
            val open = PendingIntent.getActivity(
                context, 0, Intent().setClassName(context, IN_CALL_ACTIVITY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), FLAGS
            )
            val stop = PendingIntent.getService(
                context, 1, Intent(context, CallRecordingService::class.java).setAction(ACTION_STOP), FLAGS
            )
            return NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_incall_mic_24)
                .setContentTitle(RecordingCopy.NOTIFICATION_TITLE)
                .setContentText(RecordingCopy.NOTIFICATION_TEXT)
                .setContentIntent(open)
                .addAction(R.drawable.ic_incall_end_24, RecordingCopy.STOP, stop)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .build()
        }
    }
}

/** Starts and stops [CallRecordingService] for the recorder. A refusal (Android 12 and later limit foreground starts from the background) is a plain false. */
class ServiceRecordingHost(context: Context) : RecordingHost {
    private val app: Context = context.applicationContext ?: context

    override fun start(): Boolean =
        runCatching { app.startForegroundService(Intent(app, CallRecordingService::class.java)) }.isSuccess

    override fun stop() {
        runCatching { app.stopService(Intent(app, CallRecordingService::class.java)) }
    }
}
