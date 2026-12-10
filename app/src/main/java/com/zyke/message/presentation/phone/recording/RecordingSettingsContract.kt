package com.zyke.message.presentation.phone.recording

import com.zyke.message.domain.phone.recording.AutoRecordMode
import com.zyke.message.domain.phone.recording.RecordingRetention
import com.zyke.message.domain.phone.recording.RecordingRules
import com.zyke.message.domain.phone.recording.RecordingSettings

/** The Call recording settings page: the one-time notes, the automatic mode, how long recordings are kept, the numbers chosen, and Delete all. */
object RecordingSettingsContract {
    data class State(
        val settings: RecordingSettings = RecordingSettings(),
        val count: Int = 0,
        val bytes: Long = 0L,
        val micGranted: Boolean = false,
        val confirmDeleteAll: Boolean = false,
        val demo: Boolean = false
    ) {
        val consented: Boolean get() = RecordingRules.consentGiven(settings)
    }

    sealed interface Intent {
        data object Agree : Intent
        data object Withdraw : Intent
        data class SetAuto(val mode: AutoRecordMode) : Intent
        data class SetRetention(val retention: RecordingRetention) : Intent
        data class SetBothSides(val on: Boolean) : Intent
        data class RemoveSelected(val key: String) : Intent
        data object AskDeleteAll : Intent
        data object CancelDeleteAll : Intent
        data object ConfirmDeleteAll : Intent
        data class MicrophoneAnswered(val granted: Boolean) : Intent
        data object Refresh : Intent
    }
}
