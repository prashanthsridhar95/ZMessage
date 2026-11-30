package com.zyke.message.presentation.markets

import com.zyke.message.domain.markets.Market
import com.zyke.message.domain.markets.WatchSettings
import com.zyke.message.domain.markets.WatchSymbol

/** Market watch in Settings: the switches, the close summaries and the person's own list of tickers, with Undo for the list. */
object MarketsContract {
    data class State(val watch: WatchSettings = WatchSettings())

    sealed interface Intent {
        data class SetEnabled(val on: Boolean) : Intent
        data class SetShowDollar(val on: Boolean) : Intent
        data class SetShowGold(val on: Boolean) : Intent

        /** The close summary of [market] on or off (the notification permission was already settled by the screen). */
        data class SetCloseSummary(val market: Market, val on: Boolean) : Intent
        data class SetCloseOffset(val minutes: Int) : Intent
        data class AddSymbol(val item: WatchSymbol) : Intent
        data class RemoveSymbol(val item: WatchSymbol) : Intent

        /** Undo of [Effect.Removed]: back where it was. */
        data class UndoRemove(val item: WatchSymbol, val index: Int) : Intent

        /** Undo of [Effect.Added]. */
        data class UndoAdd(val item: WatchSymbol) : Intent
    }

    sealed interface Effect {
        data class Removed(val item: WatchSymbol, val index: Int) : Effect
        data class Added(val item: WatchSymbol) : Effect
    }
}
