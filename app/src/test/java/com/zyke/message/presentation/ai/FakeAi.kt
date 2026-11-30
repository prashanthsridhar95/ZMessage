package com.zyke.message.presentation.ai

import com.zyke.message.domain.ai.AiAvailability
import com.zyke.message.domain.ai.AiCategory
import com.zyke.message.domain.ai.AiContext
import com.zyke.message.domain.ai.AiDiagnostics
import com.zyke.message.domain.ai.AiFeature
import com.zyke.message.domain.ai.AiGate
import com.zyke.message.domain.ai.AiResult
import com.zyke.message.domain.ai.AiService
import com.zyke.message.domain.ai.AiSettings
import com.zyke.message.domain.ai.AskOutcome
import com.zyke.message.domain.ai.AskQuery
import com.zyke.message.domain.ai.BatchItem
import com.zyke.message.domain.ai.BatchProgress
import com.zyke.message.domain.ai.DigestFacts
import com.zyke.message.domain.ai.ModelReport
import com.zyke.message.domain.ai.MonthFacts
import com.zyke.message.domain.ai.NoAiService
import com.zyke.message.domain.ai.Phrased
import com.zyke.message.domain.ai.Understanding
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** An [AiService] for view model tests: the switches are real, the requests are whatever the test hands in, and every call is counted. */
internal class FakeAi(override val demo: Boolean = false, settings: AiSettings = AiSettings(), availability: AiAvailability = AiAvailability.Ready) :
    AiService by NoAiService {
    val settingsFlow = MutableStateFlow(settings)
    val availabilityFlow = MutableStateFlow(availability)
    override val settings: StateFlow<AiSettings> get() = settingsFlow
    override val availability: StateFlow<AiAvailability> get() = availabilityFlow
    override val report: StateFlow<ModelReport> = MutableStateFlow(ModelReport())
    override val diagnostics: StateFlow<AiDiagnostics> = MutableStateFlow(AiDiagnostics())
    override val kept: StateFlow<Int> = MutableStateFlow(0)
    override val batchProgress: StateFlow<BatchProgress> = MutableStateFlow(BatchProgress())

    var refreshes = 0
    var warmUps = 0
    var warmUpCancels = 0
    var batches = emptyList<List<BatchItem>>()
    var dismissed = emptyList<Pair<String, String>>()
    var digests = emptyList<DigestFacts>()
    var asks = emptyList<AskQuery?>()
    var nameRequests = 0

    /** What the next requests answer; a test that needs to hold a request open sets [hold]. */
    var name: Phrased = Phrased.Ok("Swiggy")
    var known: String? = null
    var month: String? = null
    var knownMonth: String? = null
    var idea: AiCategory? = null
    var understanding: Understanding = Understanding.NoSuggestion("none")
    var outcome: AskOutcome = AskOutcome.Refused("no")
    var tried: AiResult = AiResult.Text("Hello there friend now", 1500)
    var hold: CompletableDeferred<Unit>? = null

    override fun update(change: (AiSettings) -> AiSettings) { settingsFlow.value = change(settingsFlow.value) }
    override fun aiContext(charging: Boolean): AiContext = AiContext(demo = demo, charging = charging)
    override fun allowed(feature: AiFeature): Boolean = AiGate.allowed(feature, settingsFlow.value, availabilityFlow.value, aiContext())
    override fun visible(feature: AiFeature): Boolean = AiGate.visible(feature, settingsFlow.value, availabilityFlow.value, aiContext())
    override fun refresh() { refreshes += 1 }
    override fun warmUp() { warmUps += 1 }
    override fun cancelWarmUp() { warmUpCancels += 1 }
    override suspend fun tryIt(text: String): AiResult = tried

    override suspend fun suggestName(raw: String): Phrased {
        nameRequests += 1
        hold?.await()
        return name
    }

    override fun knownName(raw: String): String? = known
    override fun knownMonthSentence(facts: MonthFacts): String? = knownMonth
    override suspend fun monthSentence(facts: MonthFacts): String? = month
    override suspend fun categoryIdea(payee: String): AiCategory? = idea
    override suspend fun understand(sender: String, body: String): Understanding { hold?.await(); return understanding }
    override fun dismiss(sender: String, body: String) { dismissed = dismissed + (sender to body) }
    override fun startBatch(items: List<BatchItem>) { batches = batches + listOf(items) }
    override fun prepareDigest(facts: DigestFacts) { digests = digests + facts }

    override suspend fun ask(question: String, payees: Collection<String>, today: LocalDate, previous: AskQuery?): AskOutcome {
        asks = asks + previous
        hold?.await()
        return outcome
    }

    fun on(vararg features: AiFeature) {
        settingsFlow.value = AiSettings(master = true, explained = true, enabled = features.toSet())
    }
}
