package com.zyke.message.presentation.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.domain.suite.SuitePermissionCopy
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.PrivateSnackbarHost
import com.zyke.message.presentation.common.StateIcon
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.heading
import com.zyke.message.presentation.dialer.CountryPickerSheet
import com.zyke.message.presentation.suite.SuiteDock
import com.zyke.message.presentation.suite.SuiteDockItem
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.phone.PhoneContract.Tab
import com.zyke.message.presentation.theme.Spacing

/** All of Zyke Phone: the active tab, the floating dock with the missed-call dot, the message host and the dialogs. Stateless. */
@Composable
fun PhoneScreen(state: State, snackbar: SnackbarHostState, onIntent: (Intent) -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            // The other tabs are not built on the dock yet: they stop above it. The keypad is, and uses the room itself.
            Box(Modifier.fillMaxSize().padding(bottom = if (state.tab == Tab.KEYPAD) 0.dp else suiteBottomInset())) {
                when (state.tab) {
                    Tab.KEYPAD -> DialPadTab(state, onIntent)
                    Tab.RECENTS -> RecentsTab(state, onIntent)
                    Tab.FAVOURITES -> FavouritesTab(state, onIntent)
                    Tab.SEARCH -> SearchTab(state, onIntent)
                }
            }
        }
        PhoneDock(state, onIntent, Modifier.align(Alignment.BottomCenter))
        PrivateSnackbarHost(
            snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = SuiteMetrics.fabBottom)
        )
    }
    if (state.pad.choosingCountry) {
        CountryPickerSheet(state.pad.country.iso, { onIntent(Intent.PickCountry(it)) }, { onIntent(Intent.CloseCountries) })
    }
    PhoneDialogs(state, onIntent)
}

private class TabSpec(val tab: Tab, val label: String, val icon: Int)

private val Tabs = listOf(
    TabSpec(Tab.KEYPAD, "Keypad", SuiteIcons.Keypad),
    TabSpec(Tab.RECENTS, "Recents", SuiteIcons.Recents),
    TabSpec(Tab.FAVOURITES, "Favourites", SuiteIcons.Star),
    TabSpec(Tab.SEARCH, "Search", SuiteIcons.Search)
)

@Composable
private fun PhoneDock(state: State, onIntent: (Intent) -> Unit, modifier: Modifier) {
    val items = Tabs.map { spec ->
        val badge = if (spec.tab == Tab.RECENTS) state.recents.badge else 0
        SuiteDockItem(spec.icon, spec.label, if (badge > 0) "${spec.label}, $badge missed" else spec.label, badge)
    }
    SuiteDock(items, Tabs.indexOfFirst { it.tab == state.tab }, { onIntent(Intent.SelectTab(Tabs[it].tab)) }, modifier)
}

/** The explanation of the call log permission, in place of the Recents list until it is allowed (or a way to the settings when refused for good). */
@Composable
internal fun CallLogGate(state: State, onIntent: (Intent) -> Unit) {
    val copy = SuitePermissionCopy.forApp(SuiteApps.PHONE) ?: return
    val blocked = state.access.callLog == PermissionState.PERMANENTLY_DENIED
    Box(Modifier.fillMaxSize().padding(Spacing.lg), contentAlignment = Alignment.TopCenter) {
        FintechCard(Modifier.widthIn(max = 480.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                StateIcon(R.drawable.ic_history_24)
                Text(copy.title, Modifier.heading(), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(copy.body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                copy.bullets.forEach { bullet -> Row { Caption("•  $bullet", maxLines = 3) } }
                Caption(copy.privacy, maxLines = 3, textAlign = TextAlign.Center)
                if (blocked) {
                    Caption("Calls are blocked for Zyke Phone in Android's settings.", maxLines = 3, textAlign = TextAlign.Center)
                    AppButton(SuitePermissionCopy.SETTINGS_LABEL, { onIntent(Intent.OpenAppSettings) }, Modifier.fillMaxWidth())
                } else {
                    AppButton(SuitePermissionCopy.GRANT_LABEL, { onIntent(Intent.AllowRequested(SuitePermission.READ_CALL_LOG)) },
                        Modifier.fillMaxWidth())
                }
                AppButton(SuitePermissionCopy.NOT_NOW_LABEL, { onIntent(Intent.SelectTab(Tab.KEYPAD)) }, Modifier.fillMaxWidth(),
                    style = ButtonStyle.TEXT)
            }
        }
    }
}
