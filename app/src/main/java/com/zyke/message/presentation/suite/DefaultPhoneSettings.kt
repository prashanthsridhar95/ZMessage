package com.zyke.message.presentation.suite

import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.ViewModelProvider
import com.zyke.message.domain.demo.AppDemo
import com.zyke.message.domain.phone.incall.AppDialerRole
import com.zyke.message.domain.phone.incall.AppInCall
import com.zyke.message.domain.phone.incall.DefaultPhoneCopy
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.CardHeader
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.ResponsiveRow
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.phone.incall.DefaultPhoneContract.State
import com.zyke.message.presentation.phone.incall.DefaultPhoneRoute
import com.zyke.message.presentation.phone.incall.DefaultPhoneViewModel
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.phone.incall.DefaultPhoneContract.Intent as PageIntent

/**
 * The page's body for Settings, drawn in Settings' own card style. Its view model needs only domain ports that the Application installed
 * (`AppDialerRole`, `AppInCall`), so it is made here, in the activity's store, and no container is involved.
 */
@Composable
fun DefaultPhoneContent() {
    val activity = generateSequence(LocalContext.current) { (it as? ContextWrapper)?.baseContext }
        .filterIsInstance<ComponentActivity>().firstOrNull()
    if (activity == null) return
    val viewModel = remember(activity) {
        ViewModelProvider(
            activity, DefaultPhoneViewModel.Factory(AppDialerRole, AppInCall.repository, AppDemo.active)
        )[DefaultPhoneViewModel::class.java]
    }
    DefaultPhoneRoute(viewModel) { state, onIntent -> DefaultPhoneSettingsPage(state, onIntent) }
}

/**
 * Stateless: [state] in, [onIntent] out. Before Zyke Phone is the default it explains, in this order, what changes, what may be given up and
 * how to go back, and only then offers the two equal buttons; nothing is requested until "Make Zyke Phone my default" is tapped. The test of
 * the call screen is always there: it shows a made-up call and touches no call.
 */
@Composable
fun DefaultPhoneSettingsPage(state: State, onIntent: (PageIntent) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        FintechCard(Modifier.fillMaxWidth()) {
            Text(
                if (state.demo) "Not available in Demo mode" else state.statusTitle,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
            )
            Caption(
                if (state.isDefault) DefaultPhoneCopy.SUMMARY_IS else DefaultPhoneCopy.SUMMARY_NOT,
                Modifier.padding(top = Spacing.xs), maxLines = 2
            )
        }
        if (!state.demo) {
            if (state.isDefault) DefaultState(state, onIntent) else ChooseState(state, onIntent)
        }
        state.notice?.let { Caption(it, maxLines = 3) }
        TestCard(onIntent)
        FintechCard(Modifier.fillMaxWidth()) {
            Text(DefaultPhoneCopy.SWITCH_BACK_TITLE, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Caption(DefaultPhoneCopy.SWITCH_BACK, Modifier.padding(top = Spacing.xs), maxLines = 4)
            Caption(DefaultPhoneCopy.EMERGENCY, Modifier.padding(top = Spacing.sm), maxLines = 3)
        }
    }
}

@Composable
private fun ChooseState(state: State, onIntent: (PageIntent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        CardHeader(DefaultPhoneCopy.BEFORE)
        Text(DefaultPhoneCopy.WHAT_CHANGES, style = MaterialTheme.typography.bodyMedium)
    }
    FintechCard(Modifier.fillMaxWidth()) {
        Text(DefaultPhoneCopy.LOSE_TITLE, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(DefaultPhoneCopy.WHAT_YOU_LOSE, Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.bodyMedium)
    }
    if (!state.available) {
        Caption(DefaultPhoneCopy.UNAVAILABLE, maxLines = 3)
    } else {
        ResponsiveRow {
            AppButton(DefaultPhoneCopy.MAKE, { onIntent(PageIntent.MakeDefault) }, Modifier.cell())
            AppButton(DefaultPhoneCopy.NOT_NOW, { onIntent(PageIntent.NotNow) }, Modifier.cell(), style = ButtonStyle.TONAL)
        }
    }
}

@Composable
private fun DefaultState(state: State, onIntent: (PageIntent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        CardHeader(DefaultPhoneCopy.CHANGED_TITLE)
        Text(DefaultPhoneCopy.IS_BODY, style = MaterialTheme.typography.bodyMedium)
    }
    if (!state.alertsOn) {
        FintechCard(Modifier.fillMaxWidth()) {
            Text(DefaultPhoneCopy.ALERTS_OFF_TITLE, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(DefaultPhoneCopy.ALERTS_OFF_BODY, Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.bodyMedium)
            AppButton(
                DefaultPhoneCopy.ALERTS_BUTTON, { onIntent(PageIntent.OpenAlertSettings) }, Modifier.padding(top = Spacing.sm),
                style = ButtonStyle.TONAL
            )
        }
    }
}

@Composable
private fun TestCard(onIntent: (PageIntent) -> Unit) {
    FintechCard(Modifier.fillMaxWidth()) {
        Text(DefaultPhoneCopy.TEST, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Caption(DefaultPhoneCopy.TEST_HINT, Modifier.padding(top = Spacing.xs), maxLines = 3)
        AppButton(DefaultPhoneCopy.TEST, { onIntent(PageIntent.TestScreen) }, Modifier.padding(top = Spacing.sm), style = ButtonStyle.TONAL)
    }
}
