package com.zyke.message.domain.messaging

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Choices about the messages Zyke shows as the default app. Everything is off until the person turns it on. */
data class MessagingSettings(
    /** Show the text of a new message on the lock screen. Off: the lock screen says only that a message arrived. */
    val showTextOnLockScreen: Boolean = false,
    /** Texts that could not be opened (picture or group messages) seen so far, for the warning on the default-app page. */
    val unopenedPictures: Int = 0
)

interface MessagingSettingsRepository {
    val settings: StateFlow<MessagingSettings>
    fun setShowTextOnLockScreen(show: Boolean)
    fun notePictureReceived()
    fun clearPictures()
}

class InMemoryMessagingSettings : MessagingSettingsRepository {
    private val state = MutableStateFlow(MessagingSettings())
    override val settings: StateFlow<MessagingSettings> = state
    override fun setShowTextOnLockScreen(show: Boolean) { state.value = state.value.copy(showTextOnLockScreen = show) }
    override fun notePictureReceived() { state.value = state.value.copy(unopenedPictures = state.value.unopenedPictures + 1) }
    override fun clearPictures() { state.value = state.value.copy(unopenedPictures = 0) }
}
