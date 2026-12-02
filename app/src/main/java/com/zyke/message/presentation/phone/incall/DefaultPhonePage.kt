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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.domain.phone.incall.DefaultPhoneCopy
import com.zyke.message.domain.phone.incall.InCallIntents
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.phone.incall.DefaultPhoneContract.Effect
import com.zyke.message.presentation.phone.incall.DefaultPhoneContract.Intent as PageIntent
import com.zyke.message.presentation.phone.incall.DefaultPhoneContract.State
import com.zyke.message.presentation.suite.SuiteAction
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteActionPair
import com.zyke.message.presentation.suite.SuiteActionStyle
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTopBar
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.suite.rememberSuiteCollapse
import com.zyke.message.presentation.suite.suiteBottomInset
import com.zyke.message.presentation.suite.suiteTopInset
import com.zyke.message.presentation.theme.Spacing

/** The view model of the Default phone app page, provided by MainActivity so no composable reaches the container. */
val LocalDefaultPhone = compositionLocalOf<DefaultPhoneViewModel?> { null }

/** Hosts a Default phone app page: collects the state, asks the system only for the effects the view model sends, and draws [page]. */
@Composable
fun DefaultPhoneRoute(
    viewModel: DefaultPhoneViewModel,
    page: @Composable (State, (PageIntent) -> Unit) -> Unit = { state, onIntent -> DefaultPhonePage(state, onIntent) }
) {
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
    page(state, viewModel::onIntent)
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
 * Stateless, in the suite's trays: [state] in, [onIntent] out. Before Zyke Phone is the default it explains, in this order, what changes, what
 * may be given up and how to go back, and only then offers the two equal buttons; nothing is requested until "Make Zyke Phone my default" is
 * tapped. The test of the call screen is always there: it shows a made-up call and touches no call.
 */
@Composable
fun DefaultPhonePage(state: State, onIntent: (PageIntent) -> Unit, modifier: Modifier = Modifier) {
    val colors = SuiteTheme.colors
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SuiteMetrics.blockGap)) {
        SuiteTray {
            Column(Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.lg), Arrangement.spacedBy(Spacing.xs)) {
                Text(if (state.demo) "Not available in Demo mode" else state.statusTitle, style = SuiteType.headline, maxLines = 3)
                Text(
                    if (state.isDefault) DefaultPhoneCopy.SUMMARY_IS else DefaultPhoneCopy.SUMMARY_NOT,
                    style = SuiteType.caption, color = colors.muted
                )
            }
        }
        if (!state.demo) {
            if (state.isDefault) DefaultState(state, onIntent) else ChooseState(state, onIntent)
        }
        state.notice?.let { Text(it, style = SuiteType.caption, color = colors.muted) }
        SuiteTray(title = DefaultPhoneCopy.TEST) {
            Column(Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.md), Arrangement.spacedBy(Spacing.md)) {
                Text(DefaultPhoneCopy.TEST_HINT, style = SuiteType.body)
                SuiteActionButton(
                    DefaultPhoneCopy.TEST, { onIntent(PageIntent.TestScreen) }, Modifier.fillMaxWidth(), style = SuiteActionStyle.Secondary
                )
            }
        }
        SuiteTray(title = DefaultPhoneCopy.SWITCH_BACK_TITLE) {
            Column(Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.md), Arrangement.spacedBy(Spacing.sm)) {
                Text(DefaultPhoneCopy.SWITCH_BACK, style = SuiteType.body)
                Text(DefaultPhoneCopy.EMERGENCY, style = SuiteType.caption, color = colors.muted)
            }
        }
    }
}

@Composable
private fun ChooseState(state: State, onIntent: (PageIntent) -> Unit) {
    SuiteTray(title = DefaultPhoneCopy.BEFORE) {
        Text(DefaultPhoneCopy.WHAT_CHANGES, Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.md), style = SuiteType.body)
    }
    SuiteTray(title = DefaultPhoneCopy.LOSE_TITLE) {
        Text(DefaultPhoneCopy.WHAT_YOU_LOSE, Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.md), style = SuiteType.body)
    }
    if (!state.available) {
        Text(DefaultPhoneCopy.UNAVAILABLE, style = SuiteType.caption, color = SuiteTheme.colors.muted)
    } else {
        SuiteActionPair(
            SuiteAction(DefaultPhoneCopy.MAKE, { onIntent(PageIntent.MakeDefault) }),
            SuiteAction(DefaultPhoneCopy.NOT_NOW, { onIntent(PageIntent.NotNow) })
        )
    }
}

@Composable
private fun DefaultState(state: State, onIntent: (PageIntent) -> Unit) {
    SuiteTray(title = DefaultPhoneCopy.CHANGED_TITLE) {
        Text(DefaultPhoneCopy.IS_BODY, Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.md), style = SuiteType.body)
    }
    if (!state.alertsOn) {
        SuiteTray(title = DefaultPhoneCopy.ALERTS_OFF_TITLE) {
            Column(Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.md), Arrangement.spacedBy(Spacing.md)) {
                Text(DefaultPhoneCopy.ALERTS_OFF_BODY, style = SuiteType.body)
                SuiteActionButton(
                    DefaultPhoneCopy.ALERTS_BUTTON, { onIntent(PageIntent.OpenAlertSettings) }, Modifier.fillMaxWidth(),
                    style = SuiteActionStyle.Secondary
                )
            }
        }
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
