package com.zyke.message.presentation.di

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.zyke.message.di.AppContainer
import com.zyke.message.domain.scheduling.AppSystemSchedules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What the shell keeps in step with the person's data while the app is in front: the timed-reminder and deposit alarms, the market-close
 * alarms, the "Your day" widget and the paired watch. Each follows a flow of the container and reaches the phone through a domain port
 * ([AppSystemSchedules]), off the main thread so it never lands in a frame. [MainActivity] starts it once in `onCreate`.
 */
fun startShellEffects(owner: LifecycleOwner, container: AppContainer, shell: ShellViewModels) {
    val scope = owner.lifecycleScope
    // The alarm for the next timed reminder follows whatever reminders there are.
    scope.launch {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            container.reminders.reminders.collect {
                // Alarm and widget bookkeeping, off the main thread so it never lands in a frame.
                withContext(Dispatchers.Default) {
                    AppSystemSchedules.scheduleReminders()
                    AppSystemSchedules.refreshDaysAheadWidget()
                }
            }
        }
    }
    // The market-close alarm follows the market watch and its "Market close summary" switch (cancelled when either is off), one alarm per market.
    scope.launch(Dispatchers.Default) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            container.watchlist.watch.map { it.closeSchedule }.distinctUntilChanged().collect {
                AppSystemSchedules.scheduleMarketClose(container.watchlist.watch.value)
            }
        }
    }
    // Deposit reminders follow the holdings the same way: any change in them moves the alarm.
    scope.launch(Dispatchers.Default) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            container.investments.state.collect {
                AppSystemSchedules.scheduleReminders()
            }
        }
    }
    // The paired watch (if any) gets a small snapshot when the app comes to the front and whenever what it shows changes.
    scope.launch {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            shell.keepWatchInSync()
        }
    }
    scope.launch {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            container.calendarEvents.events.collect {
                withContext(Dispatchers.Default) { AppSystemSchedules.refreshDaysAheadWidget() }
            }
        }
    }
    // The "Your day" widget shows dots for amounts while they are hidden, so it is redrawn when that changes.
    scope.launch {
        container.settings.settings.map { it.hideAmounts }.distinctUntilChanged().drop(1).collect {
            withContext(Dispatchers.Default) { AppSystemSchedules.refreshDaysAheadWidget() }
        }
    }
}
