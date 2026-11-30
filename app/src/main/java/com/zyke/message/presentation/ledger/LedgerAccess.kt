package com.zyke.message.presentation.ledger

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import com.zyke.message.presentation.common.LocalAppSnackbar
import com.zyke.message.presentation.common.rememberTick
import kotlinx.coroutines.launch

/** The ledger view model, provided by MainActivity so no composable reaches the container. */
val LocalLedger = staticCompositionLocalOf<LedgerViewModel> { error("MainActivity provides the ledger view model") }

/**
 * Shows [message] with an Undo button on the app's snackbar; a newer change replaces an older one's offer rather than queueing
 * behind it. The tap is felt ([tick]) before [undo] runs.
 */
suspend fun SnackbarHostState.offerUndo(message: String, tick: () -> Unit, undo: () -> Unit) {
    currentSnackbarData?.dismiss()
    val result = showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Long)
    if (result == SnackbarResult.ActionPerformed) {
        tick()
        undo()
    }
}

/**
 * Shows what the ledger view model offers: every Undo, and the one-tap suggestions after a sender is filed ("Also file ... under
 * Food?"). Placed once in the app shell; a snackbar, so nothing blocks and it goes by itself.
 */
@Composable
fun LedgerOffersHost() {
    val ledger = LocalLedger.current
    val snackbar = LocalAppSnackbar.current
    val tick = rememberTick()
    LaunchedEffect(ledger, snackbar) {
        ledger.effects.collect { effect ->
            when (effect) {
                is LedgerContract.Effect.Offer -> launch {
                    if (effect.isUndo) {
                        snackbar.offerUndo(effect.message, tick, effect.action)
                    } else {
                        val result = snackbar.showSnackbar(effect.message, actionLabel = effect.actionLabel, duration = SnackbarDuration.Long)
                        if (result == SnackbarResult.ActionPerformed) effect.action()
                    }
                }
            }
        }
    }
}
