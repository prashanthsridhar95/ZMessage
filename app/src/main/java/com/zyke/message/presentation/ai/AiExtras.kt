package com.zyke.message.presentation.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.SuggestionChip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.zyke.message.domain.ai.AiFeature
import com.zyke.message.domain.ai.AiWhy
import com.zyke.message.domain.dashboard.MonthlySummary
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.presentation.ai.AiContract.Intent
import com.zyke.message.presentation.ai.AiContract.Phrase
import com.zyke.message.presentation.common.PrivateAmount
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.dashboard.components.InsightCard
import com.zyke.message.presentation.theme.Spacing
import java.time.ZoneId
import kotlinx.coroutines.delay

/*
 * The five on-demand surfaces added after the first five. Each is hidden unless its own switch (and the master switch) is on and the
 * phone can do it, each asks only when the person taps (except the digest line, prepared quietly while the app is open), and each
 * answer has passed its guard in :domain before it gets here. Nothing is applied without a tap on a normal button. The requests are the
 * AI view model's ([AiViewModel]); these composables draw its state and send intents.
 */

/** In the name box: "Suggest a clean name" for a messy payee. The suggestion goes into the box only when the person taps it; Save is still theirs. */
@Composable
internal fun AiNameIdea(raw: String, onPick: (String) -> Unit) {
    if (!rememberAiVisible(AiFeature.NAMES)) return
    val viewModel = LocalAi.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val phrase = Phrase.Name(raw)
    val known = remember(raw, state.kept) { viewModel.known(phrase) }
    AiThinkBlock(
        phrase = phrase,
        startLabel = "Suggest a clean name",
        known = known,
        ready = state.ready,
        footnote = "Tidied from the name in the message, on this phone. Only the name box changes, and only when you tap Save.",
        useLabel = { "Use “$it”" },
        onUse = onPick
    )
}

/** In a message's details: "Explain this message" in plain words, on request. Never for a one-time code. */
@Composable
internal fun AiExplainRow(message: ClassifiedMessage) {
    if (!rememberAiVisible(AiFeature.EXPLAIN)) return
    val viewModel = LocalAi.current
    if (!viewModel.canExplain(message)) return
    val state by viewModel.state.collectAsStateWithLifecycle()
    val phrase = Phrase.Explain(message.id, message.message.sender, message.message.body)
    val known = remember(message.id, state.kept) { viewModel.known(phrase) }
    AiThinkBlock(
        phrase = phrase,
        startLabel = "Explain this message",
        known = known,
        ready = state.ready,
        footnote = "Written by the AI on this phone. Every figure in it is in the message above. It can be wrong: the message is the truth."
    )
}

/**
 * Over the reply box of a conversation with a person: up to three short replies written on this phone, asked for once when the
 * conversation opens (the person switched "Reply ideas" on). A tap only puts the words in the box; Send is still theirs.
 */
@Composable
fun AiReplyIdeas(sender: String, body: String, onUse: (String) -> Unit) {
    if (!rememberAiVisible(AiFeature.REPLIES)) return
    val ready = rememberAiReady()
    val viewModel = LocalAi.current
    var ideas by remember(sender, body) { mutableStateOf(viewModel.knownReplies(sender, body).orEmpty()) }
    LaunchedEffect(sender, body, ready) {
        if (ideas.isEmpty() && ready) ideas = viewModel.replies(sender, body)
    }
    if (ideas.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically
    ) {
        ideas.forEach { idea ->
            SuggestionChip(
                onClick = { onUse(idea) },
                label = { Text(idea, maxLines = 1) },
                modifier = Modifier.semantics { contentDescription = "Reply idea: $idea. Puts it in the reply box" }
            )
        }
    }
}

/**
 * Over the reply box after the person dictated: the words written out as typed and a shorter version, by the AI on this phone, as chips
 * that replace what was said (to read and send). While it works, a quiet "Tidying…". When the feature cannot run, one line says why
 * instead of nothing: this phone cannot run on-device AI, or it is switched off (with a link to its settings).
 */
