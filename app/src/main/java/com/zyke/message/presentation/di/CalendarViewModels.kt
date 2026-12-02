package com.zyke.message.presentation.di

import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModelProvider
import com.zyke.message.di.AppContainer
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.presentation.calendar.CalendarViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Builds Zyke Calendar's view model from the container, once, when its activity opens, and keeps it across rotation in [activity]'s store. The
 * one place the calendar screens meet the container (like `ShellViewModels` for the shell). A birthday's person is found by name through the
 * contacts port, and only when the person taps "Open contact".
 */
object CalendarViewModels {
    fun create(activity: ComponentActivity, container: AppContainer): CalendarViewModel {
        val factory = CalendarViewModel.Factory(
            calendar = container.deviceCalendar,
            prefs = container.calendarPreferences,
            planAhead = container.planAhead,
            tripsPlan = container.tripsPlan,
            hideAmounts = container.settings.settings.map { it.hideAmounts }.distinctUntilChanged(),
            findContact = { name -> findContact(container, name) },
            demo = container.demo
        )
        return ViewModelProvider(activity, factory)[CalendarViewModel::class.java]
    }

    private suspend fun findContact(container: AppContainer, name: String): SuiteLink.Contact? {
        val hits = container.contacts.search(name, limit = MAX_HITS).filter { it.displayName.equals(name, ignoreCase = true) }
        return hits.singleOrNull()?.let { SuiteLinks.contactByLookupKey(it.lookupKey) }
    }

    private const val MAX_HITS = 5
}
