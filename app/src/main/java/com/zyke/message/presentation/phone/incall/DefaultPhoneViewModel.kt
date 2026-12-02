package com.zyke.message.presentation.phone.incall

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.phone.incall.DefaultPhoneCopy
import com.zyke.message.domain.phone.incall.DialerRole
import com.zyke.message.domain.phone.incall.InCallRepository
import com.zyke.message.presentation.mvi.MviViewModel
import com.zyke.message.presentation.phone.incall.DefaultPhoneContract.Effect
import com.zyke.message.presentation.phone.incall.DefaultPhoneContract.Intent
import com.zyke.message.presentation.phone.incall.DefaultPhoneContract.State

/**
 * Knows whether Zyke Phone is the default phone app and asks the system to make it so, never by itself: the request goes out only on
 * [Intent.MakeDefault], which only the button sends. After the system answers, the real state is read again, never assumed. The test of the
 * call screen opens a made-up call and is refused while a real call lives.
 */
class DefaultPhoneViewModel(
    private val role: DialerRole,
    private val calls: InCallRepository,
    demo: Boolean
) : MviViewModel<State, Intent, Effect>(
    State(isDefault = role.isDefault(), available = role.isAvailable(), demo = demo, alertsOn = role.callAlertsAllowed())
) {
    override fun handleIntent(intent: Intent) {
        when (intent) {
            Intent.Refresh -> reduce {
                copy(isDefault = role.isDefault(), available = role.isAvailable(), alertsOn = role.callAlertsAllowed())
            }
            Intent.MakeDefault -> makeDefault()
            Intent.RequestAnswered -> reduce {
                val now = role.isDefault()
                copy(isDefault = now, notice = if (now) null else DefaultPhoneCopy.DECLINED)
            }
            Intent.NotNow -> reduce { copy(notice = DefaultPhoneCopy.DECLINED) }
            Intent.TestScreen -> testScreen()
            Intent.OpenAlertSettings -> emitEffect(Effect.OpenNotificationSettings)
        }
    }

    private fun makeDefault() {
        when {
            currentState().demo -> Unit
            !role.isAvailable() -> reduce { copy(notice = DefaultPhoneCopy.UNAVAILABLE) }
            else -> {
                reduce { copy(notice = null) }
                emitEffect(Effect.LaunchRequest)
            }
        }
    }

    private fun testScreen() {
        if (calls.snapshot.value.hasLive) {
            reduce { copy(notice = DefaultPhoneCopy.CALL_IN_PROGRESS) }
        } else {
            reduce { copy(notice = null) }
            emitEffect(Effect.LaunchDemoCall)
        }
    }

    class Factory(
        private val role: DialerRole,
        private val calls: InCallRepository,
        private val demo: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
            DefaultPhoneViewModel(role, calls, demo) as T
    }
}
