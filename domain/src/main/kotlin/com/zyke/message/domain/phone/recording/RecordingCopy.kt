package com.zyke.message.domain.phone.recording

/** The words of call recording, in one place so the explainer, the settings page, the policy tests and the docs agree. */
object RecordingCopy {
    const val UNKNOWN = "Unknown"
    const val TITLE = "Call recording"
    const val TITLE_SCREEN = "Recordings"
    const val RECORD = "Record"
    const val STOP = "Stop"
    const val RECORDING = "Recording"

    /** Bumped when the words of [EXPLAINER] or [LAW] change in a way that needs a new yes. */
    const val CONSENT_VERSION = 1

    const val EXPLAINER_TITLE = "Before you record a call"
    const val EXPLAINER = "Recording uses your microphone. To capture the other person, turn on the speaker."
    const val LIMITS = "Android does not let apps hear the other end of a call directly, so on most phones a recording holds your voice, " +
        "and the other person only as loudly as the speaker lets them into your microphone. Some phones can do better; the " +
        "recording says \"Both sides\" or \"Your side\" so you always know."
    const val LAW = "Recording laws vary by country and state. In many places you must tell the other person, or get their " +
        "agreement. You are responsible for recording lawfully. Zyke never records emergency calls."
    const val PRIVACY = "Recordings stay on this phone, in Zyke's private storage. They are not uploaded, not backed up, and are deleted " +
        "with \"Delete all my data\"."
    const val AGREE = "I understand, allow recording"
    const val NOT_NOW = "Not now"

    const val PERMISSION_TITLE = "Allow the microphone"
    const val PERMISSION_BODY = "Zyke asks for the microphone only to record a call you chose to record. It is not used at any other time."

    const val EMERGENCY_NOTE = "Emergency calls are never recorded."
    const val NOTIFICATION_TITLE = "Recording a call"
    const val NOTIFICATION_TEXT = "Zyke is recording with your microphone."
    const val ANNOUNCE_STARTED = "Recording started"
    const val ANNOUNCE_STOPPED = "Recording saved"
    const val SAVED_SNACK = "Recording saved"
    const val DELETED_SNACK = "Recording deleted"
    const val UNDO = "Undo"
    const val EMPTY_TITLE = "No recordings yet"
    const val EMPTY_BODY = "Tap Record during a call, or turn on automatic recording in Call recording settings."
    const val DEMO_NOTE = "Demo recording: made up, no microphone used."
    const val CONTROL_ON_HINT = "Recording. Tap to stop."
    const val CONTROL_OFF_HINT = "Record this call with your microphone"
    const val ALWAYS_RECORD = "Always record this number"
    const val SETTINGS_ENTRY = "Call recording settings"
    const val SETTINGS_SUMMARY = "Record calls, where they are kept, how long"
    const val DELETE_ALL = "Delete all recordings"
}
