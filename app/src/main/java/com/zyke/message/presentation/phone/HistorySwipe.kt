package com.zyke.message.presentation.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

/** How far across the row a swipe must go before letting go acts. */
private const val COMMIT_FRACTION = 0.4f

/**
 * A row that swipes to call (right) or to message (left). It always springs back to rest: the call or the message is handed to the phone and
 * History stays as it was. A light tick marks the line where letting go acts. The same two actions are in the row's open actions, so a screen
 * reader and a switch user never need the swipe.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeToContact(onCall: () -> Unit, onMessage: () -> Unit, content: @Composable () -> Unit) {
    val haptics = rememberHaptics()
    val call by rememberUpdatedState(onCall)
    val message by rememberUpdatedState(onMessage)
    val state = rememberSwipeToDismissBoxState(
        positionalThreshold = { distance -> distance * COMMIT_FRACTION },
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> call()
                SwipeToDismissBoxValue.EndToStart -> message()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false
        }
    )
    LaunchedEffect(state) {
        snapshotFlow { state.targetValue }.distinctUntilChanged().drop(1).collect { target ->
            if (target != SwipeToDismissBoxValue.Settled) haptics.tick()
        }
    }
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val toCall = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val toMessage = state.dismissDirection == SwipeToDismissBoxValue.EndToStart
            if (toCall || toMessage) SwipeReveal(if (toCall) "Call" else "Message", if (toCall) SuiteIcons.Call else SuiteIcons.Sms, toCall)
        }
    ) {
        Box(Modifier.background(SuiteTheme.colors.tray)) { content() }
    }
}

/** What is uncovered behind the row: the action's glyph and its name on the strong wash. */
@Composable
private fun SwipeReveal(label: String, icon: Int, atStart: Boolean) {
    val colors = SuiteTheme.colors
    Box(
        Modifier.fillMaxSize().background(colors.washStrong).padding(horizontal = Spacing.xl),
        contentAlignment = if (atStart) Alignment.CenterStart else Alignment.CenterEnd
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            if (atStart) SuiteIcon(icon, tint = colors.accentInk)
            Text(label, color = colors.accentInk, style = SuiteType.label, maxLines = 1)
            if (!atStart) SuiteIcon(icon, tint = colors.accentInk)
        }
    }
}
