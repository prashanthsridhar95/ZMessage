package com.zyke.message.domain.phone.recording

/** The words of call recording, in one place so the explainer, the settings page, the policy tests and the docs agree. */
object RecordingCopy {
    const val UNKNOWN = "Unknown"
    const val TITLE = "Call recording"
    const val TITLE_SCREEN = "Recordings"
    const val BOTH_SIDES_TITLE = "Record both sides (uses the speaker)"
    const val BOTH_SIDES_HINT = "When recording starts, the call moves to the speaker so the other person is recorded too. " +
        "Most phones keep their voice from apps on the earpiece."
    const val RECORD = "Record"
    const val STOP = "Stop"
    const val RECORDING = "Recording"
    const val BANNER_DESCRIPTION = "Recording this call"

    /** Bumped when the words of [EXPLAINER] or [LAW] change in a way that needs a new yes. */
    const val CONSENT_VERSION = 1

    const val EXPLAINER_TITLE = "Record this call?"
    const val EXPLAINER = "Recording uses your microphone, so the other person is only heard on speaker. " +
        "Laws vary: tell them you're recording."
    const val PRIVACY = "Recordings stay on this phone and are not uploaded."
    const val AGREE = "Allow recording"
    const val NOT_NOW = "Not now"

    const val PERMISSION_TITLE = "Allow microphone"
    const val PERMISSION_BODY = "Only used when you record a call."

    const val EMERGENCY_NOTE = "Emergency calls are never recorded."
    const val NOTIFICATION_TITLE = "Recording call"
    const val NOTIFICATION_TEXT = "Using the microphone"
    const val ANNOUNCE_STARTED = "Recording started"
    const val ANNOUNCE_STOPPED = "Recording saved"
    const val SAVED_SNACK = "Recording saved"
    const val DELETED_SNACK = "Recording deleted"
    const val UNDO = "Undo"
    const val EMPTY_TITLE = "No recordings yet"
    const val EMPTY_BODY = "Tap Record during a call."
    const val DEMO_NOTE = "Demo recording"
    const val CONTROL_ON_HINT = "Stop recording"
    const val CONTROL_OFF_HINT = "Record this call"
    const val ALWAYS_RECORD = "Always record"
    const val SETTINGS_ENTRY = "Call recording settings"
    const val SETTINGS_SUMMARY = "Record, keep, delete"
    const val DELETE_ALL = "Delete all recordings"
}
