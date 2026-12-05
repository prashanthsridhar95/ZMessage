package com.zyke.message.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.net.Uri
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.zyke.message.R
import com.zyke.message.domain.contacts.AppContactPhotos
import com.zyke.message.domain.contacts.AppContacts
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.phone.CallLogRepository
import com.zyke.message.domain.phone.MissedCallAlerts
import com.zyke.message.domain.phone.MissedCallText

/**
 * Zyke Phone's own missed-call notification, posted when Android hands it over to the default phone app (see [MissedCallReceiver]): the
 * caller's name and contact photo, the time, and Call back and Message for one caller; a count and the first names for several. What it shows
 * is read from the call log (the missed calls not yet seen in History), never taken from the broadcast, so a broadcast from anything else
 * can at most show what is already there. Opening History clears it, and the phone's own count with it.
 */
internal object MissedCallNotifier {
    private const val CHANNEL = "missed_calls"
    private const val ID = 7103
    private const val REQ_OPEN = 21
    private const val REQ_CALL = 22
    private const val REQ_TEXT = 23
    private const val PHOTO_PX = 256
    private const val PHONE_ACTIVITY = "com.zyke.message.presentation.phone.PhoneActivity"
    const val EXTRA_OPEN_HISTORY = "com.zyke.message.phone.OPEN_HISTORY"
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    /** Shows the missed calls not seen yet, or removes the notification when there are none. */
    suspend fun refresh(context: Context, callLog: CallLogRepository) {
        val app = context.applicationContext ?: context
        val calls = callLog.unseenMissed()
        if (calls.isEmpty()) {
            cancel(app)
            return
        }
        val numbers = calls.map { it.number }.filter { it.isNotBlank() }.distinct()
        val people: Map<String, ContactSummary> = runCatching { AppContacts.findByNumbers(numbers) }.getOrDefault(emptyMap())
        val copy = MissedCallText.of(calls) { people[it]?.displayName } ?: return
        val person = copy.number?.let { people[it] }
        val photo = person?.takeIf { it.hasPhoto }?.let { photoOf(it.id) }
        channel(app)
        val builder = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_phone_call_24)
            .setContentTitle(copy.title)
            .setContentText(copy.text)
            .setWhen(calls.first().dateMillis)
            .setShowWhen(true)
            .setNumber(calls.size)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setAutoCancel(true)
            .setContentIntent(history(app))
        if (photo != null) builder.setLargeIcon(photo)
        copy.number?.let { number ->
            builder.addAction(R.drawable.ic_phone_call_24, "Call back", callBack(app, number))
            val text = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            builder.addAction(0, "Message", PendingIntent.getActivity(app, REQ_TEXT, text, FLAGS))
        }
        try {
            NotificationManagerCompat.from(app).notify(ID, builder.build())
        } catch (ignored: SecurityException) {
            // Notifications are off for the app: the missed call is still in History, with its badge.
        }
    }

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID)
    }

    /** The port the call log uses once History has been seen: this notification, and the phone's own missed-call count. */
    class Alerts(context: Context) : MissedCallAlerts {
        private val app = context.applicationContext ?: context

        override fun clear() {
            cancel(app)
            try {
                (app.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager)?.cancelMissedCallsNotification()
            } catch (ignored: SecurityException) {
                // Not the default phone app: the phone shows and clears its own notification.
            }
        }
    }

    private fun channel(app: Context) {
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Missed calls", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A call you did not answer, with Call back and Message"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
            }
        )
    }

    private fun history(app: Context): PendingIntent {
        val intent = Intent().setClassName(app, PHONE_ACTIVITY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_OPEN_HISTORY, true)
        return PendingIntent.getActivity(app, REQ_OPEN, intent, FLAGS)
    }

    /** Calls straight back when Zyke may place calls; otherwise the number waits on the phone's dial pad. */
    private fun callBack(app: Context, number: String): PendingIntent {
        val canCall = ContextCompat.checkSelfPermission(app, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val intent = Intent(if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(app, REQ_CALL, intent, FLAGS)
    }

    /** The contact's photo as a round picture for the notification, or null when it cannot be read. */
    private suspend fun photoOf(contactId: Long): Bitmap? {
        val bytes = runCatching {
            AppContactPhotos.photo(contactId, thumbnail = false) ?: AppContactPhotos.photo(contactId, thumbnail = true)
        }.getOrNull() ?: return null
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        var sample = 1
        while (minOf(options.outWidth, options.outHeight) / (sample * 2) >= PHOTO_PX) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        return round(decoded)
    }

    private fun round(source: Bitmap): Bitmap {
        val size = minOf(source.width, source.height)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(source, (size - source.width) / 2f, (size - source.height) / 2f, paint)
        return out
    }
}
