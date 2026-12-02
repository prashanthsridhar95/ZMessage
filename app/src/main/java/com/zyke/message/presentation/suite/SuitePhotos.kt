package com.zyke.message.presentation.suite

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.zyke.message.domain.contacts.ContactPhotoSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Contact photos for the three suite apps. One in-memory cache of decoded, downscaled pictures (keyed by contact, thumbnail or full, and the
 * size they were decoded for) is shared by Phone, Contacts and Calendar, so scrolling a long list back and forth never decodes the same face
 * twice and a decoded picture is never bigger than the pebble it fills. Decoding runs off the main thread; until it is ready the avatar shows
 * the initials, and a picture that is already cached is there on the first frame.
 */

/** The arithmetic of downscaling, pure so it is tested without a bitmap. */
object SuitePhotoSampling {
    /** The largest power of two by which a [width] x [height] picture can shrink and still be at least [targetPx] on its shorter side. */
    fun sampleSize(width: Int, height: Int, targetPx: Int): Int {
        val shorter = minOf(width, height)
        if (targetPx <= 0 || shorter <= 0) return 1
        var sample = 1
        while (shorter / (sample * 2) >= targetPx) sample *= 2
        return sample
    }
}

private const val CACHE_BYTES = 12 * 1024 * 1024
private const val BYTES_PER_PIXEL = 4

private val photoCache = object : LruCache<String, ImageBitmap>(CACHE_BYTES) {
    override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * BYTES_PER_PIXEL
}

private fun cacheKey(id: Long, thumbnail: Boolean, px: Int) = "$id/$thumbnail/$px"

/**
 * The picture of a contact for an avatar of [size], or null while it loads, when there is none, or when [contactId] is not a contact. Read
 * from the cache at once when it is there; else decoded on a background thread, downscaled to the avatar's pixel size.
 */
@Composable
fun rememberSuitePhoto(source: ContactPhotoSource, contactId: Long?, hasPhoto: Boolean, size: Dp, thumbnail: Boolean = true): ImageBitmap? {
    val px = with(LocalDensity.current) { size.roundToPx() }
    val wanted = hasPhoto && contactId != null && contactId > 0
    val id = contactId ?: 0L
    val key = cacheKey(id, thumbnail, px)
    val cached = if (wanted) photoCache.get(key) else null
    val loaded by produceState<Pair<String, ImageBitmap?>>(key to cached, key, wanted) {
        value = key to (if (wanted) cached ?: load(source, id, thumbnail, px, key) else null)
    }
    return when {
        !wanted -> null
        loaded.first == key -> loaded.second
        else -> cached
    }
}

private suspend fun load(source: ContactPhotoSource, id: Long, thumbnail: Boolean, px: Int, key: String): ImageBitmap? {
    val bytes: ByteArray? = try {
        source.photo(id, thumbnail)
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }
    if (bytes == null) return null
    return withContext(Dispatchers.Default) {
        // A corrupt or enormous picture is no picture (the initials stay), never a crash.
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val options = BitmapFactory.Options().apply {
                inSampleSize = SuitePhotoSampling.sampleSize(bounds.outWidth, bounds.outHeight, px)
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.takeIf { it.width > 0 && it.height > 0 }
                ?.asImageBitmap()?.also { photoCache.put(key, it) }
        } catch (_: RuntimeException) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }
}
