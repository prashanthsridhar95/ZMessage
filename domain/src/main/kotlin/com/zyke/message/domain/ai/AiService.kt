package com.zyke.message.domain.ai

import com.zyke.message.domain.model.ClassifiedMessage
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/*
 * The on-device AI as a screen's view model sees it: four small ports and the one that joins them. The data layer's `AiHub` is the
 * implementation; [NoAiService] is what a test, a preview or a process that has not wired it sees (every gate says no, every request
 * says the model is not available). Nothing here names a library or the Android framework, and nothing logs a prompt or an answer.
 */

/** Where the model stands, the person's switches, and the page-level actions of the settings page. */
interface AiModelStatus {
    /** Demo mode: the model is never built and never called; every gate says no. */
    val demo: Boolean
    val settings: StateFlow<AiSettings>
    val availability: StateFlow<AiAvailability>
    val report: StateFlow<ModelReport>
    val diagnostics: StateFlow<AiDiagnostics>

    /** How many suggestions are kept on this phone. */
    val kept: StateFlow<Int>

    fun update(change: (AiSettings) -> AiSettings)

    /** The moment as the gates see it. [charging] is read from the phone only when asked for. */
    fun aiContext(charging: Boolean = false): AiContext

    /** May [feature] run now (switched on, model ready or recently answered, not Demo). */
    fun allowed(feature: AiFeature): Boolean

    /** Should the surface of [feature] be on screen at all. */
    fun visible(feature: AiFeature): Boolean

    /** Asks the phone whether the model is there. Cheap. */
    fun refresh()

    fun download()

    /** One tiny request so the first real answer is not the one that wakes the model; gated and quiet. */
    fun warmUp()

    fun cancelWarmUp()

    /** The "Try it" box: the person's own words to the model, with only a length limit. */
    suspend fun tryIt(text: String): AiResult

    /** Forgets every suggestion, the rewritten summaries and the numbers on the settings page. */
    fun clearCache()
}

/** Features 1 and 5: what a message not understood means, a category for a payee with none, and the review-pile check. */
interface AiUnderstanding {
    val batchProgress: StateFlow<BatchProgress>

    /** What is already known about the message without asking the model; null when the model has to be asked. */
    fun knownUnderstanding(sender: String, body: String): Understanding?

    suspend fun understand(sender: String, body: String): Understanding

    /** "Not right": remembered, so the same message is not suggested again. */
    fun dismiss(sender: String, body: String)

    suspend fun categoryIdea(payee: String): AiCategory?

    fun startBatch(items: List<BatchItem>)

    fun stopBatch()
}

/** Feature 3: the model turns a question into a request from a fixed list; the figures are the app's. */
interface AiAsking {
    /** The person's own category ids to their names, for showing a grouped answer. */
    fun customNames(): Map<String, String>

    /** [previous] is the request the chat answered last, so a follow-up ("and last month?") can change part of it. */
    suspend fun ask(question: String, payees: Collection<String>, today: LocalDate, previous: AskQuery? = null): AskOutcome
}

/** Features 4 and 6 to 10: one checked sentence for facts the app worked out. Each `known...` reads the store and never asks the model. */
interface AiPhrasing {
    fun knownMonthSentence(facts: MonthFacts): String?
    suspend fun monthSentence(facts: MonthFacts): String?

    fun knownName(raw: String): String?
    suspend fun suggestName(raw: String): Phrased

    fun knownExplanation(sender: String, body: String): String?
    suspend fun explain(sender: String, body: String): Phrased

    /** Whether the explanation of this message may be asked for at all (never for a one-time code). */
    fun canExplain(message: ClassifiedMessage): Boolean

    fun knownWhy(facts: WhyFacts): String?
    suspend fun why(facts: WhyFacts): Phrased

    fun knownUnusual(facts: UnusualFacts): String?
    suspend fun unusual(facts: UnusualFacts): Phrased

    /** Prepares tomorrow's digest line while the app is open: background work, one at a time, never in lite mode. */
    fun prepareDigest(facts: DigestFacts)

    /** Reply ideas already worked out for this text, without asking the model; null when there are none. */
    fun knownReplies(sender: String, body: String): List<String>? = null

    /** Up to three checked reply ideas for a text from a person; empty when off, not eligible or nothing usable came back. */
    suspend fun replies(sender: String, body: String): List<String> = emptyList()

    /** Tidied versions of a text the person spoke, already worked out; null when there are none. */
    fun knownTidy(spoken: String): List<String>? = null

    /** Up to two checked versions of a spoken text (as typed, then shorter); empty when off or nothing usable came back. */
    suspend fun tidy(spoken: String): List<String> = emptyList()
}

/** All of it, for the one view model that fronts the AI. Small consumers depend on the port they use. */
interface AiService : AiModelStatus, AiUnderstanding, AiAsking, AiPhrasing

/** The AI of a process that has not wired one: off, unsupported, and every request refused as unavailable. */
object NoAiService : AiService {
    override val demo: Boolean = false
    override val settings: StateFlow<AiSettings> = MutableStateFlow(AiSettings())
    override val availability: StateFlow<AiAvailability> = MutableStateFlow<AiAvailability>(AiAvailability.Unsupported)
    override val report: StateFlow<ModelReport> = MutableStateFlow(ModelReport())
    override val diagnostics: StateFlow<AiDiagnostics> = MutableStateFlow(AiDiagnostics())
    override val kept: StateFlow<Int> = MutableStateFlow(0)
    override val batchProgress: StateFlow<BatchProgress> = MutableStateFlow(BatchProgress())

    private val off = Phrased.Failed(AiFailure.UNAVAILABLE)

    override fun update(change: (AiSettings) -> AiSettings) = Unit
    override fun aiContext(charging: Boolean): AiContext = AiContext(charging = charging)
    override fun allowed(feature: AiFeature): Boolean = false
    override fun visible(feature: AiFeature): Boolean = false
    override fun refresh() = Unit
    override fun download() = Unit
    override fun warmUp() = Unit
    override fun cancelWarmUp() = Unit
    override suspend fun tryIt(text: String): AiResult = AiResult.Failure(AiFailure.UNAVAILABLE)
    override fun clearCache() = Unit

    override fun knownUnderstanding(sender: String, body: String): Understanding? = null
    override suspend fun understand(sender: String, body: String): Understanding = Understanding.Failed(AiFailure.UNAVAILABLE)
    override fun dismiss(sender: String, body: String) = Unit
    override suspend fun categoryIdea(payee: String): AiCategory? = null
    override fun startBatch(items: List<BatchItem>) = Unit
    override fun stopBatch() = Unit

    override fun customNames(): Map<String, String> = emptyMap()
    override suspend fun ask(question: String, payees: Collection<String>, today: LocalDate, previous: AskQuery?): AskOutcome =
        AskOutcome.Failed(AiFailure.UNAVAILABLE)

    override fun knownMonthSentence(facts: MonthFacts): String? = null
    override suspend fun monthSentence(facts: MonthFacts): String? = null
    override fun knownName(raw: String): String? = null
    override suspend fun suggestName(raw: String): Phrased = off
    override fun knownExplanation(sender: String, body: String): String? = null
    override suspend fun explain(sender: String, body: String): Phrased = off
    override fun canExplain(message: ClassifiedMessage): Boolean = false
    override fun knownWhy(facts: WhyFacts): String? = null
    override suspend fun why(facts: WhyFacts): Phrased = off
    override fun knownUnusual(facts: UnusualFacts): String? = null
    override suspend fun unusual(facts: UnusualFacts): Phrased = off
    override fun prepareDigest(facts: DigestFacts) = Unit
}
