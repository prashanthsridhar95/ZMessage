package com.zyke.message.presentation.phone.recording

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.phone.recording.AutoRecordMode
import com.zyke.message.domain.phone.recording.RecordingAccess
import com.zyke.message.domain.phone.recording.RecordingCoordinator
import com.zyke.message.domain.phone.recording.RecordingCopy
import com.zyke.message.domain.phone.recording.RecordingRules
import com.zyke.message.domain.phone.recording.RecordingSettingsStore
import com.zyke.message.domain.phone.recording.RecordingsRepository
import com.zyke.message.presentation.mvi.MviViewModel
import com.zyke.message.presentation.phone.recording.RecordingSettingsContract.Intent
import com.zyke.message.presentation.phone.recording.RecordingSettingsContract.State
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The Call recording settings page's model. The automatic modes stay off until the person has accepted the notes ([Intent.Agree]); changing
 * the retention sweeps at once; Delete all asks first. Nothing here starts a recording.
 */
class RecordingSettingsViewModel(
    private val settings: RecordingSettingsStore,
    private val recordings: RecordingsRepository,
    private val access: RecordingAccess,
    private val coordinator: RecordingCoordinator,
    demo: Boolean
) : MviViewModel<State, Intent, Unit>(State(demo = demo, micGranted = access.micGranted())) {
    init {
        viewModelScope.launch { settings.settings.collect { value -> reduce { copy(settings = value) } } }
        viewModelScope.launch {
            recordings.observe().collect { all -> reduce { copy(count = all.size, bytes = RecordingRules.totalBytes(all)) } }
        }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            Intent.Agree -> settings.update { it.copy(consented = true, consentVersion = RecordingCopy.CONSENT_VERSION) }
            Intent.Withdraw -> settings.update { it.copy(consented = false, consentVersion = 0, autoMode = AutoRecordMode.OFF) }
            is Intent.SetAuto -> if (currentState().consented || intent.mode == AutoRecordMode.OFF) {
                settings.update { it.copy(autoMode = intent.mode) }
            }
            is Intent.SetRetention -> {
                settings.update { it.copy(retention = intent.retention) }
                viewModelScope.launch { coordinator.sweep() }
            }
            is Intent.RemoveSelected -> settings.update { it.copy(selected = it.selected - intent.key) }
            is Intent.SetBothSides -> settings.update { it.copy(bothSides = intent.on) }
            Intent.AskDeleteAll -> reduce { copy(confirmDeleteAll = true) }
            Intent.CancelDeleteAll -> reduce { copy(confirmDeleteAll = false) }
            Intent.ConfirmDeleteAll -> deleteAll()
            is Intent.MicrophoneAnswered, Intent.Refresh -> reduce { copy(micGranted = access.micGranted()) }
        }
    }

    private fun deleteAll() {
        reduce { copy(confirmDeleteAll = false) }
        viewModelScope.launch { recordings.delete(recordings.observe().first().map { it.id }) }
    }

    class Factory(
        private val settings: RecordingSettingsStore,
        private val recordings: RecordingsRepository,
        private val access: RecordingAccess,
        private val coordinator: RecordingCoordinator,
        private val demo: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
            RecordingSettingsViewModel(settings, recordings, access, coordinator, demo) as T
    }
}
