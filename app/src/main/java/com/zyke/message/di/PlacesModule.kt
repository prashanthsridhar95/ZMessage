package com.zyke.message.di

import android.content.Context

/** Where purchases were made, and the map pictures behind the map page. */
interface PlacesParts {
    /** Where purchases were made, and the choices about it (prefs `spend_places` and `spend_places_settings`; only in memory in the demo, seeded with made-up places). */
    val spendPlaces: com.zyke.message.domain.places.SpendPlaceRepository
    /** Opens the map pictures source of one map page (the disk copy and the one host that serves them); used only while a map page is open. */
    val mapTiles: com.zyke.message.domain.places.MapTileProvider
}

internal class PlacesModule(private val context: Context, private val demo: Boolean) : PlacesParts {
    override val spendPlaces: com.zyke.message.domain.places.SpendPlaceRepository by lazy { if (demo) com.zyke.message.domain.places.SpendPlaceStore() else com.zyke.message.data.repository.SpendPlaceRepositoryImpl(context) }
    override val mapTiles: com.zyke.message.domain.places.MapTileProvider by lazy { com.zyke.message.data.maps.MapTileProviderImpl(context) }
}
