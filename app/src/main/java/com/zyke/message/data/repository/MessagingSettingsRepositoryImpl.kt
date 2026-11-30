package com.zyke.message.data.repository

import android.content.Context
import com.zyke.message.domain.messaging.MessagingSettings
import com.zyke.message.domain.messaging.MessagingSettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The default-messaging-app choices, in private preferences `messaging_settings` (not in backups). */
class MessagingSettingsRepositoryImpl(context: Context) : MessagingSettingsRepository {
    private val prefs = context.applicationContext.getSharedPreferences("messaging_settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(MessagingSettings(prefs.getBoolean(LOCK_TEXT, false), prefs.getInt(PICTURES, 0)))
    override val settings: StateFlow<MessagingSettings> = state.asStateFlow()

    override fun setShowTextOnLockScreen(show: Boolean) {
        prefs.edit().putBoolean(LOCK_TEXT, show).apply()
        state.value = state.value.copy(showTextOnLockScreen = show)
    }

    @Synchronized
    override fun notePictureReceived() {
        val next = state.value.unopenedPictures + 1
        prefs.edit().putInt(PICTURES, next).apply()
        state.value = state.value.copy(unopenedPictures = next)
    }

    override fun clearPictures() {
        prefs.edit().putInt(PICTURES, 0).apply()
        state.value = state.value.copy(unopenedPictures = 0)
    }

    private companion object {
        const val LOCK_TEXT = "lock_text"
        const val PICTURES = "pictures"
    }
}
