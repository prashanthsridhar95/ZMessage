package com.zyke.message.data.sms

import android.content.ContentResolver
import android.net.Uri
import com.zyke.message.domain.mms.MmsMessages
import com.zyke.message.domain.mms.MmsPart

/**
 * The pictures of one picture (MMS) message, read from the phone's MMS provider only when that message is open: at most
 * [MmsMessages.MAX_IMAGES], as the bytes of each image (the screen shrinks them while it decodes). No network is used.
 * A picture over [MAX_PART_BYTES] is left out. Call it off the main thread.
 */
object MmsImages {
    private val PART: Uri = Uri.parse("content://mms/part")
    const val MAX_PART_BYTES = 10 * 1024 * 1024

    fun load(resolver: ContentResolver, messageId: Long): List<ByteArray> {
        // The demo never reads the phone's providers.
        if (com.zyke.message.data.demo.DemoMode.active) return emptyList()
        val rowId = MmsMessages.rowIdOf(messageId) ?: return emptyList()
        return try {
            val parts = resolver.query(PART, arrayOf("_id", "ct"), "mid = ?", arrayOf(rowId.toString()), "_id ASC")?.use {
                val id = it.getColumnIndexOrThrow("_id")
                val type = it.getColumnIndexOrThrow("ct")
                buildList { while (it.moveToNext()) add(MmsPart(it.getLong(id), it.getString(type).orEmpty(), seq = it.position)) }
            }.orEmpty()
            MmsMessages.imagePartIds(parts).mapNotNull { read(resolver, it) }
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            emptyList()
        }
    }

    private fun read(resolver: ContentResolver, partId: Long): ByteArray? = try {
        resolver.openInputStream(Uri.parse("content://mms/part/$partId"))?.use { stream ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            var tooBig = false
            while (true) {
                val n = stream.read(buffer)
                if (n < 0) break
                total += n
                if (total > MAX_PART_BYTES) { tooBig = true; break }
                out.write(buffer, 0, n)
            }
            if (tooBig) null else out.toByteArray()
        }
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }
}
