package com.zyke.message.presentation.backup

/** The "Welcome back" step shown once on a fresh install. */
object WelcomeBackContract {
    data class State(
        /** The backup parts could be built; when not, Welcome offers "Start fresh" only. */
        val available: Boolean = false,
        /** When the backup file Android brought back was made (0 when unknown); null when there is none. */
        val phoneBackupMadeAt: Long? = null
    )

    sealed interface Intent {
        /** The step is on screen: look for the file Android brought back, and tell the crash recorder it is showing. */
        data object Shown : Intent
        /** The step left the screen. */
        data object Hidden : Intent
        data object StartFreshTapped : Intent
    }

    sealed interface Effect {
        /** The question is answered: go on to the app. */
        data object Finished : Effect
    }
}
