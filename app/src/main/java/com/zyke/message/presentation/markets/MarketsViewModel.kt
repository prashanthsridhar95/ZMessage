package com.zyke.message.presentation.markets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.markets.WatchSettings
import com.zyke.message.domain.markets.WatchSymbol
import com.zyke.message.domain.markets.WatchlistEdits
import com.zyke.message.domain.markets.WatchlistRepository
import com.zyke.message.presentation.markets.MarketsContract.Effect
import com.zyke.message.presentation.markets.MarketsContract.Intent
import com.zyke.message.presentation.markets.MarketsContract.State
import com.zyke.message.presentation.mvi.MviViewModel

/**
 * Holds the person's market watch settings and changes them as the Settings page asks. Each change is read from the list as it is
 * at that moment (so an Undo works from the list as it is when it is tapped, not as it was when the change was made); the rules of
 * what adding, removing and undoing do are in [WatchlistEdits].
 */
class MarketsViewModel(private val repository: WatchlistRepository) : MviViewModel<State, Intent, Effect>(State(repository.watch.value)) {
    init {
        follow(repository.watch) { copy(watch = it) }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.SetEnabled -> change { it.copy(enabled = intent.on) }
            is Intent.SetShowDollar -> change { it.copy(showDollar = intent.on) }
            is Intent.SetShowGold -> change { it.copy(showGold = intent.on) }
            is Intent.SetCloseSummary -> change { WatchlistEdits.closeSummary(it, intent.market, intent.on) }
            is Intent.SetCloseOffset -> change { it.copy(closeOffsetMinutes = intent.minutes) }
            is Intent.AddSymbol -> add(intent.item)
            is Intent.RemoveSymbol -> remove(intent.item)
            is Intent.UndoRemove -> change { WatchlistEdits.restored(it, intent.item, intent.index) }
            is Intent.UndoAdd -> change { WatchlistEdits.withoutSymbol(it, intent.item.symbol) }
        }
    }

    private fun change(edit: (WatchSettings) -> WatchSettings) = repository.save(edit(repository.watch.value))

    private fun add(item: WatchSymbol) {
        val changed = WatchlistEdits.added(repository.watch.value, item) ?: return
        repository.save(changed)
        emitEffect(Effect.Added(item))
    }

    private fun remove(item: WatchSymbol) {
        val now = repository.watch.value
        val changed = WatchlistEdits.removed(now, item) ?: return
        repository.save(changed)
        emitEffect(Effect.Removed(item, now.symbols.indexOf(item)))
    }

    class Factory(private val repository: WatchlistRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = MarketsViewModel(repository) as T
    }
}
