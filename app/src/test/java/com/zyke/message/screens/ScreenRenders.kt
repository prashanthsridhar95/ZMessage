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
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.contacts.DemoContacts
import com.zyke.message.domain.dialer.CallingCodes
import com.zyke.message.domain.phone.DemoCallLog
import com.zyke.message.presentation.contacts.ContactsHomeContract
import com.zyke.message.presentation.contacts.ContactsHomeScreen
import com.zyke.message.presentation.dialer.DialerContract
import com.zyke.message.presentation.phone.PhoneContract
import com.zyke.message.presentation.phone.PhoneScreen
import com.zyke.message.presentation.phone.PhoneSettingsOverlay
import com.zyke.message.presentation.phone.PhoneState
import kotlinx.coroutines.flow.first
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

    // ---- Phone and Contacts, for the top bars and the trays

    @Test fun phoneHomeLight() = shoot("phone_home_light", SuiteApps.PHONE) { phone(PhoneContract.Tab.HOME) }
    @Test fun phoneHistoryLight() = shoot("phone_history_light", SuiteApps.PHONE) { phone(PhoneContract.Tab.HISTORY) }
    @Test fun phoneHistoryDark() = shoot("phone_history_dark", SuiteApps.PHONE, night = true) { phone(PhoneContract.Tab.HISTORY) }
    @Test fun phoneDialerLight() = shoot("phone_dialer_light", SuiteApps.PHONE) { phone(PhoneContract.Tab.DIALER) }
    @Test fun phoneDialerTwoSimsLight() = shoot("phone_dialer_two_sims_light", SuiteApps.PHONE) {
        phone(PhoneContract.Tab.DIALER, TWO_SIMS, callSim = TWO_SIMS[1].id)
    }
    @Test fun phoneSettingsLight() = shoot("phone_settings_light", SuiteApps.PHONE) {
        PhoneSettingsOverlay(phoneState(PhoneContract.Tab.HOME, TWO_SIMS, null), {}, {})
    }
    @Test fun contactsHomeLight() = shoot("contacts_home_light", SuiteApps.CONTACTS) {
        ContactsHomeScreen(ContactsHomeContract.State(permission = PermissionState.GRANTED, loaded = true, contacts = demoContacts()), {})
    }
    @Test fun contactsSettingsDark() = shoot("contacts_settings_dark", SuiteApps.CONTACTS, night = true) {
        com.zyke.message.presentation.contacts.ContactsPrefsContent(com.zyke.message.presentation.contacts.ContactsPrefsContract.State(), {}, {})
    }
    @Test fun contactsHomeDark() = shoot("contacts_home_dark", SuiteApps.CONTACTS, night = true) {
        ContactsHomeScreen(ContactsHomeContract.State(permission = PermissionState.GRANTED, loaded = true, contacts = demoContacts()), {})
    }

    @Composable
    private fun phone(tab: PhoneContract.Tab, sims: List<com.zyke.message.domain.phone.CallSim> = emptyList(), callSim: String? = null) {
        PhoneScreen(phoneState(tab, sims, callSim), remember { SnackbarHostState() }, {})
    }

    private fun phoneState(tab: PhoneContract.Tab, sims: List<com.zyke.message.domain.phone.CallSim>, callSim: String?): PhoneContract.State {
        val contacts = demoContacts()
        val log = runBlocking { DemoCallLog(NOW).observeRecents(40).first() }
        val base = PhoneContract.State(
            tab = tab, pad = DialerContract.State(country = CallingCodes.byIso("IN")!!), favourites = contacts.take(4),
            access = com.zyke.message.domain.phone.PhoneAccess(callLog = PermissionState.GRANTED, call = PermissionState.GRANTED),
            sims = sims, callSim = callSim
        )
        return PhoneState.withLog(base, log, emptyMap(), NOW, ZONE)
    }

    private fun demoContacts(): List<ContactSummary> = runBlocking { DemoContacts.repository().observeContacts().first() }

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
        val TWO_SIMS = listOf(com.zyke.message.domain.phone.CallSim("a/1", "Jio", 0), com.zyke.message.domain.phone.CallSim("a/2", "Airtel", 1))
        val TODAY: LocalDate = LocalDate.of(2026, 12, 3)
        val ZONE: ZoneId = ZoneOffset.UTC
        val NOW: Long = TODAY.atTime(14, 30).atZone(ZONE).toInstant().toEpochMilli()
        const val TALKED_MS = 192_000L
        const val SETTLE_MS = 1_500L
    }
}
