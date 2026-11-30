package com.zyke.message.presentation.markets

import androidx.compose.runtime.staticCompositionLocalOf

/** The price list's view model, provided by MainActivity so no composable reaches the container. */
val LocalMarketList = staticCompositionLocalOf<MarketListViewModel> { error("MainActivity provides the market list view model") }
