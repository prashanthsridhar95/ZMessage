package com.zyke.message.presentation.suite

import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteCopy
import com.zyke.message.domain.suite.SuiteIconState
import com.zyke.message.domain.suite.SuiteIcons

/** Settings, Zyke suite: the four apps, whether each one's icon is on the launcher, and the buttons that show, hide and open them. */
object SuiteContract {
    /** One app and where its icon is. */
    data class AppRow(val app: SuiteApps, val icon: SuiteIconState) {
        val status: String get() = SuiteCopy.status(app, icon)

        /** Whether the icon switch can be used: not for Messages (never hidden) and not for an app that is not built yet. */
        val canToggle: Boolean get() = app.iconCanBeHidden && icon != SuiteIconState.NOT_AVAILABLE
        val shown: Boolean get() = icon == SuiteIconState.SHOWN || !app.iconCanBeHidden

        /** Zyke Message is where the person already is, and an app that is not built yet has nothing to open. */
        val canOpen: Boolean get() = app != SuiteApps.MESSAGES && app.ready
    }

    data class State(val rows: List<AppRow> = emptyList(), val demo: Boolean = false)

    sealed interface Intent {
        /** The page came to the front: the icons may have been changed by the phone or a launcher. */
        data object Refresh : Intent

        data class IconSwitched(val app: SuiteApps, val shown: Boolean) : Intent
        data class OpenTapped(val app: SuiteApps) : Intent
        data object AccountsTapped : Intent
    }

    sealed interface Effect {
        data class ShowMessage(val text: String) : Effect
    }

    /** The rows as the icons are now. Reads the phone, so call it off the state update, not inside it. */
    fun rowsOf(icons: SuiteIcons): List<AppRow> = SuiteApps.entries.map { AppRow(it, icons.state(it)) }
}
