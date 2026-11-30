package com.zyke.message.presentation.common

import android.graphics.Bitmap
import androidx.compose.runtime.staticCompositionLocalOf
import com.zyke.message.domain.repository.SenderPictures

/** The store of sender pictures (bitmaps are what this layer draws), provided once at the top of the app; null in previews and tests. */
val LocalImageStore = staticCompositionLocalOf<SenderPictures<Bitmap>?> { null }
