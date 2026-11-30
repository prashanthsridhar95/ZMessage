package com.zyke.message.data.maps

import com.zyke.message.domain.places.MapTileProvider
import com.zyke.message.domain.places.MapTiles
import java.io.File

/** Opens a [TileSource] for one map page, keeping its pictures in the app's cache folder. Built by the container; used only by the map pages. */
class MapTileProviderImpl(private val cacheDir: File) : MapTileProvider {
    override fun open(): MapTiles = TileSource(cacheDir, offline = false)
}
