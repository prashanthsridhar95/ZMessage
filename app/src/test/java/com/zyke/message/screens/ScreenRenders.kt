package com.zyke.message.screens

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.zyke.message.domain.calendar.DemoCalendarRepository
import com.zyke.message.domain.calendar.ViewMode
import com.zyke.message.domain.model.AppSettings
import com.zyke.message.domain.phone.incall.CallDirection
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.InCallSnapshot
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.presentation.calendar.CalendarContract
import com.zyke.message.presentation.calendar.CalendarScreen
import com.zyke.message.presentation.common.ProvideResponsive
import com.zyke.message.presentation.motion.LocalHapticsEnabled
import com.zyke.message.presentation.phone.incall.InCallContract
import com.zyke.message.presentation.phone.incall.InCallScreen
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.theme.ZykeAppTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Real renders of the suite's screens for design review: the actual composables, drawn by Robolectric on the build
 * machine at a Pixel's size and saved as PNGs (Roborazzi). They run only with -PzykeScreens=true (the screens workflow),
 * so the normal test run stays fast. Nothing here asserts; the pictures are looked at by a person.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class ScreenRenders {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun onlyWhenAsked() {
        assumeTrue("screen renders run only with -PzykeScreens=true", System.getProperty("zyke.screens") == "true")
    }

    @Test fun incomingCallLight() = shoot("call_incoming_light", SuiteApps.PHONE) {
        InCallScreen(callState(CallState.Ringing, CallDirection.INCOMING), {})
    }
    @Test fun incomingCallDark() = shoot("call_incoming_dark", SuiteApps.PHONE, night = true) {
        InCallScreen(callState(CallState.Ringing, CallDirection.INCOMING), {})
    }
    @Test fun outgoingCallLight() = shoot("call_dialing_light", SuiteApps.PHONE) {
        InCallScreen(callState(CallState.Dialing, CallDirection.OUTGOING), {})
    }
    @Test fun activeCallLight() = shoot("call_active_light", SuiteApps.PHONE) {
        InCallScreen(callState(CallState.Active, CallDirection.OUTGOING), {})
    }
    @Test fun activeCallDark() = shoot("call_active_dark", SuiteApps.PHONE, night = true) {
        InCallScreen(callState(CallState.Active, CallDirection.OUTGOING), {})
    }

    @Test fun calendarMonthLight() = shoot("calendar_month_light", SuiteApps.CALENDAR) {
        CalendarScreen(calendar(ViewMode.MONTH), {})
    }
    @Test fun calendarMonthDark() = shoot("calendar_month_dark", SuiteApps.CALENDAR, night = true) {
        CalendarScreen(calendar(ViewMode.MONTH), {})
    }
    @Test fun calendarWeekLight() = shoot("calendar_week_light", SuiteApps.CALENDAR) {
        CalendarScreen(calendar(ViewMode.WEEK), {})
    }
    @Test fun calendarDayLight() = shoot("calendar_day_light", SuiteApps.CALENDAR) {
        CalendarScreen(calendar(ViewMode.DAY), {})
    }
    @Test fun calendarAgendaLight() = shoot("calendar_agenda_light", SuiteApps.CALENDAR) {
        CalendarScreen(calendar(ViewMode.AGENDA), {})
    }

    private fun shoot(name: String, app: SuiteApps, night: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            val base = LocalConfiguration.current
            val config = Configuration(base).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    (if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
            }
            CompositionLocalProvider(LocalHapticsEnabled provides false, LocalConfiguration provides config) {
                ZykeAppTheme(AppSettings()) {
                    ProvideResponsive(isLowEnd = false) { SuiteTheme(app) { content() } }
                }
            }
        }
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("screens/$name.png")
    }

    private fun callState(state: CallState, direction: CallDirection): InCallContract.State {
        val connected = if (state == CallState.Active) NOW - TALKED_MS else 0L
        val call = CallInfo(
            id = "1", number = "+91 98765 43210", state = state, direction = direction, displayName = "Amma",
            startedAt = NOW - TALKED_MS, connectedAt = connected, canHold = true, canMute = true
        )
        return InCallContract.State(snapshot = InCallSnapshot(calls = listOf(call)), now = NOW, loaded = true)
    }

    private fun calendar(view: ViewMode): CalendarContract.State {
        val repo = DemoCalendarRepository(today = { TODAY }, zone = { ZONE })
        val base = CalendarContract.State(
            today = TODAY, zone = ZONE, permission = PermissionState.GRANTED, permissionChecked = true,
            writePermission = PermissionState.GRANTED, view = view, loading = false
        )
        val range = base.range
        val from = range.start.atStartOfDay(ZONE).toInstant().toEpochMilli()
        val to = range.endExclusive.atStartOfDay(ZONE).toInstant().toEpochMilli()
        val loaded = runBlocking { base.copy(calendars = repo.calendars(), rawEvents = repo.events(from, to)) }
        return CalendarContract.rebuilt(loaded)
    }

    private companion object {
        val TODAY: LocalDate = LocalDate.of(2026, 12, 3)
        val ZONE: ZoneId = ZoneOffset.UTC
        val NOW: Long = TODAY.atTime(14, 30).atZone(ZONE).toInstant().toEpochMilli()
        const val TALKED_MS = 192_000L
        const val SETTLE_MS = 1_500L
    }
}
