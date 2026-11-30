package com.zyke.message.presentation.places

import androidx.compose.runtime.staticCompositionLocalOf

/** The spending places view model, provided by MainActivity so no composable reaches the container. */
val LocalPlaces = staticCompositionLocalOf<PlacesViewModel> { error("MainActivity provides the places view model") }
