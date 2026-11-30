package com.zyke.message.data.maps

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.zyke.message.domain.places.MapTiles
import com.zyke.message.domain.places.TileId
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * The map's pictures for the squares on screen. Made when the map page opens and closed when it closes; nothing is requested
 * otherwise. [picture] answers at once from memory with the picture's bytes (or null while a square loads; the page decodes them);
 * [request] asks for the visible squares only,
 * from disk if stored, else from [TileFetcher], two at a time, and bumps [version] when something arrived so the map redraws.
 * With [offline] (Demo mode, or the person having no network) nothing is fetched and the disk is only read.
 */
internal class TileSource(cacheDir: File, private val offline: Boolean, private val fetcher: TileFetcher = TileFetcher()) : MapTiles {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val disk = TileCache(cacheDir)
    private val gate = Semaphore(MAX_CONCURRENT)
    private val pending = ConcurrentHashMap.newKeySet<TileId>()
    private val failedAt = ConcurrentHashMap<TileId, Long>()
    private val memory = object : LruCache<TileId, ByteArray>(MEMORY_TILES) {}
    private val counter = MutableStateFlow(0)
    override val version: StateFlow<Int> = counter.asStateFlow()

    override fun picture(tile: TileId): ByteArray? = memory.get(tile)

    /** Loads these squares (nearest the middle first, as given); ones already held or in flight are skipped. */
    override fun request(tiles: List<TileId>) {
        for (t in tiles.take(MAX_VISIBLE)) {
            if (memory.get(t) != null || !pending.add(t)) continue
            if (System.currentTimeMillis() - (failedAt[t] ?: 0L) < RETRY_MS) { pending.remove(t); continue }
            scope.launch {
                try {
                    gate.withPermit {
                        var bytes = disk.read(t)
                        if (bytes == null && !offline) {
                            bytes = fetcher.fetch(t)?.also { disk.write(t, it) }
                        }
                        if (bytes == null) bytes = disk.read(t, allowStale = true)
                        val picture = bytes?.takeIf { isPicture(it) }
                        if (picture != null) { memory.put(t, picture); counter.value += 1 }
                        else failedAt[t] = System.currentTimeMillis()
                    }
                } finally {
                    pending.remove(t)
                }
            }
        }
    }

    /** Whether these bytes are a picture of a sensible size, so a broken or huge one cannot take the page's memory. */
    private fun isPicture(bytes: ByteArray): Boolean = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth !in 1..512 || bounds.outHeight !in 1..512) return false
        val opts = BitmapFactory.Options().apply { inSampleSize = 1; inPreferredConfig = Bitmap.Config.RGB_565 }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.also { it.recycle() } != null
    }.getOrDefault(false)

    override fun close() { scope.cancel(); memory.evictAll() }

    private companion object {
        const val MAX_CONCURRENT = 2
        const val MAX_VISIBLE = 40
        const val MEMORY_TILES = 96
        const val RETRY_MS = 30_000L
    }
}
