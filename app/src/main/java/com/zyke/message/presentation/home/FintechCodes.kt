package com.zyke.message.presentation.home

import com.zyke.message.presentation.common.AdaptiveSheet
import com.zyke.message.presentation.theme.Spacing
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.presentation.messages.components.Caption

// ---- codes

/** Fresh one-time codes with their countdowns; opened from the code card on Home. */
@Composable
internal fun CodesSheet(state: HomeContract.State, onCopy: (Long, String) -> Unit, onDismiss: () -> Unit) {
    val now = rememberNowMillis()
    val codes = state.messages.filter {
        it.content is MessageContent.Otp && it.message.date >= now - CODE_LIST_WINDOW_MS && it.id !in state.userState.archivedIds
    }.take(CODES_SHOWN)

    AdaptiveSheet("Codes", onDismiss) {
        Column(Modifier.fillMaxWidth()) {
            if (codes.isEmpty()) {
                Caption("A code shows up here the moment it arrives.", Modifier.padding(vertical = Spacing.lg), maxLines = 2)
            }
            codes.forEach { message ->
                val otp = message.content as MessageContent.Otp
                CodeCard(
                    message, now, onCopy = { onCopy(message.id, otp.code) },
                    modifier = Modifier.padding(vertical = Spacing.sm)
                )
            }
        }
    }
}

/** Every code that has not yet run out, newest first. */
internal fun freshCodes(state: HomeContract.State, nowMillis: Long): List<ClassifiedMessage> =
    freshCodes(otpCandidates(state), nowMillis)

/** Every code not put away, newest first; the part of [freshCodes] that does not change as the seconds pass. */
internal fun otpCandidates(state: HomeContract.State): List<ClassifiedMessage> {
    val archived = state.userState.archivedIds
    return state.messages.filter { it.content is MessageContent.Otp && it.id !in archived }
}

/** Those of [candidates] still inside their lifetime at [nowMillis]. A short list, so asking every second is cheap. */
internal fun freshCodes(candidates: List<ClassifiedMessage>, nowMillis: Long): List<ClassifiedMessage> =
    candidates.filter { nowMillis - it.message.date in 0 until CODE_LIFE_WINDOW_MS }.take(MAX_FRESH_CODES)

private const val MAX_FRESH_CODES = 6

internal const val CODE_LIFE_WINDOW_MS = 10 * 60 * 1000L
private const val CODE_LIST_WINDOW_MS = 60 * 60 * 1000L
private const val CODES_SHOWN = 5
