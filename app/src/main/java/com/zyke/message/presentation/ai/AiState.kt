package com.zyke.message.presentation.ai

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.domain.ai.AiAvailability
import com.zyke.message.domain.ai.AiFeature

/** The on-device AI's view model, provided by MainActivity so no composable reaches the container. Nothing is asked of the model by reading it. */
val LocalAi = staticCompositionLocalOf<AiViewModel> { error("MainActivity provides the AI view model") }

/** The Ask Zyke chat, provided by MainActivity: held in memory for this run of the app and never saved. */
val LocalAskChat = staticCompositionLocalOf<AskChatViewModel> { error("MainActivity provides the Ask Zyke chat") }

/** The AI's state, for a surface that only reads it. */
@Composable
internal fun rememberAiState(): AiContract.State {
    val state by LocalAi.current.state.collectAsStateWithLifecycle()
    return state
}

/** Whether a surface of [feature] should be on screen: it is switched on, this is not Demo mode and the phone can do it at all. */
@Composable
internal fun rememberAiVisible(feature: AiFeature): Boolean = rememberAiState().visible(feature)

/** Whether a tap on an AI button can be answered now: the model is ready, or it answered recently (see ModelWatch). */
@Composable
internal fun rememberAiReady(): Boolean = rememberAiState().ready

/** One short word for where the model is, for the Settings row. */
internal fun availabilityLabel(availability: AiAvailability): String = when (availability) {
    AiAvailability.Unsupported -> "not supported here"
    AiAvailability.NeedsDownload -> "model not downloaded"
    is AiAvailability.Downloading -> "downloading"
    AiAvailability.Ready -> "ready"
    AiAvailability.Busy -> "busy"
    is AiAvailability.Failed -> "needs a look"
}
