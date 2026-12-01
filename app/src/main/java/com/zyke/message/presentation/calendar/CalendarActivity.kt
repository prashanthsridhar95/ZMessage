package com.zyke.message.presentation.calendar

import androidx.compose.runtime.Composable
import com.zyke.message.ZykeMessagesApplication
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuiteLink
import com.zyke.message.presentation.di.CalendarViewModels
import com.zyke.message.presentation.suite.SuiteAppActivity

/**
 * Zyke Calendar (docs/SUITE.md): the phone's calendars, including the Google ones synced to it. Not exported and with a task of its own;
 * its launcher icon is the `CalendarLauncher` alias. Other apps reach it through [CalendarIntentActivity], which checks what they send.
 */
class CalendarActivity : SuiteAppActivity(SuiteApps.CALENDAR) {
    private val viewModel: CalendarViewModel by lazy { CalendarViewModels.create(this, (application as ZykeMessagesApplication).container) }

    @Composable
    override fun Content(link: SuiteLink?) {
        CalendarHost(viewModel, link)
    }
}
