package com.zyke.message.presentation.settings

import com.zyke.message.domain.sharing.CodeSharingRules
import com.zyke.message.domain.sharing.SeenCode
import com.zyke.message.domain.sharing.ShareLogEntry
import com.zyke.message.domain.sharing.ShareSource
import com.zyke.message.domain.sharing.ShareWindow
import com.zyke.message.domain.sharing.TrustedContact

/** Passing login codes on to trusted people: who, from which senders, when, and what was sent. Nothing here holds a code or a number's digits beyond the saved contact. */
object CodeSharingContract {
    data class State(
        val rules: CodeSharingRules = CodeSharingRules(),
        val log: List<ShareLogEntry> = emptyList(),
        /** The code-like messages the live receiver handled lately, and why each was or was not passed on. */
        val seen: List<SeenCode> = emptyList(),
        /** When the receiver last heard any text, or 0. */
        val lastReceiverAt: Long = 0L,
        /** Reading messages is paused (so no code would be seen). */
        val readingPaused: Boolean = false
    )

    sealed interface Intent {
        /** The master switch; turning it on also readies the receiver and the notification channel. */
        data class SetEnabled(val on: Boolean) : Intent
        data class SetPausedUntil(val at: Long) : Intent
        data class SetWindow(val window: ShareWindow?) : Intent
        data class SetSenderName(val name: String) : Intent
        data class SaveContact(val contact: TrustedContact) : Intent
        data class RemoveContact(val id: String) : Intent
        data class SetContactEnabled(val id: String, val on: Boolean) : Intent
        data class AddSource(val source: ShareSource) : Intent
        data class RenameSource(val id: String, val label: String) : Intent
        data class RemoveSource(val id: String) : Intent

        /** One person gets this sender's codes, or stops getting them. */
        data class SetSourceFor(val source: ShareSource, val contactId: String, val on: Boolean) : Intent
        data object ClearLog : Intent
        data object ClearSeen : Intent

        /** Carry on reading messages and look at what arrived while paused. */
        data object ResumeReading : Intent
    }

    sealed interface Effect
}
