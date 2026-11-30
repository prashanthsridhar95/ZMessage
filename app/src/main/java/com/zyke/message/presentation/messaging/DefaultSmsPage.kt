package com.zyke.message.presentation.messaging

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.domain.messaging.DefaultAppCopy
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.CardHeader
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.ResponsiveRow
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messaging.DefaultSmsContract.Effect
import com.zyke.message.presentation.messaging.DefaultSmsContract.Intent
import com.zyke.message.presentation.messaging.DefaultSmsContract.State
import com.zyke.message.presentation.theme.Spacing

/** The view model of the Default messaging app page, provided by MainActivity so no composable reaches the container. */
val LocalDefaultSms = compositionLocalOf<DefaultSmsViewModel?> { null }

/** The page's body for Settings: nothing until the activity has provided the view model. */
@Composable
fun DefaultSmsContent() {
    val viewModel = LocalDefaultSms.current
    if (viewModel != null) DefaultSmsRoute(viewModel)
}

@Composable
fun DefaultSmsRoute(viewModel: DefaultSmsViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { viewModel.onIntent(Intent.RequestAnswered) }
    // Whatever the person did in the system's screen (or in Android's settings), the real answer is read again when the page is back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onIntent(Intent.Refresh) }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                Effect.LaunchRequest -> launchRequest(context, viewModel) { launcher.launch(it) }
            }
        }
    }
    DefaultSmsPage(state, viewModel::onIntent)
}

private fun launchRequest(context: Context, viewModel: DefaultSmsViewModel, launch: (android.content.Intent) -> Unit) {
    val request = DefaultSmsRequest.intent(context)
    if (request == null) viewModel.onIntent(Intent.RequestAnswered) else runCatching { launch(request) }.onFailure { viewModel.onIntent(Intent.RequestAnswered) }
}

/**
 * Stateless: [state] in, [onIntent] out. Before Zyke is the default it explains, in this order, what changes, what is given up and how to go
 * back, and only then offers the two equal buttons; nothing is requested until "Make Zyke my default" is tapped.
 */
@Composable
fun DefaultSmsPage(state: State, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        FintechCard(Modifier.fillMaxWidth()) {
            Text(if (state.demo) "Not available in Demo mode" else state.statusTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Caption(
                if (state.isDefault) "Texts arrive, are stored and are sent here." else "Another app handles your texts today.",
                Modifier.padding(top = Spacing.xs), maxLines = 2
            )
        }
        if (!state.demo) {
            if (state.isDefault) DefaultState(state, onIntent) else ChooseState(state, onIntent)
            state.notice?.let { Caption(it, maxLines = 3) }
        }
        FintechCard(Modifier.fillMaxWidth()) {
            Text(DefaultAppCopy.SWITCH_BACK_TITLE, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Caption(DefaultAppCopy.SWITCH_BACK, Modifier.padding(top = Spacing.xs), maxLines = 4)
        }
    }
}

@Composable
private fun ChooseState(state: State, onIntent: (Intent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        CardHeader("Before you choose")
        Text(DefaultAppCopy.WHAT_CHANGES, style = MaterialTheme.typography.bodyMedium)
    }
    FintechCard(Modifier.fillMaxWidth()) {
        Text("What you give up for now", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(DefaultAppCopy.WHAT_YOU_LOSE, Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.bodyMedium)
    }
    if (!state.available) {
        Caption(DefaultAppCopy.UNAVAILABLE, maxLines = 3)
    } else {
        ResponsiveRow {
            AppButton(DefaultAppCopy.MAKE, { onIntent(Intent.MakeDefault) }, Modifier.cell())
            AppButton(DefaultAppCopy.NOT_NOW, { onIntent(Intent.NotNow) }, Modifier.cell(), style = ButtonStyle.TONAL)
        }
    }
}

@Composable
private fun DefaultState(state: State, onIntent: (Intent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        CardHeader("What changed")
        Text(
            "Zyke receives and stores your incoming texts, can send and reply, and shows a notification for each one. Picture and group messages (MMS) and RCS chats are not supported yet.",
            style = MaterialTheme.typography.bodyMedium
        )
    }
    FintechCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Column(Modifier.weight(1f)) {
                Text("Show message text on lock screen", style = MaterialTheme.typography.bodyLarge)
                Caption("Off: the lock screen says only that a message arrived.", maxLines = 3)
            }
            Switch(checked = state.showTextOnLockScreen, onCheckedChange = { onIntent(Intent.SetShowTextOnLockScreen(it)) })
        }
    }
    if (state.unopenedPictures > 0) {
        FintechCard(Modifier.fillMaxWidth()) {
            Text(state.picturesWarning, style = MaterialTheme.typography.bodyMedium)
            AppButton("Got it", { onIntent(Intent.ClearPictures) }, Modifier.padding(top = Spacing.sm), style = ButtonStyle.TONAL)
        }
    }
}
