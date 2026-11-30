package com.zyke.message.presentation.places

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.places.PlacesSystem
import com.zyke.message.domain.places.SpendPlaceRepository
import com.zyke.message.domain.places.SpendPlaceSettings
import com.zyke.message.domain.places.SpendPoints
import com.zyke.message.presentation.mvi.MviViewModel
import com.zyke.message.presentation.places.PlacesContract.Effect
import com.zyke.message.presentation.places.PlacesContract.Intent
import com.zyke.message.presentation.places.PlacesContract.State
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Holds the saved places and the person's choices about them, and does what Settings, a payment's "Where" and the onboarding page
 * ask. It never asks the phone for a position (that happens only when a purchase text arrives); what the phone allows is read and
 * the receiver is kept in step through [system]. The map's points are worked out, away from the main thread, only while the map is shown.
 */
class PlacesViewModel(
    private val repository: SpendPlaceRepository,
    readingPaused: Flow<Boolean>,
    readingPausedNow: Boolean,
    private val resumeReading: () -> Unit,
    private val messages: Flow<List<ClassifiedMessage>>,
    private val system: PlacesSystem,
    private val clock: () -> Long = System::currentTimeMillis,
    private val pointsContext: CoroutineContext = Dispatchers.Default
) : MviViewModel<State, Intent, Effect>(State(places = repository.state.value, readingPaused = readingPausedNow)) {
    private var pointsJob: Job? = null

    init {
        follow(repository.state) { copy(places = it) }
        follow(readingPaused) { copy(readingPaused = it) }
    }

    override fun handleIntent(intent: Intent) {
        when (intent) {
            Intent.SwitchedOn -> {
                repository.update { it.copy(enabled = true, explained = true) }
                system.refreshReceiver()
            }
            Intent.SwitchedOff -> {
                repository.update { it.copy(enabled = false) }
                system.refreshReceiver()
            }
            Intent.PromptAgreed -> {
                // The person's own tap on Continue, after reading the consent page, is the only thing that switches capture on.
                repository.update { it.copy(enabled = true, explained = true, prompted = true) }
                system.refreshReceiver()
            }
            Intent.PromptAnswered -> repository.update { it.copy(prompted = true) }
            Intent.PromptRefused -> {
                repository.update { it.copy(enabled = false) }
                system.refreshReceiver()
            }
            is Intent.SetMapPictures -> repository.update { it.copy(mapPictures = intent.on) }
            is Intent.SetPlaceNames -> repository.update { it.copy(geocodeNames = intent.on) }
            is Intent.SetKeepMonths -> {
                repository.update { it.copy(keepMonths = intent.months) }
                repository.prune(clock())
            }
            is Intent.SetIncludeInBackup -> repository.update { it.copy(includeInBackup = intent.on) }
            Intent.ForgetShopChoices -> repository.update { it.copy(captureOverrides = emptySet(), skipOverrides = emptySet()) }
            Intent.DeleteAll -> repository.clearAll()
            is Intent.AlwaysSaveFor -> repository.update { it.withCapture(intent.payeeKey) }
            is Intent.NeverSaveFor -> repository.update { it.withSkip(intent.payeeKey) }
            is Intent.RemovePlace -> repository.remove(intent.key)?.let { emitEffect(Effect.PlaceRemoved(it)) }
            is Intent.RestorePlace -> repository.restore(intent.place)
            is Intent.NameSpot -> repository.setNickname(intent.spotKey, intent.name)
            Intent.ResumeReading -> resumeReading()
            Intent.FixReceiver -> system.refreshReceiver()
            Intent.MapShown -> showMap()
            Intent.MapHidden -> hideMap()
        }
    }

    private fun showMap() {
        if (pointsJob != null) return
        pointsJob = viewModelScope.launch {
            combine(messages, repository.state.map { it.places }.distinctUntilChanged()) { all, places -> SpendPoints.build(all, places) }
                .flowOn(pointsContext)
                .collect { points -> reduce { copy(points = points) } }
        }
    }

    private fun hideMap() {
        pointsJob?.cancel()
        pointsJob = null
        reduce { copy(points = emptyList()) }
    }

    private fun SpendPlaceSettings.withCapture(payeeKey: String) = copy(captureOverrides = captureOverrides + payeeKey, skipOverrides = skipOverrides - payeeKey)

    private fun SpendPlaceSettings.withSkip(payeeKey: String) = copy(skipOverrides = skipOverrides + payeeKey, captureOverrides = captureOverrides - payeeKey)

    class Factory(
        private val repository: SpendPlaceRepository,
        private val readingPaused: Flow<Boolean>,
        private val readingPausedNow: Boolean,
        private val resumeReading: () -> Unit,
        private val messages: Flow<List<ClassifiedMessage>>,
        private val system: PlacesSystem
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
            PlacesViewModel(repository, readingPaused, readingPausedNow, resumeReading, messages, system) as T
    }
}
