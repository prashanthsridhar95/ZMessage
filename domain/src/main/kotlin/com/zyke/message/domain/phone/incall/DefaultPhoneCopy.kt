package com.zyke.message.domain.phone.incall

/** The words of the "Default phone app" page and of the call notifications, in one place so the page, the tests and the docs say the same thing. */
object DefaultPhoneCopy {
    const val TITLE = "Default phone app"
    const val SUMMARY_IS = "Zyke Phone handles your calls"
    const val SUMMARY_NOT = "Another app handles your calls"
    const val STATUS_IS = "Zyke Phone is your phone app"
    const val STATUS_NOT = "Zyke Phone is not your phone app"
    const val WHAT_CHANGES = "Zyke Phone shows incoming, dialling and ongoing calls. Emergency calls always work."
    const val WHAT_YOU_LOSE = "You give up call screening, Hold for me, visual voicemail and spam protection from your other phone app. " +
        "Recording is simpler here."
    const val MAKE = "Make Zyke Phone my default"
    const val NOT_NOW = "Not now"
    const val TEST = "Test the call screen"
    const val TEST_HINT = "A made-up incoming call. Nothing is dialled."
    const val SWITCH_BACK_TITLE = "Switch back"
    const val SWITCH_BACK = "Android Settings, Apps, Default apps, Phone app."
    const val DECLINED = "No change. Your other phone app is still in charge."
    const val UNAVAILABLE = "This phone has no choice of phone app."
    const val DEMO_LABEL = "Demo call"
    const val EMERGENCY = "Emergency calls always work."
    const val MENU_ENTRY = "Default phone app"
    const val BEFORE = "Before you choose"
    const val LOSE_TITLE = "What you give up"
    const val CHANGED_TITLE = "What changed"
    const val IS_BODY = "Zyke Phone shows your calls. Emergency calls always work."
    const val ALERTS_OFF_TITLE = "Call alerts are off"
    const val ALERTS_OFF_BODY = "Incoming calls need notifications. Allow them so you do not miss a call."
    const val ALERTS_BUTTON = "Notification settings"
    const val CALL_IN_PROGRESS = "You are on a call. Try again after it ends."
    const val HUB_SUMMARY = "Zyke Phone or your current app"
}

/** What a call notification says. Pure, so the thin notifier only posts it. */
data class CallNotificationText(
    val title: String,
    val text: String,
    val answerLabel: String,
    val declineLabel: String,
    val hangUpLabel: String
)

object InCallNotificationText {
    private const val ANSWER = "Answer"
    private const val DECLINE = "Decline"
    private const val HANG_UP = "Hang up"
    private const val MUTE = "Mute"
    private const val UNMUTE = "Unmute"
    private const val SPEAKER = "Speaker"
    private const val SPEAKER_OFF = "Speaker off"

    /** The ongoing call's microphone button: what a tap does. */
    fun muteLabel(muted: Boolean): String = if (muted) UNMUTE else MUTE

    /** The ongoing call's speaker button: what a tap does. */
    fun speakerLabel(onSpeaker: Boolean): String = if (onSpeaker) SPEAKER_OFF else SPEAKER

    /** The notification for the call in front: who, and what is going on (no timer: the notification shows its own chronometer). */
    fun forCall(call: CallInfo, waiting: Boolean): CallNotificationText {
        val text = when (call.state) {
            CallState.Ringing -> if (waiting) CallText.WAITING else CallText.INCOMING
            CallState.Dialing -> CallText.DIALING
            CallState.Holding -> CallText.HOLDING
            CallState.Disconnecting -> CallText.ENDING
            CallState.Active -> if (call.isConference) CallText.CONFERENCE else CallText.ONGOING
            is CallState.Disconnected -> CallText.ENDED
        }
        return CallNotificationText(CallText.title(call), text, ANSWER, DECLINE, HANG_UP)
    }
}
