package com.zyke.message.domain.mms

/**
 * The pictures of a picture (MMS) message, read from the phone's MMS provider only when that message is open. They cross as plain
 * bytes of the image; the screen decodes them ([MmsMessages.maxSide] and [MmsMessages.sampleSize] say how far to shrink), so
 * `:domain` and the view models name no image class.
 */
interface MmsPictureSource {
    /** The bytes of each picture of the message (at most [MmsMessages.MAX_IMAGES]); empty when there is none, it cannot be read, or in Demo mode. */
    suspend fun pictures(messageId: Long): List<ByteArray>

    /** A text describing the parts of the message (types, sizes, no picture bytes) for the developer share; null when it cannot be read. */
    suspend fun structureDump(messageId: Long): String?
}

/** No pictures (previews, tests). */
object NoMmsPictureSource : MmsPictureSource {
    override suspend fun pictures(messageId: Long): List<ByteArray> = emptyList()
    override suspend fun structureDump(messageId: Long): String? = null
}
