package com.zyke.message.presentation.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zyke.message.domain.diag.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

/*
 * The Contacts apps' last line of defence against the phone's providers. A port (the contacts provider, the call log, the calendar, the
 * inbox) may throw when a permission is taken away, a provider is missing or a database misbehaves; none of that may take the app down.
 * A flow ends quietly (the screen keeps what it had), a launch that fails is logged by class name only (never a message: it could hold a
 * name or a number) and the screen shows its empty or "gone" state. Cancellation is always passed on.
 */

/** This flow, but a failure upstream ends it instead of crashing the collector. Cancellation is rethrown. */
internal fun <T> Flow<T>.guarded(): Flow<T> = catch { error ->
    if (error is CancellationException) throw error
    AppLog.e("contacts", "a flow ended early: ${error.javaClass.simpleName}", error)
}

/** A port's flow, built and collected inside the guard: a port that throws as it is asked (not only as it emits) is an empty flow. */
internal fun <T> guardedFlow(source: () -> Flow<T>): Flow<T> = flow { emitAll(source()) }.guarded()

/** [block] on the view model's scope; whatever it throws (cancellation aside) is logged, not raised on the main thread. */
internal fun ViewModel.launchSafely(block: suspend CoroutineScope.() -> Unit): Job {
    val handler = CoroutineExceptionHandler { _, error ->
        AppLog.e("contacts", "a task failed: ${error.javaClass.simpleName}", error)
    }
    return viewModelScope.launch(handler, block = block)
}

/** The answer of [block], or [fallback] when it throws (cancellation aside). */
@Suppress("TooGenericExceptionCaught") // a provider may throw anything; none of it may reach the main thread
internal suspend fun <T> attempt(fallback: T, block: suspend () -> T): T = try {
    block()
} catch (error: CancellationException) {
    throw error
} catch (error: Exception) {
    AppLog.e("contacts", "a port failed: ${error.javaClass.simpleName}", error)
    fallback
}
