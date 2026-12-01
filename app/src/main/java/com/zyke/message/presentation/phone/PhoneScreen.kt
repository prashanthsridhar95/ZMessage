package com.zyke.message.presentation.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.domain.suite.SuitePermissionCopy
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.ChromeScale
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.PrivateSnackbarHost
import com.zyke.message.presentation.common.StateIcon
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.heading
import com.zyke.message.presentation.dialer.CountryPickerSheet
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.phone.PhoneContract.Tab
import com.zyke.message.presentation.theme.Spacing

/** All of Zyke Phone: the active tab, the bottom bar with the missed-call badge, the message host and the dialogs. Stateless. */
@Composable
fun PhoneScreen(state: State, snackbar: SnackbarHostState, onIntent: (Intent) -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (state.tab) {
                    Tab.KEYPAD -> DialPadTab(state, onIntent)
                    Tab.RECENTS -> RecentsTab(state, onIntent)
                    Tab.FAVOURITES -> FavouritesTab(state, onIntent)
                    Tab.SEARCH -> SearchTab(state, onIntent)
                }
            }
            PhoneBottomBar(state, onIntent)
        }
        PrivateSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp))
    }
    if (state.pad.choosingCountry) {
        CountryPickerSheet(state.pad.country.iso, { onIntent(Intent.PickCountry(it)) }, { onIntent(Intent.CloseCountries) })
    }
    PhoneDialogs(state, onIntent)
}

private class TabSpec(val tab: Tab, val label: String, val icon: Int)

private val Tabs = listOf(
    TabSpec(Tab.KEYPAD, "Keypad", R.drawable.ic_dialpad_24),
    TabSpec(Tab.RECENTS, "Recents", R.drawable.ic_history_24),
    TabSpec(Tab.FAVOURITES, "Favourites", R.drawable.ic_star_24),
    TabSpec(Tab.SEARCH, "Search", R.drawable.ic_search_24)
)

@Composable
private fun PhoneBottomBar(state: State, onIntent: (Intent) -> Unit) {
    ChromeScale {
        NavigationBar {
            Tabs.forEach { spec ->
                val badge = if (spec.tab == Tab.RECENTS) state.recents.badge else 0
                val label = if (badge > 0) "${spec.label}, $badge missed" else spec.label
                NavigationBarItem(
                    selected = state.tab == spec.tab,
                    onClick = { onIntent(Intent.SelectTab(spec.tab)) },
                    icon = {
                        BadgedBox(badge = { if (badge > 0) Badge { Text(badge.coerceAtMost(99).toString()) } }) {
                            PhoneIcon(spec.icon)
                        }
                    },
                    label = { Text(spec.label, maxLines = 1) },
                    modifier = Modifier.semantics { contentDescription = label }
                )
            }
        }
    }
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
