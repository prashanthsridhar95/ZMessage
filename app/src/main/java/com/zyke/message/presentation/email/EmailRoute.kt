package com.zyke.message.presentation.email

import androidx.compose.runtime.staticCompositionLocalOf

/** The email view model, provided by MainActivity so no composable reaches the container. */
val LocalEmail = staticCompositionLocalOf<EmailViewModel> { error("MainActivity provides the email view model") }
