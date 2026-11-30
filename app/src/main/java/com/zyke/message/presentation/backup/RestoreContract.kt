package com.zyke.message.presentation.backup

import com.zyke.message.domain.backup.RemoteBackup

/** Where a backup is brought back from. */
enum class RestoreSource { PHONE, DRIVE, FILE }

/**
 * Bringing a backup back: find it, ask for the PIN (or passphrase), check it, and ask before replacing anything already set up.
 * [State.step] is the whole state machine; the page draws one dialog or sheet for it.
 */
object RestoreContract {
    sealed interface Step {
        data object Working : Step
        data class Choosing(val items: List<RemoteBackup>, val token: String?) : Step
        data class EnterPin(val file: String, val madeAt: Long) : Step
        /** A setup is already on this phone; [pictureCount] pictures would be replaced too. */
        data class Confirm(val pictureCount: Int) : Step
        data object Restored : Step
        data class Failed(val message: String) : Step
    }

    data class State(
        val step: Step = Step.Working,
        /** Why the PIN just typed did not open the backup. */
        val error: String? = null,
        /** The PIN is being checked (the key work takes a moment). */
        val busy: Boolean = false
    )

    sealed interface Intent {
        /** The flow opened for [source]; [fileUri] is the file chosen when the source is a file. */
        data class Started(val source: RestoreSource, val fileUri: String?) : Intent
        /** Google's answer to the sign-in the page showed: the token, or null when it was not completed. */
        data class SignInAnswered(val token: String?) : Intent
        data object SignInUnavailable : Intent
        data class BackupPicked(val id: String) : Intent
        data object PinEdited : Intent
        data class PinSubmitted(val pin: String) : Intent
        data object ReplaceConfirmed : Intent
    }

    sealed interface Effect {
        /** Show Google's sign-in and answer with [Intent.SignInAnswered]. */
        data object SignIn : Effect
    }
}
