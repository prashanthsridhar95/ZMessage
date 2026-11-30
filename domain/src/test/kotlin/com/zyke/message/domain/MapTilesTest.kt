package com.zyke.message.domain

import com.zyke.message.domain.places.MapTileProvider
import com.zyke.message.domain.places.NoMapTileProvider
import com.zyke.message.domain.places.NoMapTiles
import com.zyke.message.domain.places.TileId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** A map page without pictures draws a blank grid: the null source gives none, asks for none, and closes quietly. */
class MapTilesTest {
    @Test fun theNullSourceHasNoPicturesAndAsksForNone() {
        val tiles = NoMapTiles
        tiles.request(listOf(TileId(16, 1, 2)))
        assertNull(tiles.picture(TileId(16, 1, 2)))
        assertEquals(0, tiles.version.value)
        tiles.close()
        assertEquals("closing changes nothing", 0, tiles.version.value)
    }

    @Test fun theNullProviderOpensTheNullSource() {
        val provider: MapTileProvider = NoMapTileProvider
        assertSame(NoMapTiles, provider.open())
    }
}
