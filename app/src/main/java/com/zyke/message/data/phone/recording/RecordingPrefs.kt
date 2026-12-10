package com.zyke.message.data.phone.recording

import android.content.Context
import android.content.SharedPreferences
import com.zyke.message.domain.phone.recording.AutoRecordMode
import com.zyke.message.domain.phone.recording.RecordingAccess
import com.zyke.message.domain.phone.recording.RecordingRetention
import com.zyke.message.domain.phone.recording.RecordingSettings
import com.zyke.message.domain.phone.recording.RecordingSettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The recording settings in one private preference file of their own: whether the person agreed to the explainer (and which version of it),
 * the automatic mode, the retention and the selected numbers (as the last nine digits only). Private to the app, not in any backup, deleted with
 * "Delete all my data". Read once, when first asked; every change is written at once.
 */
class RecordingPrefs(context: Context) : RecordingSettingsStore {
    private val app: Context = context.applicationContext ?: context
    private val prefs: SharedPreferences by lazy { app.getSharedPreferences(FILE, Context.MODE_PRIVATE) }
    private val state: MutableStateFlow<RecordingSettings> by lazy { MutableStateFlow(read()) }

    override val settings: StateFlow<RecordingSettings> get() = state

    override fun update(transform: (RecordingSettings) -> RecordingSettings) {
        val next = transform(state.value)
        state.value = next
        prefs.edit()
            .putBoolean(K_CONSENTED, next.consented).putInt(K_VERSION, next.consentVersion)
            .putString(K_MODE, next.autoMode.name).putString(K_RETENTION, next.retention.name)
            .putStringSet(K_SELECTED, next.selected).putBoolean(K_BOTH_SIDES, next.bothSides).apply()
    }

    private fun read(): RecordingSettings = runCatching {
        RecordingSettings(
            consented = prefs.getBoolean(K_CONSENTED, false),
            consentVersion = prefs.getInt(K_VERSION, 0),
            autoMode = enumOf(prefs.getString(K_MODE, null), AutoRecordMode.OFF),
            retention = enumOf(prefs.getString(K_RETENTION, null), RecordingRetention.NEVER),
            selected = prefs.getStringSet(K_SELECTED, emptySet()).orEmpty().toSet(),
            bothSides = prefs.getBoolean(K_BOTH_SIDES, true)
        )
    }.getOrDefault(RecordingSettings())

    private inline fun <reified E : Enum<E>> enumOf(name: String?, fallback: E): E =
        name?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: fallback

    private companion object {
        const val FILE = "zyke_call_recording"
        const val K_CONSENTED = "consented"
        const val K_VERSION = "consent_version"
        const val K_MODE = "auto_mode"
        const val K_RETENTION = "retention"
        const val K_SELECTED = "selected"
        const val K_BOTH_SIDES = "both_sides"
    }
}

/** Whether the microphone permission is granted right now. */
class MicrophoneAccess(context: Context) : RecordingAccess {
    private val app: Context = context.applicationContext ?: context

    override fun micGranted(): Boolean =
        app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
}
