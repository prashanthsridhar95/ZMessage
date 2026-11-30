package com.zyke.message.data.sms

import android.content.ContentResolver
import com.zyke.message.domain.mms.MmsPictureSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads the pictures and the structure of a picture message from the phone's MMS provider, off the main thread. */
class MmsPictureSourceImpl(private val resolver: ContentResolver) : MmsPictureSource {
    override suspend fun pictures(messageId: Long): List<ByteArray> = withContext(Dispatchers.IO) { MmsImages.load(resolver, messageId) }

    override suspend fun structureDump(messageId: Long): String? = withContext(Dispatchers.IO) { MmsDataSource(resolver).structureDump(messageId) }
}
