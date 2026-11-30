package com.zyke.message.domain.messaging

/** What happened to a text the app handed to the phone. */
enum class SendState { QUEUED, SENT, DELIVERED, FAILED }

/** The result of asking to send. */
sealed interface SendResult {
    /** The text was written to the outbox and handed to the radio; [rowId] is its row in the SMS provider (0 when not recorded). */
    data class Queued(val rowId: Long, val parts: Int) : SendResult
    data object NotDefault : SendResult
    data object NoPermission : SendResult
    data object DemoMode : SendResult
    data class Refused(val problem: SendProblem) : SendResult
    data object Failed : SendResult
}

/** A text that arrived and is to be stored: the pieces of one message joined. */
data class IncomingSms(val address: String, val body: String, val dateMillis: Long, val dateSentMillis: Long, val subscriptionId: Int = -1)

/** A message the app wrote into the provider as a note and not as the network's text. */
object PlaceholderTexts {
    const val PICTURE_RECEIVED = "Picture or group message received. Zyke cannot open these yet."
}

/**
 * Writes to the phone's SMS store. Only the default SMS app may do this, so every implementation refuses (returns the "nothing"
 * answer) unless Zyke holds the role; [NoSmsProviderWriter] is the answer for Demo mode and for tests.
 */
interface SmsProviderWriter {
    /** Zyke is the phone's default SMS app right now. */
    fun isDefault(): Boolean

    /** Stores an incoming text in the inbox (unread, unseen) and returns its row id, or -1 when it was not stored (not default, already there). */
    fun insertIncoming(sms: IncomingSms): Long

    /** Records an outgoing text as queued in the outbox and returns the row id, or -1. */
    fun insertOutgoing(address: String, body: String, dateMillis: Long, subscriptionId: Int): Long

    /** Moves an outgoing row to [state]; false when the row is gone or Zyke is not the default. */
    fun updateOutgoing(rowId: Long, state: SendState): Boolean

    /** Marks every unread text of the conversation with [address] as read and seen. Returns how many rows changed. */
    fun markAddressRead(address: String): Int

    /** Marks one text read. */
    fun markRead(rowId: Long): Boolean

    /** Deletes these rows. Returns how many were removed. */
    fun delete(rowIds: List<Long>): Int

    /** Deletes the whole conversation with [address]. Returns how many rows were removed. */
    fun deleteAddress(address: String): Int

    /** Records a plain-text row noting a picture or group message (MMS) that could not be opened. Returns the row id or -1. */
    fun insertPlaceholder(address: String, text: String, dateMillis: Long): Long
}

object NoSmsProviderWriter : SmsProviderWriter {
    override fun isDefault() = false
    override fun insertIncoming(sms: IncomingSms) = -1L
    override fun insertOutgoing(address: String, body: String, dateMillis: Long, subscriptionId: Int) = -1L
    override fun updateOutgoing(rowId: Long, state: SendState) = false
    override fun markAddressRead(address: String) = 0
    override fun markRead(rowId: Long) = false
    override fun delete(rowIds: List<Long>) = 0
    override fun deleteAddress(address: String) = 0
    override fun insertPlaceholder(address: String, text: String, dateMillis: Long) = -1L
}

/** Hands one text to the phone's radio. It never records anything and never asks the person; the use case does both. */
interface SmsOutbox {
    /** True when the app may send at all (SEND_SMS granted, a SIM present). */
    fun canSend(): Boolean

    /** The active SIMs a text can go from; empty or one entry means there is no choice to offer. */
    fun sims(): List<SimChoice>

    /** Queues [body] to [number] with reports for row [rowId]; false when the platform refused. */
    fun send(number: String, body: String, rowId: Long, subscriptionId: Int): Boolean
}

data class SimChoice(val subscriptionId: Int, val label: String)

object NoSmsOutbox : SmsOutbox {
    override fun canSend() = false
    override fun sims() = emptyList<SimChoice>()
    override fun send(number: String, body: String, rowId: Long, subscriptionId: Int) = false
}

/** Whether Zyke is the default SMS app, and the one-way request to become it. */
interface SmsRole {
    fun isDefault(): Boolean
    fun isAvailable(): Boolean
}

object NoSmsRole : SmsRole {
    override fun isDefault() = false
    override fun isAvailable() = false
}
