package com.zyke.message.presentation.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.ai.AiResult
import com.zyke.message.domain.ai.AiService
import com.zyke.message.domain.ai.AiUnusual
import com.zyke.message.domain.ai.DigestFacts
import com.zyke.message.domain.ai.MonthFacts
import com.zyke.message.domain.ai.ModelWatch
import com.zyke.message.domain.ai.Phrased
import com.zyke.message.domain.ai.Understanding
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.presentation.ai.AiContract.Answer
import com.zyke.message.presentation.ai.AiContract.Effect
import com.zyke.message.presentation.ai.AiContract.Idea
import com.zyke.message.presentation.ai.AiContract.Intent
import com.zyke.message.presentation.ai.AiContract.Phrase
import com.zyke.message.presentation.ai.AiContract.State
import com.zyke.message.presentation.ai.AiContract.TryIt
import com.zyke.message.presentation.mvi.MviViewModel
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What the AI surfaces read from the rest of the app. The factory fills it from the container; a test passes plain lambdas.
 * Each is called only when a surface asks (a tap, or the quiet digest preparation), never at start-up.
 */
class AiInputs(
    /** Every message, as it is now. */
    val messages: suspend () -> List<ClassifiedMessage> = { emptyList() },
    /** The messages the app did not understand, from [messages], as the review pile lists them. */
    val unclear: (List<ClassifiedMessage>, ZoneId) -> List<ClassifiedMessage> = { _, _ -> emptyList() },
    /** The facts of the digest that goes out at [Instant]; null when the morning digest is off or has nothing to say. */
    val digestFacts: suspend (Instant, ZoneId) -> DigestFacts? = { _, _ -> null }
)

/**
 * The one view model of the on-device AI: it follows the model's state and the person's switches, and does every request a surface
 * makes (a sentence, a name, a category idea, a reading of a message, the review-pile check, the settings page's own test), so no
 * composable reaches the AI itself. Requests are the screen's: a block that leaves the screen sends [Intent.Cancel] and the request
 * stops. Nothing is stored here beyond memory, nothing is asked unless an intent says so (the model's gates are in the service, and
 * every gate says no in Demo mode), and no prompt or answer is logged.
 */
