package com.zyke.message.domain.balance

/** What happened to a balance request text handed to the phone. */
enum class BalanceSendResult { QUEUED, NO_PERMISSION, TOO_SOON, FAILED }

/**
 * Hands one balance request text to the phone's text sender. The caller has shown the person the number and the exact words and been
 * told Send; the implementation (notifications) checks the permission, the two-minute limit per account and records the request.
 */
fun interface BalanceSender {
    fun send(requestKey: String, number: String, text: String): BalanceSendResult
}

/** The sender the app installed (see `ZykeMessagesApplication.installPorts`); [NoBalanceSender] until then. Read by the balance check view model. */
object AppBalanceSender : BalanceSender {
    @Volatile private var installed: BalanceSender = NoBalanceSender

    fun install(sender: BalanceSender) { installed = sender }

    override fun send(requestKey: String, number: String, text: String): BalanceSendResult = installed.send(requestKey, number, text)
}

/** Nothing can be sent: previews, tests and the demo. */
object NoBalanceSender : BalanceSender {
    override fun send(requestKey: String, number: String, text: String): BalanceSendResult = BalanceSendResult.NO_PERMISSION
}
