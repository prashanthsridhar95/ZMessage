package com.zyke.message.domain.messaging

/**
 * Sends one text the person wrote in the composer. This is the only path that sends a free-typed text: it checks the draft
 * ([SmsComposer.check]), requires the default-app role (the outgoing row is written to the provider), records the row as queued, then
 * hands the text to the radio. A failure to hand over marks the row failed so the thread shows "Not sent. Tap to retry".
 */
class SendSmsUseCase(
    private val writer: SmsProviderWriter,
    private val outbox: SmsOutbox,
    private val demo: Boolean = false,
    private val now: () -> Long = System::currentTimeMillis
) {
    operator fun invoke(recipient: String, text: String, subscriptionId: Int = -1): SendResult {
        if (demo) return SendResult.DemoMode
        SmsComposer.check(recipient, text)?.let { return SendResult.Refused(it) }
        val number = SmsComposer.normaliseRecipient(recipient)?.number ?: return SendResult.Refused(SendProblem.BAD_RECIPIENT)
        if (!writer.isDefault()) return SendResult.NotDefault
        if (!outbox.canSend()) return SendResult.NoPermission
        val row = writer.insertOutgoing(number, text, now(), subscriptionId)
        val handed = outbox.send(number, text, row, subscriptionId)
        if (!handed) {
            if (row > 0) writer.updateOutgoing(row, SendState.FAILED)
            return SendResult.Failed
        }
        return SendResult.Queued(row, SmsComposer.parts(text).parts)
    }
}

/** Opening a conversation marks its texts read in the provider (default app only). */
class MarkThreadReadUseCase(private val writer: SmsProviderWriter) {
    operator fun invoke(address: String): Int = if (writer.isDefault() && address.isNotBlank()) writer.markAddressRead(address) else 0
}

/** Deletes texts or a conversation (default app only); the caller has asked the person first. */
class DeleteMessagesUseCase(private val writer: SmsProviderWriter) {
    fun messages(rowIds: List<Long>): Int = if (writer.isDefault() && rowIds.isNotEmpty()) writer.delete(rowIds) else 0
    fun thread(address: String): Int = if (writer.isDefault() && address.isNotBlank()) writer.deleteAddress(address) else 0
}

/**
 * Stores a text that arrived while Zyke is the default. A repeat (a replayed broadcast) is caught by the writer, which looks for the same
 * address, sending time and text in the provider before it inserts. Returns the row id, or -1 when it was a repeat or not stored.
 */
class StoreIncomingSmsUseCase(private val writer: SmsProviderWriter) {
    operator fun invoke(sms: IncomingSms): Long = if (writer.isDefault()) writer.insertIncoming(sms) else -1L
}
