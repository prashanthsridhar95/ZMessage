package com.zyke.message.presentation.trains

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.train.BookedTrain
import com.zyke.message.domain.train.ManualTrain
import com.zyke.message.domain.train.ManualTrainRepository
import com.zyke.message.domain.train.TrainLiveSource
import com.zyke.message.domain.train.TrainLookup
import com.zyke.message.domain.trip.TripTrackingPort
import com.zyke.message.presentation.mvi.MviViewModel
import com.zyke.message.presentation.trains.TrainsContract.Effect
import com.zyke.message.presentation.trains.TrainsContract.Intent
import com.zyke.message.presentation.trains.TrainsContract.Lookup
import com.zyke.message.presentation.trains.TrainsContract.State
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * Holds what the train card, the train sheet, the form for a journey added by hand and the Settings switches and key field show, and
 * does what they ask: switch live status on or off (the alarm follows), keep or clear the person's key, ask the live source, save and
 * remove hand-made journeys (with Undo) and look a new one up. The live source asks the internet only when live status is on, with a
 * key, and never in the demo; this class adds nothing to that. The key itself never reaches the state: only a mask of it does.
 */
class TrainsViewModel(
    private val source: TrainLiveSource,
    private val manual: ManualTrainRepository,
    private val tracking: TripTrackingPort<BookedTrain>,
    private val demo: Boolean
) : MviViewModel<State, Intent, Effect>(
    State(
        liveEnabled = source.liveEnabled.value, trackingEnabled = source.trackingEnabled.value, hasKey = source.hasKey.value,
        maskedKey = if (source.hasKey.value) source.maskedKey() else "", requestsToday = source.requestsToday.value,
        live = source.live.value, manual = manual.trains.value, demo = demo
    )
) {
    init {
        follow(source.live) { copy(live = it) }
        follow(source.liveEnabled) { copy(liveEnabled = it) }
        follow(source.trackingEnabled) { copy(trackingEnabled = it) }
        follow(source.hasKey) { copy(hasKey = it, maskedKey = if (it) source.maskedKey() else "") }
        follow(source.requestsToday) { copy(requestsToday = it) }
        follow(manual.trains) { copy(manual = it) }
    }

    private fun <T> follow(flow: Flow<T>, patch: State.(T) -> State) {
        viewModelScope.launch { flow.collect { value -> reduce { patch(this, value) } } }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            is Intent.SetLiveEnabled -> {
                source.setLiveEnabled(intent.on)
                tracking.rearm()
            }
            is Intent.SetTrackingEnabled -> {
                source.setTrackingEnabled(intent.on)
                tracking.rearm()
            }
            Intent.SettingsShown -> source.syncDay()
            is Intent.SaveKey -> saveKey(intent.raw)
            Intent.ClearKey -> {
                source.clearKey()
                tracking.rearm()
            }
            is Intent.Refresh -> viewModelScope.launch { source.refresh(intent.trains, intent.manual) }
            is Intent.HomeShown -> if (!demo) tracking.onForeground(intent.fromTexts)
            is Intent.LookUp -> lookUp(intent.train)
            Intent.ResetLookup -> reduce { copy(lookup = Lookup.Idle) }
            is Intent.Save -> save(intent.train, intent.added)
            is Intent.Remove -> remove(intent.train)
            is Intent.UndoRemove -> {
                manual.save(intent.train)
                tracking.rearm()
            }
        }
    }

    private fun saveKey(raw: String) {
        if (!source.saveKey(raw)) return
        reduce { copy(maskedKey = source.maskedKey(), keyVersion = keyVersion + 1) }
        tracking.rearm()
    }

    private fun lookUp(train: BookedTrain) {
        reduce { copy(lookup = Lookup.Looking) }
        viewModelScope.launch {
            val answer = source.lookup(train)
            val result = if (answer is TrainLookup.Found) Lookup.Found(answer.live) else Lookup.Unconfirmed
            // The form may have been changed or closed while the answer was on its way: then it means nothing.
            reduce { if (lookup is Lookup.Looking) copy(lookup = result) else this }
        }
    }

    private fun save(train: ManualTrain, added: Boolean) {
        manual.save(train)
        tracking.manualSaved(train.key)
        emitEffect(Effect.Saved(added))
    }

    private fun remove(train: ManualTrain) {
        val removed = manual.remove(train.id) ?: return
        tracking.rearm()
        emitEffect(Effect.Removed(removed))
    }

    class Factory(
        private val source: TrainLiveSource,
        private val manual: ManualTrainRepository,
        private val tracking: TripTrackingPort<BookedTrain>,
        private val demo: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T = TrainsViewModel(source, manual, tracking, demo) as T
    }
}
