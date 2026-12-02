package com.zyke.message.presentation.phone.incall

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.R
import com.zyke.message.domain.phone.incall.AppInCall
import com.zyke.message.domain.phone.incall.CallInfo
import com.zyke.message.domain.phone.incall.CallState
import com.zyke.message.domain.phone.incall.CallText
import com.zyke.message.domain.phone.incall.CallTimer
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.suite.SuiteExpand
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing
import kotlinx.coroutines.delay

private const val TICK_MS = 1000L
private const val RETURN_LABEL = "Return to call"

/**
 * The green "Return to call" bar at the top of Zyke Phone while a call goes on in the background (the person left the call screen with Back or
 * Home, or opened the app from the launcher): it shows the running time and one tap brings the call screen back. Nothing is shown with no call,
 * and in the Demo, which has no real calls. The same call is also in the ongoing-call notification (and the status-bar chip Android draws for it).
 */
@Composable
fun ReturnToCallBanner(modifier: Modifier = Modifier) {
    val snapshot by AppInCall.repository.snapshot.collectAsStateWithLifecycle()
    val call = snapshot.primary?.takeIf { it.isLive && it.state != CallState.Ringing }
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(call != null) {
        while (call != null) {
            now = System.currentTimeMillis()
            delay(TICK_MS)
        }
    }
    SuiteExpand(call != null, modifier) {
        if (call != null) {
            ReturnBar(call, now) { runCatching { context.startActivity(Intent(context, InCallActivity::class.java)) } }
        }
    }
}

@Composable
private fun ReturnBar(call: CallInfo, now: Long, onOpen: () -> Unit) {
    val colors = SuiteTheme.colors
    val timer = if (call.state == CallState.Active) CallTimer.format(CallTimer.elapsedSeconds(call, now)) else CallText.DIALING
    val who = CallText.title(call)
    Row(
        Modifier.fillMaxWidth().background(colors.accent).statusBarsPadding().heightIn(min = SuiteMetrics.target)
            .tappable(onOpen, onClickLabel = "$RETURN_LABEL, $who")
            .padding(horizontal = SuiteMetrics.gutter).clearAndSetSemantics { contentDescription = "$RETURN_LABEL, $who, $timer" },
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SuiteIcon(R.drawable.ic_phone_call_24, tint = colors.onAccent)
        Text(
            RETURN_LABEL, Modifier.weight(1f), style = SuiteType.label, fontWeight = FontWeight.Bold, color = colors.onAccent, maxLines = 1
        )
        Text(timer, style = SuiteType.label, color = colors.onAccent, maxLines = 1)
    }
}
