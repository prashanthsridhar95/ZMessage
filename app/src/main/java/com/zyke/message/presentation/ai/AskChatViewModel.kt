package com.zyke.message.presentation.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.ai.AiAsking
import com.zyke.message.domain.ai.AiFailure
import com.zyke.message.domain.ai.AiFeature
import com.zyke.message.domain.ai.AiModelStatus
import com.zyke.message.domain.ai.AiService
import com.zyke.message.domain.ai.AskAnswer
import com.zyke.message.domain.ai.AskExecutor
import com.zyke.message.domain.ai.AskOutcome
import com.zyke.message.domain.ai.AskQuery
import com.zyke.message.domain.cycle.CycleRule
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.presentation.ai.AskChatContract.Effect
import com.zyke.message.presentation.ai.AskChatContract.Intent
import com.zyke.message.presentation.ai.AskChatContract.State
import com.zyke.message.presentation.mvi.MviViewModel
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Ask Zyke chat, held in memory for this run of the app (it survives a rotation, and the page closing) and never saved, backed up
 * or logged. The model reads each question (the request before it goes with it, so "and last month?" can change part of it); the
 * figures are worked out by [AskExecutor] from the messages. In Demo mode the chat holds made-up examples and sends nothing: the model
 * is never asked. A request is this chat's own and stops on [Intent.Stop] or [Intent.Clear].
 */
class AskChatViewModel(
    private val asking: AiAsking,
    private val status: AiModelStatus,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default
) : MviViewModel<State, Intent, Effect>(State()) {
    private var previous: AskQuery? = null
    private var job: Job? = null
    private var generation = 0
    private var nextId = 1L
    private var showingExamples = false

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.Entered -> enter(intent.demo)
            is Intent.Queue -> reduce { copy(queued = intent.question) }
            is Intent.SendQueued -> {
                val question = currentState().queued ?: return
                reduce { copy(queued = null) }
                send(question, intent.messages, intent.cycle)
            }
            is Intent.Send -> send(intent.text, intent.messages, intent.cycle)
            Intent.Stop -> stop()
            Intent.Clear -> clear()
        }
    }

    private fun enter(demo: Boolean) {
        if (demo == showingExamples) return
        clear()
        showingExamples = demo
        if (demo) reduce { copy(entries = AskExamples.build(::newId, clock.millis())) }
    }

    private fun send(text: String, messages: List<ClassifiedMessage>, cycle: CycleRule) {
        val question = text.trim()
        if (question.isEmpty() || currentState().thinking || showingExamples) return
        val mine = ++generation
        reduce { copy(entries = entries + ChatEntry.Said(newId(), clock.millis(), question), thinking = true) }
        job = viewModelScope.launch {
            try {
                val reply = answer(question, messages, cycle)
                reduce { copy(entries = entries + ChatEntry.Replied(newId(), clock.millis(), reply)) }
            } finally {
                if (mine == generation) reduce { copy(thinking = false) }
            }
        }
    }

    /** Stops the request being worked on; what was asked stays on screen. */
    private fun stop() {
        generation++
        job?.cancel()
        job = null
        reduce { copy(thinking = false) }
    }

    private fun clear() {
        stop()
        previous = null
        reduce { State() }
    }

    private fun newId(): Long = nextId++

    private suspend fun answer(question: String, messages: List<ClassifiedMessage>, cycle: CycleRule): Reply {
        if (!status.allowed(AiFeature.ASK)) return Reply.NotReady
        val zone = clock.zone
        val today = LocalDate.now(clock)
        val payees = withContext(defaultDispatcher) { AskReplies.payees(messages) }
        return when (val outcome = asking.ask(question, payees, today, previous)) {
            is AskOutcome.Understood -> {
                val query = outcome.query
                val names = asking.customNames()
                val reply = withContext(defaultDispatcher) {
                    val result = AskExecutor.run(query, messages, today, zone, cycle, names)
                    AskReplies.answer(result, AskAnswer.of(result, zone), zone)
                }
                previous = query
                reply
            }
            is AskOutcome.Refused -> Reply.NotUnderstood(outcome.reason, question)
            is AskOutcome.Failed ->
                if (outcome.kind == AiFailure.UNAVAILABLE) Reply.NotReady else Reply.Problem(failureText(outcome.kind), question)
        }
    }

    class Factory(private val ai: AiService) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = AskChatViewModel(ai, ai) as T
    }
}
