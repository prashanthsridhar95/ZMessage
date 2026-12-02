package com.zyke.message.domain.phone.incall

/** The words of the "Default phone app" page and of the call notifications, in one place so the page, the tests and the docs say the same thing. */
object DefaultPhoneCopy {
    const val TITLE = "Default phone app"
    const val SUMMARY_IS = "Zyke Phone shows your calls"
    const val SUMMARY_NOT = "Another app shows your calls"
    const val STATUS_IS = "Zyke Phone is your default phone app"
    const val STATUS_NOT = "Zyke Phone is not your default phone app"
    const val WHAT_CHANGES =
        "Zyke Phone will show the incoming call, dialling and ongoing call screens, and the notifications for calls. " +
            "You can switch back any time in Android settings, Apps, Default apps, Phone app. Emergency calls always work."
    const val WHAT_YOU_LOSE =
        "Features that belong to the other phone app stop while Zyke Phone is the default: call screening, Call Assist and Hold for me, " +
            "visual voicemail, spam protection, call recording and the Wi-Fi calling screens that live in Google Phone."
    const val MAKE = "Make Zyke Phone my default"
    const val NOT_NOW = "Not now"
    const val TEST = "Test the call screen"
    const val TEST_HINT = "Shows a made-up incoming call. Nothing is dialled and nothing leaves your phone."
    const val SWITCH_BACK_TITLE = "How to switch back"
    const val SWITCH_BACK = "Open Android Settings, then Apps, Default apps, Phone app, and choose your other phone app."
    const val DECLINED = "Nothing changed. Your other phone app still shows your calls."
    const val UNAVAILABLE = "This phone does not offer a choice of phone app."
    const val DEMO_LABEL = "Demo call: nothing is dialled"
    const val EMERGENCY = "Emergency calls always work, with or without Zyke Phone as the default."
    const val MENU_ENTRY = "Default phone app"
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
