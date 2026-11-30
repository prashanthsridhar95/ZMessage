package com.zyke.message.presentation.places

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.zyke.message.domain.places.MapTileProvider
import com.zyke.message.domain.places.MapTiles
import com.zyke.message.domain.places.NoMapTileProvider
import com.zyke.message.domain.places.TileId
import kotlinx.coroutines.flow.StateFlow

/** Where a map page gets its pictures, provided by MainActivity so no composable reaches the data layer. A page asks for one only when it may show pictures. */
val LocalMapTiles = staticCompositionLocalOf<MapTileProvider> { NoMapTileProvider }

/**
 * The map pictures as the canvas draws them: the bytes the [MapTiles] source holds, decoded once into an [ImageBitmap] and kept for
 * the page. The source does the loading (disk, then the internet, only for the squares on screen); this only decodes what it holds,
 * so a square that is not there yet, or is broken, is simply not drawn and the page shows its blank grid in its place.
 * Opened when a map page opens and [close]d when it closes.
 */
internal class TileImageSource(private val tiles: MapTiles) {
    private val images = LruCache<TileId, ImageBitmap>(MEMORY_TILES)
    private val broken = HashSet<TileId>()

    /** Goes up each time a picture arrived, so the map redraws. */
    val version: StateFlow<Int> get() = tiles.version

    /** The picture of [tile] if it is held, else null. Answers from memory; a picture is decoded the first time it is asked for. */
    fun image(tile: TileId): ImageBitmap? {
        images.get(tile)?.let { return it }
        if (tile in broken) return null
        val bytes = tiles.picture(tile) ?: return null
        val decoded = decode(bytes)
        if (decoded == null) broken.add(tile) else images.put(tile, decoded)
        return decoded
    }

    /** Loads these squares (nearest the middle first, as given). */
    fun request(wanted: List<TileId>) = tiles.request(wanted)

    fun close() {
        images.evictAll()
        broken.clear()
        tiles.close()
    }

    private fun decode(bytes: ByteArray): ImageBitmap? = runCatching {
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }.getOrNull()

    private companion object {
        const val MEMORY_TILES = 96
    }
}