@Composable
fun AiTidyIdeas(spoken: String, onUse: (String) -> Unit) {
    val state = rememberAiState()
    if (state.demo) return
    if (!state.visible(AiFeature.TIDY)) {
        AiSpeechHint(unsupported = state.availability == com.zyke.message.domain.ai.AiAvailability.Unsupported)
        return
    }
    val viewModel = LocalAi.current
    var versions by remember(spoken) { mutableStateOf(viewModel.knownTidy(spoken).orEmpty()) }
    var working by remember(spoken) { mutableStateOf(false) }
    LaunchedEffect(spoken, state.ready) {
        if (versions.isEmpty() && state.ready) {
            working = true
            versions = viewModel.tidy(spoken)
            working = false
        }
    }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    if (versions.isEmpty()) {
        if (working) {
            Text(
                "Tidying what you said…", Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
                style = MaterialTheme.typography.labelMedium, color = muted, maxLines = 1
            )
        }
        return
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically
    ) {
        versions.forEachIndexed { index, version ->
            val kind = if (index == 0) "Tidied" else "Shorter"
            SuggestionChip(
                onClick = { onUse(version) },
                label = { Text("$kind: $version", maxLines = 1) },
                modifier = Modifier.semantics { contentDescription = "$kind version of what you said: $version. Puts it in the reply box" }
            )
        }
    }
}

/** Why spoken text is not tidied, in one line: the phone cannot run the model, or the feature is off (tap to open its settings). */
@Composable
private fun AiSpeechHint(unsupported: Boolean) {
    val openSettings = com.zyke.message.presentation.common.LocalOpenSettings.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val line = if (unsupported) {
        "This phone can't run on-device AI, so spoken text isn't tidied"
    } else {
        "Tidy what you say with the AI on this phone · Set up"
    }
    Text(
        line,
        Modifier.fillMaxWidth().then(
            if (unsupported) Modifier else Modifier.tappable({
                com.zyke.message.presentation.settings.SettingsDeepLink.pending = AI_SETTINGS_PAGE
                openSettings()
            }, onClickLabel = "Open On-device AI settings")
        ).padding(horizontal = Spacing.lg, vertical = Spacing.xs),
        style = MaterialTheme.typography.labelMedium, color = if (unsupported) muted else MaterialTheme.colorScheme.primary, maxLines = 2
    )
}

/** The On-device AI page of Settings, as SettingsDeepLink names it. */
private const val AI_SETTINGS_PAGE = "AI"

/** On Insights, when spending is above last month at this point: the biggest reasons, worked out by the app, and one sentence to say them. */
@Composable
internal fun WhyUpCard(summary: MonthlySummary, messages: List<ClassifiedMessage>) {
    val viewModel = LocalAi.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val facts = remember(summary, messages) { AiWhy.facts(summary, messages, ZoneId.systemDefault()) } ?: return
    val phrase = Phrase.Why(facts)
    val known = remember(facts.key, state.kept) { viewModel.known(phrase) }
    InsightCard("Why did this go up?", subtitle = "Worked out on this phone from your own figures", summary = "On-device AI") {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(facts.plain, style = MaterialTheme.typography.bodyLarge)
            facts.rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(row.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    PrivateAmount(row.shortText, Modifier.padding(start = Spacing.sm), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
            AiThinkBlock(
                phrase = phrase,
                startLabel = "Say it in a sentence",
                known = known,
                ready = state.ready,
                footnote = "By the AI on this phone. The figures above are the app's; the sentence uses no other number."
            )
        }
    }
}

/** In the review pile, under an unusually large payment: the app's own comparison, and one sentence from the AI on request. */
@Composable
internal fun AiUnusualRow(message: ClassifiedMessage) {
    if (!rememberAiVisible(AiFeature.UNUSUAL)) return
    val viewModel = LocalAi.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(message.id) { viewModel.onIntent(Intent.LoadUnusual(message)) }
    DisposableEffect(message.id) { onDispose { viewModel.onIntent(Intent.ForgetUnusual(message.id)) } }
    val shown = state.unusual[message.id]
    if (shown != null) {
        val phrase = Phrase.Unusual(shown)
        val known = remember(shown.key, state.kept) { viewModel.known(phrase) }
        Column(Modifier.fillMaxWidth().padding(top = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(shown.plain, style = MaterialTheme.typography.bodyMedium)
            AiThinkBlock(
                phrase = phrase,
                startLabel = "Say why in a sentence",
                known = known,
                ready = state.ready,
                footnote = "By the AI on this phone, from the comparison above. It does not say whether the payment is right."
            )
        }
    }
}

/**
 * While the app is open and the digest line is switched on, prepares the line for the next morning's digest, so the notification can just
 * read it. The digest is rebuilt for that morning with the same code that posts it; if anything changes before then the stored line no
 * longer matches and the digest goes out as it always did. Waits a little after the app opens so it never competes with what the person is doing.
 */
@Composable
fun AiDigestPrep() {
    val viewModel = LocalAi.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val on = state.digestPrepOn
    val ready = state.ready
    LaunchedEffect(on, ready, lifecycle) {
        if (on && ready) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                delay(PREP_DELAY_MS)
                viewModel.onIntent(Intent.PrepareDigest)
            }
        }
    }
}

private const val PREP_DELAY_MS = 20_000L
