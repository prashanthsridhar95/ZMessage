package com.zyke.message.notifications

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import com.zyke.message.domain.contacts.AppContactPhotos
import com.zyke.message.domain.contacts.AppContacts
import java.util.concurrent.ConcurrentHashMap

/**
 * The contact's photo for a notification (an incoming or ongoing call, a missed call, a text), as a round picture, looked up by the number.
 * Kept in memory only for this run of the app, a few dozen at most, and never written anywhere: a notification is rebuilt on every change
 * of a call, so a photo is read from the phone's contacts once and reused. A number with no saved contact or no photo is remembered as
 * having none, so it is not looked up again on every change.
 */
internal object NotificationPhotos {
    private const val PHOTO_PX = 256
    private const val MAX_KEPT = 48
    private val kept = ConcurrentHashMap<String, Slot>()

    private class Slot(val photo: Bitmap?)

    /** Whether [number] was looked up already (with or without a photo). */
    fun known(number: String): Boolean = key(number)?.let { kept.containsKey(it) } ?: true

    /** The photo already read for [number]; null when there is none or it has not been read yet. */
    fun cached(number: String): Bitmap? = key(number)?.let { kept[it]?.photo }

    /** Reads the photo of the contact saved with [number] (once; later calls answer from memory). Call off the main thread. */
    suspend fun load(number: String): Bitmap? {
        val key = key(number) ?: return null
        kept[key]?.let { return it.photo }
        val photo = runCatching {
            val contact = AppContacts.findByNumbers(listOf(number))[number]?.takeIf { it.hasPhoto }
            contact?.let { decode(it.id) }
        }.getOrNull()
        if (kept.size >= MAX_KEPT) kept.clear()
        kept[key] = Slot(photo)
        return photo
    }

    /** The contact's photo by its id, round, for the missed-call notification that already knows the contact. */
    suspend fun ofContact(contactId: Long): Bitmap? = runCatching { decode(contactId) }.getOrNull()

    private fun key(number: String): String? = number.filter { it.isDigit() || it == '+' }.takeIf { it.isNotEmpty() }

    private suspend fun decode(contactId: Long): Bitmap? {
        val bytes = AppContactPhotos.photo(contactId, thumbnail = false)
            ?: AppContactPhotos.photo(contactId, thumbnail = true)
            ?: return null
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
