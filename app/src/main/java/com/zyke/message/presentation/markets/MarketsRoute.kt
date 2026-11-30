package com.zyke.message.presentation.markets

import androidx.compose.runtime.staticCompositionLocalOf

/** The market watch settings view model, provided by MainActivity so no composable reaches the container. */
val LocalMarkets = staticCompositionLocalOf<MarketsViewModel> { error("MainActivity provides the markets view model") }
