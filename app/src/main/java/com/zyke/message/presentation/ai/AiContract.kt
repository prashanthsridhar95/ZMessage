package com.zyke.message.presentation.ai

import com.zyke.message.domain.ai.AiAvailability
import com.zyke.message.domain.ai.AiCategory
import com.zyke.message.domain.ai.AiContext
import com.zyke.message.domain.ai.AiDiagnostics
import com.zyke.message.domain.ai.AiFailure
import com.zyke.message.domain.ai.AiFeature
import com.zyke.message.domain.ai.AiGate
import com.zyke.message.domain.ai.AiSettings
import com.zyke.message.domain.ai.BatchItem
import com.zyke.message.domain.ai.BatchProgress
import com.zyke.message.domain.ai.MonthFacts
import com.zyke.message.domain.ai.ModelReport
import com.zyke.message.domain.ai.UnusualFacts
import com.zyke.message.domain.ai.Understanding
import com.zyke.message.domain.ai.WhyFacts
import com.zyke.message.domain.model.ClassifiedMessage
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The on-device AI as the screens see it: the model's state and the person's switches, and the answers to what was asked, for every
 * surface (Ask Zyke has its own, [AskChatContract]). Everything here is held in memory only. A surface asks only when the person taps
 * (the digest line is prepared quietly while the app is open), and nothing is asked in Demo mode.
 */
object AiContract {
    /** What one "ask the AI" block is doing; absent from [State.answers] it has not been asked. */
    sealed interface Answer {
        /** Dismissed by the person ("Not this one", or the suggestion was used): the stored answer is not offered again here. */
        data object Idle : Answer
        data object Thinking : Answer
        data class Done(val text: String) : Answer
        data class Problem(val text: String) : Answer
    }

    /** A sentence-sized request of the AI, with the key that names its block on screen. */
    sealed interface Phrase {
        val key: String

        data class Name(val raw: String) : Phrase { override val key: String get() = "name|$raw" }
        data class Explain(val messageId: Long, val sender: String, val body: String) : Phrase { override val key: String get() = "explain|$messageId" }
        data class Why(val facts: WhyFacts) : Phrase { override val key: String get() = "why|${facts.key}" }
        data class Unusual(val facts: UnusualFacts) : Phrase { override val key: String get() = "unusual|${facts.key}" }
    }

    /** The category idea for one payee: asked, asking, and what came back. */
    data class Idea(val busy: Boolean = false, val asked: Boolean = false, val category: AiCategory? = null)

    /** The settings page's "Try it" box. */
    data class TryIt(val busy: Boolean = false, val answer: String? = null)

    data class State(
        val demo: Boolean = false,
        val lite: Boolean = false,
        /** The model gave a real answer recently (ModelWatch.worked): features run whatever the status word says. */
        val modelWorked: Boolean = false,
        val settings: AiSettings = AiSettings(),
        val availability: AiAvailability = AiAvailability.Unsupported,
        val report: ModelReport = ModelReport(),
        val diagnostics: AiDiagnostics = AiDiagnostics(),
        /** How many suggestions are kept on this phone. */
        val kept: Int = 0,
        val batch: BatchProgress = BatchProgress(),
        /** The one-time explanation before the master switch can go on is open. */
        val explaining: Boolean = false,
        val answers: Map<String, Answer> = emptyMap(),
        val monthSentences: Map<String, String> = emptyMap(),
        val ideas: Map<String, Idea> = emptyMap(),
        val understandings: Map<Long, Understanding> = emptyMap(),
        val unusual: Map<Long, UnusualFacts> = emptyMap(),
        val tryIt: TryIt = TryIt()
    ) {
        private val context: AiContext get() = AiContext(demo = demo, lite = lite, modelWorked = modelWorked)

        /** Whether a surface of [feature] should be on screen: it is switched on, this is not Demo mode and the phone can do it at all. */
        fun visible(feature: AiFeature): Boolean = AiGate.visible(feature, settings, availability, context)

        /** Whether a tap on an AI button can be answered now: the model is ready, or it answered recently. */
        val ready: Boolean get() = availability.canGenerate || modelWorked

        /** The master switch is on and the one-time explanation was accepted. */
        val on: Boolean get() = settings.master && settings.explained

        /** Whether the digest line is prepared while the app is open: its own switch is on and this is not Demo. */
        val digestPrepOn: Boolean get() = settings.isOn(AiFeature.DIGEST) && !demo
    }

    sealed interface Intent {
        // Surfaces: one block asks, cancels, or is put away by the person.
        data class Ask(val phrase: Phrase) : Intent
        /** Stops the request of [key], if any, and forgets what it showed (also sent when the block leaves the screen). */
        data class Cancel(val key: String) : Intent
        /** "Not this one" or the suggestion was used: the block goes back to its button. */
        data class Dismiss(val key: String) : Intent
        data class MonthShown(val facts: MonthFacts) : Intent
        data class AskCategoryIdea(val payee: String) : Intent
        data class ForgetCategoryIdea(val payee: String) : Intent
        data class Understand(val messageId: Long, val sender: String, val body: String) : Intent
        data class ForgetUnderstanding(val messageId: Long) : Intent
        data class NotRight(val sender: String, val body: String) : Intent
        data class LoadUnusual(val message: ClassifiedMessage) : Intent
        data class ForgetUnusual(val messageId: Long) : Intent
        data class CheckThese(val messages: List<ClassifiedMessage>) : Intent
        data object CheckReviewPile : Intent
        data object StopChecking : Intent
        /** The app is open and the digest line is on: work out tomorrow's line (after a quiet wait, which the caller does). */
        data object PrepareDigest : Intent

        // The settings page.
        data object PageOpened : Intent
        /** The page is still open: ask the phone again if the model is downloading, and warm the model up if allowed. */
        data object Tick : Intent
        data class MasterToggled(val wanted: Boolean) : Intent
        data object ExplanationAccepted : Intent
        data object ExplanationClosed : Intent
        data class FeatureToggled(val feature: AiFeature, val on: Boolean) : Intent
        data class BatchOnlyWhileChargingChanged(val on: Boolean) : Intent
        data object Download : Intent
        data object CheckAgain : Intent
        data object ClearCache : Intent
        data class RunTryIt(val text: String) : Intent
        data object ClearTry : Intent
    }

    sealed interface Effect
}

/** Why a request did not give a suggestion, in the words the screens use. */
internal fun failureText(kind: AiFailure): String = when (kind) {
    AiFailure.BUSY, AiFailure.QUOTA -> kind.plain + ". Try again in a little while."
    AiFailure.UNAVAILABLE -> kind.plain + ". See Settings, On-device AI."
    AiFailure.TIMEOUT -> "The phone took too long to answer. Nothing was changed. Try again."
    else -> kind.plain + ". Nothing was changed."
}

/** What a block says when the model answered but the answer did not match the facts. */
internal const val REJECTED_TEXT = "The AI's answer did not match the facts, so it is not shown. Nothing was changed."

/** The messages of the review pile as the batch reads them. */
internal fun List<ClassifiedMessage>.toBatchItems(): List<BatchItem> = map { BatchItem(it.id, it.message.sender, it.message.body) }

/** When the next morning's digest goes out, so its line can be prepared: today at 8 before 8, else tomorrow. */
internal object DigestPrep {
    const val DIGEST_HOUR = 8

    fun morning(now: LocalDateTime, zone: ZoneId): Instant {
        val day = if (now.hour < DIGEST_HOUR) now.toLocalDate() else now.toLocalDate().plusDays(1)
        return day.atTime(DIGEST_HOUR, 0).atZone(zone).toInstant()
    }
}
