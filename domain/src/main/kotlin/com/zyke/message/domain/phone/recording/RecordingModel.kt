package com.zyke.message.domain.phone.recording

/**
 * What a recording could capture, decided by the phone and not by Zyke (docs/SUITE.md, "Call recording"). Android keeps the other person's voice
 * away from apps, so the usual answer is [YOUR_SIDE]: the microphone hears you, and the other person only as far as the speaker lets their voice
 * reach it. [BOTH_SIDES] is used only when the phone itself allowed the call source without any special permission.
 */
enum class RecordingSource(val label: String, val detail: String) {
    BOTH_SIDES("Both sides", "Whole call"),
    YOUR_SIDE("Your side", "Your microphone")
}

/** Which calls are recorded without a tap. Nothing is ever recorded before the person has agreed to the explanation ([RecordingSettings.consented]). */
enum class AutoRecordMode(val label: String, val hint: String) {
    OFF("Off", "Only when you tap Record"),
    UNKNOWN_NUMBERS("Unknown numbers", "Numbers not in your contacts"),
    EVERYONE("Everyone", "Every call"),
    SELECTED("Only selected numbers", "The numbers you chose")
}

/** How long recordings are kept before Zyke deletes them. [days] is null for "keep until I delete them". */
enum class RecordingRetention(val label: String, val days: Int?) {
    NEVER("Keep until I delete", null),
    DAYS_7("7 days", 7),
    DAYS_30("30 days", 30),
    DAYS_90("90 days", 90)
}

/**
 * The settings of call recording. [consented] is the one-time agreement to the explainer, stored with the version of the words it saw
 * ([consentVersion]), so a change of the legal text asks again. [selected] holds numbers in the form [RecordingRules.key] makes.
 */
data class RecordingSettings(
    val consented: Boolean = false,
    val consentVersion: Int = 0,
    val autoMode: AutoRecordMode = AutoRecordMode.OFF,
    val retention: RecordingRetention = RecordingRetention.NEVER,
    val selected: Set<String> = emptySet(),
    /**
     * Put the call on the speaker when a recording starts, so the microphone hears the other person too ("Both sides"). Android keeps the
     * call's own audio from apps on most phones, so this is the only way to record both voices; on by default.
     */
    val bothSides: Boolean = true
)

/** One saved recording. Times are epoch milliseconds, [durationMs] and [sizeBytes] are read from the file when it is closed. */
data class CallRecording(
    val id: String,
    /** The other party's number as the call showed it; blank for a withheld number. */
    val number: String,
    /** The name the call showed (a contact's), if any. */
    val name: String?,
    val startedAt: Long,
    val durationMs: Long,
    val sizeBytes: Long,
    val source: RecordingSource,
    /** The person's own title; blank means "use the name or the number". */
    val title: String = "",
    val note: String = ""
) {
    init {
        require(durationMs >= 0) { "duration" }
        require(sizeBytes >= 0) { "size" }
    }

    /** What the list shows: the title, else the name, else the number, else "Unknown". */
    val displayTitle: String
        get() = title.trim().takeIf { it.isNotEmpty() } ?: name?.trim()?.takeIf { it.isNotEmpty() }
            ?: number.trim().takeIf { it.isNotEmpty() } ?: RecordingCopy.UNKNOWN
}

/** What is going on with the recorder. */
sealed interface RecorderStatus {
    data object Idle : RecorderStatus

    /** The foreground service is starting; the microphone is not open yet. */
    data class Starting(val callId: String) : RecorderStatus

    /** Capturing. [source] is the one that actually worked. */
    data class Recording(val callId: String, val startedAt: Long, val source: RecordingSource) : RecorderStatus

    /** Could not start or stopped early. [reason] is one of [RecordFailure]. */
    data class Failed(val callId: String, val reason: RecordFailure) : RecorderStatus
}

enum class RecordFailure(val message: String) {
    NO_PERMISSION("Zyke needs the microphone to record."),
    NO_CONSENT("Allow recording first."),
    EMERGENCY("Emergency calls are never recorded."),
    MIC_BUSY("The microphone is busy."),
    SERVICE_REFUSED("Android refused. Try again from the call screen."),
    STORAGE("There is no room to save the recording."),
    UNKNOWN("The recording could not be started.")
}

/** What the call is, as far as recording needs it. */
data class RecordRequest(val callId: String, val number: String, val name: String?, val startedAt: Long)
