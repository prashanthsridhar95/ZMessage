package com.zyke.message.presentation.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.presentation.ai.AiContract.Answer
import com.zyke.message.presentation.ai.AiContract.Intent
import com.zyke.message.presentation.ai.AiContract.Phrase
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.theme.Spacing

/**
 * The one shape of an on-demand AI answer: a button, then "Thinking" in words with a Cancel (no spinner; the request waits its turn in the
 * single request line), then the checked text with a note on where it came from, or the reason there is none. The request is the AI view
 * model's; cancelling, leaving the screen or changing [phrase] stops it. Nothing is applied: with [onUse] the text is offered on a button
 * the person taps.
 *
 * @param phrase what is asked; its key names this block in the view model
 * @param known the checked text if it is already stored (shown at once, no request)
 * @param ready whether a request can be answered now; when not, the button is off and says why
 * @param onUse when set, the answer is a suggestion for something the person edits: the button [useLabel] gives it back to the caller
 */
@Composable
internal fun AiThinkBlock(
    phrase: Phrase,
    startLabel: String,
    known: String?,
    ready: Boolean,
    footnote: String,
    modifier: Modifier = Modifier,
    useLabel: (String) -> String = { it },
    onUse: ((String) -> Unit)? = null
) {
    val viewModel = LocalAi.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val key = phrase.key
    DisposableEffect(key) { onDispose { viewModel.onIntent(Intent.Cancel(key)) } }
    // An answer that is already stored shows at once; one the person put away stays away.
    val think = state.answers[key] ?: if (known != null) Answer.Done(known) else Answer.Idle

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        when (think) {
            Answer.Idle -> {
                AppButton(startLabel, { viewModel.onIntent(Intent.Ask(phrase)) }, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT, enabled = ready)
                if (!ready) Caption("The model is not ready yet. See Settings, On-device AI.", maxLines = 2)
            }
            Answer.Thinking -> {
                Caption("Thinking… this takes a few seconds on this phone.", maxLines = 2)
                AppButton("Cancel", { viewModel.onIntent(Intent.Cancel(key)) }, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
            }
            is Answer.Done -> {
                if (onUse == null) {
                    Text(think.text, style = MaterialTheme.typography.bodyMedium)
                } else {
                    AppButton(useLabel(think.text), { onUse(think.text); viewModel.onIntent(Intent.Dismiss(key)) }, Modifier.fillMaxWidth(), size = ButtonSize.COMPACT)
                    AppButton("Not this one", { viewModel.onIntent(Intent.Dismiss(key)) }, Modifier.fillMaxWidth(), style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
                }
                Caption(footnote, maxLines = 4)
            }
            is Answer.Problem -> {
                Caption(think.text, maxLines = 4)
                AppButton("Try again", { viewModel.onIntent(Intent.Ask(phrase)) }, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT, enabled = ready)
            }
        }
    }
}
