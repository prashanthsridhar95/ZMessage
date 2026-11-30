package com.zyke.message.presentation.places

import com.zyke.message.domain.places.SpendPlace
import com.zyke.message.domain.places.SpendPlaceState
import com.zyke.message.domain.places.SpendPoint

/**
 * Spending places: what is saved and the person's choices about it (Settings, the payment's "Where", the onboarding page) and the
 * points the spending map draws. What the phone allows is asked of the [com.zyke.message.domain.places.PlacesSystem], not kept here.
 */
object PlacesContract {
    data class State(
        val places: SpendPlaceState = SpendPlaceState(),
        /** Reading texts is paused, which also stops places from being saved. */
        val readingPaused: Boolean = false,
        /** The places of payments as map points; worked out only while the map is shown. */
        val points: List<SpendPoint> = emptyList()
    )

    sealed interface Intent {
        /** The switch was turned on (after the explanation): saved, and the receiver follows. The permission steps are the screen's. */
        data object SwitchedOn : Intent
        data object SwitchedOff : Intent

        /** "Continue" on the onboarding consent page: the only thing that switches capture on there. */
        data object PromptAgreed : Intent

        /** "Not now", back or a swipe away on the onboarding page: leave it off and do not ask again. */
        data object PromptAnswered : Intent

        /** The phone refused location after the onboarding page: the switch goes back off so Settings tells the truth. */
        data object PromptRefused : Intent

        data class SetMapPictures(val on: Boolean) : Intent
        data class SetPlaceNames(val on: Boolean) : Intent
        data class SetKeepMonths(val months: Int) : Intent
        data class SetIncludeInBackup(val on: Boolean) : Intent
        data object ForgetShopChoices : Intent
        data object DeleteAll : Intent

        /** "Save places for this payee from now on" / "Don't save places for this payee". */
        data class AlwaysSaveFor(val payeeKey: String) : Intent
        data class NeverSaveFor(val payeeKey: String) : Intent

        data class RemovePlace(val key: String) : Intent

        /** Undo of [Effect.PlaceRemoved]. */
        data class RestorePlace(val place: SpendPlace) : Intent
        data class NameSpot(val spotKey: String, val name: String?) : Intent
        data object ResumeReading : Intent

        /** The text receiver is switched to follow the settings again. */
        data object FixReceiver : Intent

        /** The spending map is open: its points are worked out and kept up to date until [MapHidden]. */
        data object MapShown : Intent
        data object MapHidden : Intent
    }

    sealed interface Effect {
        /** A place was removed from a payment: say so, with Undo, which sends [Intent.RestorePlace]. */
        data class PlaceRemoved(val place: SpendPlace) : Effect
    }
}
