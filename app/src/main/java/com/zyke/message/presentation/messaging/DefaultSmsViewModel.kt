package com.zyke.message.presentation.messaging

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.messaging.DefaultAppCopy
import com.zyke.message.domain.messaging.MessagingSettingsRepository
import com.zyke.message.domain.messaging.SmsRole
import com.zyke.message.presentation.messaging.DefaultSmsContract.Effect
import com.zyke.message.presentation.messaging.DefaultSmsContract.Intent
import com.zyke.message.presentation.messaging.DefaultSmsContract.State
import com.zyke.message.presentation.mvi.MviViewModel
import kotlinx.coroutines.launch

/**
 * Knows whether Zyke is the default messaging app and asks the system to make it so, never by itself: the request goes out only on
 * [Intent.MakeDefault], which only the button sends. After the system answers, the real state is read again, never assumed.
 */
class DefaultSmsViewModel(
    private val role: SmsRole,
    private val settings: MessagingSettingsRepository,
    demo: Boolean
) : MviViewModel<State, Intent, Effect>(
    State(isDefault = role.isDefault(), available = role.isAvailable(), demo = demo, unopenedPictures = settings.settings.value.unopenedPictures, showTextOnLockScreen = settings.settings.value.showTextOnLockScreen)
) {
    init {
        viewModelScope.launch {
            settings.settings.collect { saved -> reduce { copy(unopenedPictures = saved.unopenedPictures, showTextOnLockScreen = saved.showTextOnLockScreen) } }
        }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            Intent.Refresh -> reduce { copy(isDefault = role.isDefault(), available = role.isAvailable()) }
            Intent.MakeDefault -> when {
                currentState().demo -> Unit
                !role.isAvailable() -> reduce { copy(notice = DefaultAppCopy.UNAVAILABLE) }
                else -> {
                    reduce { copy(notice = null) }
                    emitEffect(Effect.LaunchRequest)
                }
            }
            Intent.RequestAnswered -> reduce {
                val now = role.isDefault()
                copy(isDefault = now, notice = if (now) null else DefaultAppCopy.DECLINED)
            }
            Intent.NotNow -> reduce { copy(notice = DefaultAppCopy.DECLINED) }
            is Intent.SetShowTextOnLockScreen -> settings.setShowTextOnLockScreen(intent.show)
            Intent.ClearPictures -> settings.clearPictures()
        }
    }

    class Factory(private val role: SmsRole, private val settings: MessagingSettingsRepository, private val demo: Boolean) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = DefaultSmsViewModel(role, settings, demo) as T
    }
}
