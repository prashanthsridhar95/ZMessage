package com.zyke.message.domain.phone.incall

/**
 * What the call notifications should be after a change: an incoming one (a call that is ringing, with Answer and Decline) and an ongoing one
 * (the call being talked on, with Hang up). Both null means nothing is posted. [incomingWaiting] is true when the ringing call is a second
 * call while another is in front.
 */
data class InCallNotificationPlan(
    val incoming: CallInfo? = null,
    val incomingWaiting: Boolean = false,
    val ongoing: CallInfo? = null
)

/** When the in-call screen is brought up and what the notifications are, as pure rules so the service only carries them out. */
object InCallLaunchRules {
    /** The calls of [after] that were not there in [before]. */
    fun newCalls(before: InCallSnapshot, after: InCallSnapshot): List<CallInfo> {
        val known = before.calls.map { it.id }.toSet()
        return after.calls.filter { it.id !in known && it.parentId == null }
    }

    /** True when a call the person (or an app) just placed appeared: the screen opens itself so the call can be ended and muted at once. */
    fun opensForOutgoing(before: InCallSnapshot, after: InCallSnapshot): Boolean =
        newCalls(before, after).any { it.isLive && it.direction == CallDirection.OUTGOING }

    /** True when a call started ringing that was not before. The screen itself comes with the full-screen notification, not from here. */
    fun startedRinging(before: InCallSnapshot, after: InCallSnapshot): Boolean =
        newCalls(before, after).any { it.isRinging }

    fun plan(snapshot: InCallSnapshot): InCallNotificationPlan {
        val front = snapshot.primary?.takeIf { it.isLive } ?: return InCallNotificationPlan()
        val behind = snapshot.secondary
        return if (front.isRinging) {
            InCallNotificationPlan(incoming = front, ongoing = behind?.takeIf { !it.isRinging })
        } else {
            InCallNotificationPlan(incoming = behind?.takeIf { it.isRinging }, incomingWaiting = behind?.isRinging == true, ongoing = front)
        }
    }
}
