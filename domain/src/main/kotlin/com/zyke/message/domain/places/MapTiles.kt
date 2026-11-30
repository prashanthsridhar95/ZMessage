package com.zyke.message.domain.places

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The map's pictures for the squares on screen, as the map page uses them. A picture is handed over as the bytes of the image (a
 * PNG), so the domain names no image class and the page decodes it for its own canvas. One source is opened when a map page opens
 * and closed when it closes; nothing is requested otherwise, and a page that was not allowed pictures (or the Demo) never opens one,
 * so it draws a blank grid. Implemented by the data layer, which keeps the disk copy and is the only code that asks the internet.
 */
interface MapTiles {
    /** Goes up each time a picture arrived, so the map redraws. */
    val version: StateFlow<Int>

    /** The bytes of the picture of [tile] if one is held in memory, else null. Never waits and never asks the network. */
    fun picture(tile: TileId): ByteArray?

    /** Loads these squares (nearest the middle first, as given); ones already held or in flight are skipped. */
    fun request(tiles: List<TileId>)

    /** The map page closed: stop loading and let go of what is held. */
    fun close()
}

/** Where a map page gets its [MapTiles]: one source per page, opened when the page opens. */
fun interface MapTileProvider {
    fun open(): MapTiles
}

/** A source with no pictures: the blank grid. What a preview, a test, or a process without a provider sees. */
object NoMapTiles : MapTiles {
    override val version: StateFlow<Int> = MutableStateFlow(0)
    override fun picture(tile: TileId): ByteArray? = null
    override fun request(tiles: List<TileId>) = Unit
    override fun close() = Unit
}

object NoMapTileProvider : MapTileProvider {
    override fun open(): MapTiles = NoMapTiles
}