class AiViewModel(
    private val ai: AiService,
    private val inputs: AiInputs = AiInputs(),
    private val clock: Clock = Clock.systemDefaultZone(),
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
) : MviViewModel<State, Intent, Effect>(initialState(ai)) {
    private val answerJobs = HashMap<String, Job>()
    private val monthJobs = HashMap<String, Job>()
    private val ideaJobs = HashMap<String, Job>()
    private val understandJobs = HashMap<Long, Job>()
    private val unusualJobs = HashMap<Long, Job>()

    init {
        follow(ai.settings) { copy(settings = it).refreshed() }
        follow(ai.availability) { copy(availability = it).refreshed() }
        follow(ai.report) { copy(report = it).refreshed() }
        follow(ai.diagnostics) { copy(diagnostics = it) }
        follow(ai.kept) { copy(kept = it) }
        follow(ai.batchProgress) { copy(batch = it).refreshed() }
    }

    /** The parts of the state that come from the moment (lite mode, a recent answer) read again. */
    private fun State.refreshed(): State {
        val now = ai.aiContext()
        return copy(demo = ai.demo, lite = now.lite, modelWorked = now.modelWorked)
    }

    /** The checked text already stored for [phrase], without asking the model. */
    fun known(phrase: Phrase): String? = when (phrase) {
        is Phrase.Name -> ai.knownName(phrase.raw)
        is Phrase.Explain -> ai.knownExplanation(phrase.sender, phrase.body)
        is Phrase.Why -> ai.knownWhy(phrase.facts)
        is Phrase.Unusual -> ai.knownUnusual(phrase.facts)
    }

    fun knownMonthSentence(facts: MonthFacts): String? = ai.knownMonthSentence(facts)

    /** What is already known about a message the app did not understand; null when the model has to be asked. */
    fun knownUnderstanding(sender: String, body: String): Understanding? = ai.knownUnderstanding(sender, body)

    /** Whether the explanation of this message may be asked for at all (never for a one-time code). */
    fun canExplain(message: ClassifiedMessage): Boolean = ai.canExplain(message)

    /** Reply ideas already worked out for a text, without asking the model. */
    fun knownReplies(sender: String, body: String): List<String>? = ai.knownReplies(sender, body)

    /** Up to three checked reply ideas; the caller's scope owns the request, so leaving the conversation cancels it. */
    suspend fun replies(sender: String, body: String): List<String> = ai.replies(sender, body)

    fun knownTidy(spoken: String): List<String>? = ai.knownTidy(spoken)

    /** Up to two checked versions of what the person said; the caller's scope owns the request. */
    suspend fun tidy(spoken: String): List<String> = ai.tidy(spoken)

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.Ask -> ask(intent.phrase)
            is Intent.Cancel -> { answerJobs.remove(intent.key)?.cancel(); reduce { copy(answers = answers - intent.key) } }
            is Intent.Dismiss -> { answerJobs.remove(intent.key)?.cancel(); reduce { copy(answers = answers + (intent.key to Answer.Idle)) } }
            is Intent.MonthShown -> monthShown(intent.facts)
            is Intent.AskCategoryIdea -> askCategoryIdea(intent.payee)
            is Intent.ForgetCategoryIdea -> { ideaJobs.remove(intent.payee)?.cancel(); reduce { copy(ideas = ideas - intent.payee) } }
            is Intent.Understand -> understand(intent)
            is Intent.ForgetUnderstanding -> { understandJobs.remove(intent.messageId)?.cancel(); reduce { copy(understandings = understandings - intent.messageId) } }
            is Intent.NotRight -> ai.dismiss(intent.sender, intent.body)
            is Intent.LoadUnusual -> loadUnusual(intent.message)
            is Intent.ForgetUnusual -> { unusualJobs.remove(intent.messageId)?.cancel(); reduce { copy(unusual = unusual - intent.messageId) } }
            is Intent.CheckThese -> startBatch { intent.messages }
            Intent.CheckReviewPile -> startBatch { inputs.unclear(inputs.messages(), ZoneId.systemDefault()) }
            Intent.StopChecking -> ai.stopBatch()
            Intent.PrepareDigest -> prepareDigest()
            Intent.PageOpened -> ai.refresh()
            Intent.Tick -> {
                if (ModelWatch.shouldPoll(ai.availability.value)) ai.refresh()
                ai.warmUp()
            }
            is Intent.MasterToggled -> masterToggled(intent.wanted)
            Intent.ExplanationAccepted -> {
                ai.update { it.copy(master = true, explained = true) }
                ai.refresh()
                reduce { copy(explaining = false) }
            }
            Intent.ExplanationClosed -> reduce { copy(explaining = false) }
            is Intent.FeatureToggled -> ai.update { it.withFeature(intent.feature, intent.on) }
            is Intent.BatchOnlyWhileChargingChanged -> ai.update { it.copy(batchOnlyWhileCharging = intent.on) }
            Intent.Download -> ai.download()
            Intent.CheckAgain -> ai.refresh()
            Intent.ClearCache -> ai.clearCache()
            is Intent.RunTryIt -> tryIt(intent.text)
            Intent.ClearTry -> reduce { copy(tryIt = TryIt()) }
        }
    }

    private fun masterToggled(wanted: Boolean) {
        when {
            !wanted -> {
                ai.cancelWarmUp()
                ai.update { it.copy(master = false) }
            }
            !currentState().settings.explained -> reduce { copy(explaining = true) }
            else -> {
                ai.update { it.copy(master = true) }
                ai.refresh()
            }
        }
    }

    private fun ask(phrase: Phrase) {
        val key = phrase.key
        if (currentState().answers[key] == Answer.Thinking) return
        reduce { copy(answers = answers + (key to Answer.Thinking)) }
        answerJobs[key]?.cancel()
        answerJobs[key] = viewModelScope.launch {
            val result = when (val phrased = request(phrase)) {
                is Phrased.Ok -> Answer.Done(phrased.text)
                is Phrased.Rejected -> Answer.Problem(REJECTED_TEXT)
                is Phrased.Failed -> Answer.Problem(failureText(phrased.kind))
            }
            reduce { copy(answers = answers + (key to result)) }
        }
    }

    private suspend fun request(phrase: Phrase): Phrased = when (phrase) {
        is Phrase.Name -> ai.suggestName(phrase.raw)
        is Phrase.Explain -> ai.explain(phrase.sender, phrase.body)
        is Phrase.Why -> ai.why(phrase.facts)
        is Phrase.Unusual -> ai.unusual(phrase.facts)
    }

    private fun monthShown(facts: MonthFacts) {
        val key = facts.key
        if (key in currentState().monthSentences || monthJobs[key]?.isActive == true) return
        val known = ai.knownMonthSentence(facts)
        if (known != null) {
            reduce { copy(monthSentences = monthSentences + (key to known)) }
            return
        }
        if (!currentState().availability.canGenerate) return
        monthJobs[key] = viewModelScope.launch {
            val sentence = ai.monthSentence(facts)
            if (sentence != null) reduce { copy(monthSentences = monthSentences + (key to sentence)) }
        }
    }

    private fun askCategoryIdea(payee: String) {
        if (currentState().ideas[payee]?.busy == true) return
        reduce { copy(ideas = ideas + (payee to Idea(busy = true))) }
        ideaJobs[payee] = viewModelScope.launch {
            val category = ai.categoryIdea(payee)
            reduce { copy(ideas = ideas + (payee to Idea(asked = true, category = category))) }
        }
    }

    private fun understand(intent: Intent.Understand) {
        val id = intent.messageId
        if (id in currentState().understandings || understandJobs[id]?.isActive == true) return
        understandJobs[id] = viewModelScope.launch {
            val result = ai.understand(intent.sender, intent.body)
            reduce { copy(understandings = understandings + (id to result)) }
        }
    }

    private fun loadUnusual(message: ClassifiedMessage) {
        val id = message.id
        if (id in currentState().unusual || unusualJobs[id]?.isActive == true) return
        unusualJobs[id] = viewModelScope.launch {
            val all = inputs.messages()
            val facts = withContext(defaultDispatcher) { AiUnusual.facts(message, all, clock.millis()) }
            if (facts != null) reduce { copy(unusual = unusual + (id to facts)) }
        }
    }

    private fun startBatch(messages: suspend () -> List<ClassifiedMessage>) {
        viewModelScope.launch {
            val items = withContext(defaultDispatcher) { messages().toBatchItems() }
            ai.startBatch(items)
        }
    }

    private fun prepareDigest() {
        viewModelScope.launch {
            val zone = clock.zone
            val morning = DigestPrep.morning(LocalDateTime.now(clock), zone)
            val facts = withContext(defaultDispatcher) { inputs.digestFacts(morning, zone) }
            if (facts != null) ai.prepareDigest(facts)
        }
    }

    private fun tryIt(text: String) {
        reduce { copy(tryIt = tryIt.copy(busy = true)) }
        viewModelScope.launch {
            val answer = when (val result = ai.tryIt(text)) {
                is AiResult.Text -> result.text.trim() + "  (%.1f s)".format(result.latencyMs / MS_PER_S)
                is AiResult.Failure -> failureText(result.kind)
            }
            reduce { copy(tryIt = TryIt(busy = false, answer = answer)) }
        }
    }

    class Factory(private val ai: AiService, private val inputs: AiInputs = AiInputs()) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = AiViewModel(ai, inputs) as T
    }

    private companion object {
        const val MS_PER_S = 1000.0

        fun initialState(ai: AiService): State {
            val now = ai.aiContext()
            return State(
                demo = ai.demo, lite = now.lite, modelWorked = now.modelWorked,
                settings = ai.settings.value, availability = ai.availability.value, report = ai.report.value,
                diagnostics = ai.diagnostics.value, kept = ai.kept.value, batch = ai.batchProgress.value
            )
        }
    }
}
