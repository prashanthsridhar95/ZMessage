package com.zyke.message.presentation.phone.incall

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.domain.phone.incall.DefaultPhoneCopy
import com.zyke.message.domain.phone.incall.InCallIntents
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.CardHeader
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.ResponsiveRow
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.phone.incall.DefaultPhoneContract.Effect
import com.zyke.message.presentation.phone.incall.DefaultPhoneContract.Intent as PageIntent
import com.zyke.message.presentation.phone.incall.DefaultPhoneContract.State
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTopBar
import com.zyke.message.presentation.suite.rememberSuiteCollapse
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.suite.suiteTopInset
import com.zyke.message.presentation.theme.Spacing

/** The view model of the Default phone app page, provided by MainActivity so no composable reaches the container. */
val LocalDefaultPhone = compositionLocalOf<DefaultPhoneViewModel?> { null }

/** The page's body for Settings: nothing until the activity has provided the view model. */
@Composable
fun DefaultPhoneContent() {
    val viewModel = LocalDefaultPhone.current
    if (viewModel != null) DefaultPhoneRoute(viewModel)
}

@Composable
fun DefaultPhoneRoute(viewModel: DefaultPhoneViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.onIntent(PageIntent.RequestAnswered)
    }
    // Whatever the person did in the system's screen (or in Android's settings), the real answer is read again when the page is back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onIntent(PageIntent.Refresh) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                Effect.LaunchRequest -> launchRequest(context, viewModel) { launcher.launch(it) }
                Effect.LaunchDemoCall -> runCatching { context.startActivity(demoCall(context)) }
                Effect.OpenNotificationSettings -> runCatching { context.startActivity(notificationSettings(context)) }
            }
        }
    }
    DefaultPhonePage(state, viewModel::onIntent)
}

private fun launchRequest(context: Context, viewModel: DefaultPhoneViewModel, launch: (Intent) -> Unit) {
    val request = DefaultPhoneRequest.intent(context)
    if (request == null) {
        viewModel.onIntent(PageIntent.RequestAnswered)
    } else {
        runCatching { launch(request) }.onFailure { viewModel.onIntent(PageIntent.RequestAnswered) }
    }
}

private fun demoCall(context: Context): Intent =
    Intent(context, InCallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(InCallIntents.EXTRA_DEMO, true)

private fun notificationSettings(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

/**
 * Stateless: [state] in, [onIntent] out. Before Zyke Phone is the default it explains, in this order, what changes, what may be given up and
 * how to go back, and only then offers the two equal buttons; nothing is requested until "Make Zyke Phone my default" is tapped. The test of
 * the call screen is always there: it shows a made-up call and touches no call.
 */
@Composable
fun DefaultPhonePage(state: State, onIntent: (PageIntent) -> Unit, modifier: Modifier = Modifier) {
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

/** The Default phone app page over Zyke Phone's tabs: the suite's large title with Back, and the page below it. Back closes it. */
@Composable
fun DefaultPhoneOverlay(viewModel: DefaultPhoneViewModel, onBack: () -> Unit) {
    val scroll = rememberScrollState()
    BackHandler(onBack = onBack)
    Box(Modifier.fillMaxSize().background(SuiteTheme.colors.paper)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll)
                .padding(top = suiteTopInset(), bottom = suiteBottomInset(), start = SuiteMetrics.gutter, end = SuiteMetrics.gutter)
        ) {
            DefaultPhoneRoute(viewModel)
        }
        SuiteTopBar(DefaultPhoneCopy.TITLE, rememberSuiteCollapse(scroll), onBack = onBack)
    }
}
