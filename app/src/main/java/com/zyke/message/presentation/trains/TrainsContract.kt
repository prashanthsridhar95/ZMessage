package com.zyke.message.presentation.trains

import com.zyke.message.domain.train.BookedTrain
import com.zyke.message.domain.train.ManualTrain
import com.zyke.message.domain.train.TrainLive
import com.zyke.message.domain.train.TrainLiveState

/**
 * Trains: the live status and the switches around it (Home's card and sheet, Settings), the person's own data key, and the journeys
 * the person adds by hand. One state serves all of them; the look-up in the form is the only thing that is "in progress" here.
 */
object TrainsContract {
    data class State(
        /** Live train status is on and a key is saved (the one flag everything that asks reads). */
        val liveEnabled: Boolean = false,
        val trackingEnabled: Boolean = false,
        val hasKey: Boolean = false,
        /** A mask of the saved key, never the key; empty when none is saved. */
        val maskedKey: String = "",
        /** Bumped each time a key is saved, so the field that took it can forget what was typed. */
        val keyVersion: Int = 0,
        /** How many requests went out today (Indian time). */
        val requestsToday: Int = 0,
        val live: TrainLiveState = TrainLiveState(),
        /** The journeys added by hand, soonest first. */
        val manual: List<ManualTrain> = emptyList(),
        val demo: Boolean = false,
        val lookup: Lookup = Lookup.Idle
    ) {
        /** Live status shows: switched on, or this is the demo, which makes it up. */
        val liveOn: Boolean get() = liveEnabled || demo

        /** The form may ask the live source about a journey being added. Never in the demo. */
        val canLookUp: Boolean get() = liveEnabled && !demo

        /** The live switch can be used: it needs a key (the demo needs none and has no switch), unless it is already on. */
        val canSwitchLive: Boolean get() = !demo && (hasKey || liveEnabled)
    }

    /** What the look-up in the form came to; kept only while the form is open. */
    sealed interface Lookup {
        data object Idle : Lookup
        data object Looking : Lookup
        data class Found(val live: TrainLive) : Lookup
        /** Not found, unreadable or not reachable: the journey can still be saved. */
        data object Unconfirmed : Lookup
    }

    sealed interface Intent {
        data class SetLiveEnabled(val on: Boolean) : Intent
        data class SetTrackingEnabled(val on: Boolean) : Intent

        /** Settings is showing: the day's request count is brought up to date. */
        data object SettingsShown : Intent

        /** Keep this key on the phone (it is checked first); [State.keyVersion] goes up when it was kept. */
        data class SaveKey(val raw: String) : Intent {
            /** Never the key: an intent may be written down by name, and this one carries a secret. */
            override fun toString(): String = "SaveKey"
        }
        data object ClearKey : Intent

        /** Ask the live source about [trains] now; [manual] is a tap on Refresh, which may ask again sooner. */
        data class Refresh(val trains: List<BookedTrain>, val manual: Boolean = false) : Intent

        /** Home is in front with these journeys found in texts: the alarm and the notification follow. Nothing happens in the demo. */
        data class HomeShown(val fromTexts: List<BookedTrain>) : Intent

        data class LookUp(val train: BookedTrain) : Intent
        data object ResetLookup : Intent
        data class Save(val train: ManualTrain, val added: Boolean) : Intent
        data class Remove(val train: ManualTrain) : Intent
        data class UndoRemove(val train: ManualTrain) : Intent
    }

    sealed interface Effect {
        /** A journey was saved: say so quietly. */
        data class Saved(val added: Boolean) : Effect

        /** A journey was removed: say so, with Undo, which sends [Intent.UndoRemove]. */
        data class Removed(val train: ManualTrain) : Effect
    }
}
