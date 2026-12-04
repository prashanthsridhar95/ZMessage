package com.zyke.message.presentation.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.domain.suite.SuitePermissionCopy
import com.zyke.message.presentation.common.AppBottomBar
import com.zyke.message.presentation.common.BarHost
import com.zyke.message.presentation.common.BottomBarItem
import com.zyke.message.presentation.common.LocalBarClearance
import com.zyke.message.presentation.common.PrivateSnackbarHost
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.phone.PhoneContract.State
import com.zyke.message.presentation.phone.PhoneContract.Tab
import com.zyke.message.presentation.phone.incall.ReturnToCallBanner
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTabSwap
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.suite.suiteTopInset
import com.zyke.message.presentation.theme.Spacing

/** All of Zyke Phone: the active tab (Home, Dialer or History, sliding between them) above Zyke Message's bottom bar (with the missed-call badge), the message host and the dialogs. Stateless. */
@Composable
fun PhoneScreen(state: State, snackbar: SnackbarHostState, onIntent: (Intent) -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        ReturnToCallBanner()
        // The bar floats over the tabs with nothing behind it: the lists run to the bottom of the screen and pad their end by the room the
        // pill takes. The lists scroll under the title bar, which adds the status bar inset; only the keypad, which has no bar, adds it here.
        BarHost({ PhoneBar(state, onIntent) }, Modifier.weight(1f).fillMaxWidth()) {
            SuiteTabSwap(state.tab, { it.ordinal }, Modifier.fillMaxSize()) { tab ->
                when (tab) {
                    Tab.HOME -> HomeTab(state, onIntent)
                    // The keypad is not a list: it ends above the pill, and what it pins to its bottom needs no further lift.
                    Tab.DIALER -> Box(Modifier.fillMaxSize().statusBarsPadding().padding(bottom = LocalBarClearance.current)) {
                        CompositionLocalProvider(LocalBarClearance provides 0.dp) { DialPadTab(state, onIntent) }
                    }
                    Tab.HISTORY -> HistoryTab(state, onIntent)
                }
            }
            Box(Modifier.fillMaxSize()) {
                PrivateSnackbarHost(
                    snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = SuiteMetrics.fabGap + LocalBarClearance.current)
                )
            }
        }
    }
    PhoneDialogs(state, onIntent)
}

private class TabSpec(val tab: Tab, val label: String, val icon: Int)

private val Tabs = listOf(
    TabSpec(Tab.HOME, "Home", SuiteIcons.Home),
    TabSpec(Tab.DIALER, "Dialer", SuiteIcons.Keypad),
    TabSpec(Tab.HISTORY, "History", SuiteIcons.Recents)
)

@Composable
private fun PhoneBar(state: State, onIntent: (Intent) -> Unit) {
    val items = Tabs.map { spec -> BottomBarItem(spec.label, spec.icon, badge = if (spec.tab == Tab.HISTORY) state.recents.badge else 0) }
    AppBottomBar(items, Tabs.indexOfFirst { it.tab == state.tab }, { onIntent(Intent.SelectTab(Tabs[it].tab)) })
}

/**
 * The explanation of the call log permission, in place of the Recents list until it is allowed (or a way to the settings when refused for
 * good): an illustration, what the permission is for as a tray, the privacy line and the one bold action, with "Not now" quiet under it.
 */
@Composable
internal fun CallLogGate(state: State, onIntent: (Intent) -> Unit) {
    val copy = SuitePermissionCopy.forApp(SuiteApps.PHONE) ?: return
    val blocked = state.access.callLog == PermissionState.PERMANENTLY_DENIED
    val colors = SuiteTheme.colors
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(top = suiteTopInset(subtitle = true), bottom = suiteBottomInset()).padding(horizontal = SuiteMetrics.gutter),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Column(Modifier.widthIn(max = GateWidth), horizontalAlignment = Alignment.CenterHorizontally) {
            SuiteEmptyState(copy.title, copy.body, SuiteArt.Calls)
            SuiteTray(Modifier.padding(vertical = Spacing.sm)) {
                copy.bullets.forEach { bullet ->
                    Text(bullet, Modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.sm), style = SuiteType.body)
                }
            }
            Text(copy.privacy, Modifier.padding(vertical = Spacing.sm), style = SuiteType.caption, color = colors.muted,
                textAlign = TextAlign.Center)
            if (blocked) {
                Text("Calls are blocked for Zyke Phone in Android's settings.", style = SuiteType.caption, color = colors.muted,
                    textAlign = TextAlign.Center)
            }
            SuiteActionButton(
                if (blocked) SuitePermissionCopy.SETTINGS_LABEL else SuitePermissionCopy.GRANT_LABEL,
                { onIntent(if (blocked) Intent.OpenAppSettings else Intent.AllowRequested(SuitePermission.READ_CALL_LOG)) },
                Modifier.fillMaxWidth().padding(top = Spacing.md)
            )
            SuiteActionButton(
                SuitePermissionCopy.NOT_NOW_LABEL, { onIntent(Intent.SelectTab(Tab.DIALER)) }, Modifier.fillMaxWidth(),
                style = SuiteActionStyle.Quiet
            )
        }
    }
}

private val GateWidth = 480.dp
