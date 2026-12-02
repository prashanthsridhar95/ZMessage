package com.zyke.message.presentation.phone.incall

import com.zyke.message.domain.phone.recording.AppRecording
import com.zyke.message.domain.phone.recording.CallRecorder
import com.zyke.message.domain.phone.recording.DemoCallRecorder
import com.zyke.message.domain.phone.recording.InMemoryRecordingSettings
import com.zyke.message.domain.phone.recording.InMemoryRecordings
import com.zyke.message.domain.phone.recording.NoCallRecorder
import com.zyke.message.domain.phone.recording.NoRecordingAccess
import com.zyke.message.domain.phone.recording.NoRecordingSettingsStore
import com.zyke.message.domain.phone.recording.NoRecordingsRepository
import com.zyke.message.domain.phone.recording.RecordingAccess
import com.zyke.message.domain.phone.recording.RecordingCoordinator
import com.zyke.message.domain.phone.recording.RecordingSettingsStore

/** The recording ports the call screen uses, bundled so the view model takes one parameter. */
class RecordingParts(
    val coordinator: RecordingCoordinator,
    val recorder: CallRecorder,
    val settings: RecordingSettingsStore,
    val access: RecordingAccess
) {
    companion object {
        /** Nothing records: tests and previews. */
        fun none() = RecordingParts(
            RecordingCoordinator(NoCallRecorder, NoRecordingSettingsStore, NoRecordingAccess, NoRecordingsRepository, { false }) { 0L },
            NoCallRecorder, NoRecordingSettingsStore, NoRecordingAccess
        )

        /** The process's real parts (the call service records through the same ones). */
        fun real() = RecordingParts(AppRecording.coordinator, AppRecording.recorder, AppRecording.settings, AppRecording.access)

        /** "Test the call screen": a pretend recorder, settings that start unconsented, no microphone and no file. */
        fun demo(now: () -> Long): RecordingParts {
            val recordings = InMemoryRecordings()
            val recorder = DemoCallRecorder(recordings, now)
            val settings = InMemoryRecordingSettings()
            val access = RecordingAccess { true }
            return RecordingParts(RecordingCoordinator(recorder, settings, access, recordings, { false }, now), recorder, settings, access)
        }
    }
}
