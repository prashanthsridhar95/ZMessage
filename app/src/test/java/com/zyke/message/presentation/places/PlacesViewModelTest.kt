package com.zyke.message.presentation.places

import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.places.PlacesSystem
import com.zyke.message.domain.places.SpendPlace
import com.zyke.message.domain.places.SpendPlaceSettings
import com.zyke.message.domain.places.SpendPlaceState
import com.zyke.message.domain.places.SpendPlaceStore
import com.zyke.message.presentation.places.PlacesContract.Effect
import com.zyke.message.presentation.places.PlacesContract.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlacesViewModelTest {
    private class FakeSystem : PlacesSystem {
        var receiverRefreshes = 0
        override fun refreshReceiver() { receiverRefreshes += 1 }
        override fun hasLocationPermission() = true
        override fun permissionFacts() = true to true
        override fun locationServicesOn() = true
        override fun canHearTexts() = true
        override fun receiverOn() = true
        override suspend fun nameOf(lat: Double, lon: Double): String? = null
    }

    private val system = FakeSystem()
    private val repo = SpendPlaceStore()
    private val paused = MutableStateFlow(false)
    private var resumed = 0
    private val place = SpendPlace.make("m1", 12.97161, 77.59461, 20f, 1_000L)!!

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(messages: kotlinx.coroutines.flow.Flow<List<ClassifiedMessage>> = flowOf(emptyList())) = PlacesViewModel(
        repo, paused, paused.value, { resumed += 1 }, messages, system, clock = { 5_000L }, pointsContext = Dispatchers.Unconfined
    )

    @Test fun nothingIsOnUntilTheSwitchIsTurnedOn_andTheReceiverFollows() {
        val vm = viewModel()
        assertFalse(vm.state.value.places.settings.enabled)
        vm.onIntent(Intent.SwitchedOn)
        assertTrue(vm.state.value.places.settings.enabled)
        assertTrue(vm.state.value.places.settings.explained)
        vm.onIntent(Intent.SwitchedOff)
        assertFalse(vm.state.value.places.settings.enabled)
        assertEquals(2, system.receiverRefreshes)
    }

    @Test fun theOnboardingPageSwitchesCaptureOnlyOnTheConsentAndRefusalPutsItBack() {
        val vm = viewModel()
        vm.onIntent(Intent.PromptAnswered)
        assertTrue(vm.state.value.places.settings.prompted)
        assertFalse("Not now never switches anything on", vm.state.value.places.settings.enabled)
        vm.onIntent(Intent.PromptAgreed)
        assertTrue(vm.state.value.places.settings.enabled)
        assertTrue(vm.state.value.places.settings.prompted)
        vm.onIntent(Intent.PromptRefused)
        assertFalse(vm.state.value.places.settings.enabled)
        assertTrue("it is not asked again", vm.state.value.places.settings.prompted)
    }

    @Test fun theChoicesAreSaved() {
        val vm = viewModel()
        vm.onIntent(Intent.SetMapPictures(true))
        vm.onIntent(Intent.SetPlaceNames(false))
        vm.onIntent(Intent.SetIncludeInBackup(true))
        vm.onIntent(Intent.SetKeepMonths(6))
        val s = vm.state.value.places.settings
        assertTrue(s.mapPictures)
        assertFalse(s.geocodeNames)
        assertTrue(s.includeInBackup)
        assertEquals(6, s.keepMonths)
    }

    @Test fun keepingForLessDropsOlderPlacesAtOnce() {
        val old = SpendPlace.make("old", 12.0, 77.0, null, 1_000L)!!
        val fresh = SpendPlace.make("fresh", 12.0, 77.0, null, 400L * 24 * 3_600_000L)!!
        val store = SpendPlaceStore(SpendPlaceState(places = mapOf(old.key to old, fresh.key to fresh)))
        val vm = PlacesViewModel(store, paused, false, {}, flowOf(emptyList()), system, clock = { 410L * 24 * 3_600_000L }, pointsContext = Dispatchers.Unconfined)
        vm.onIntent(Intent.SetKeepMonths(3))
        assertEquals(setOf("fresh"), vm.state.value.places.places.keys)
    }

    @Test fun aPayeeIsEitherAlwaysOrNeverSaved_notBoth() {
        val vm = viewModel()
        vm.onIntent(Intent.AlwaysSaveFor("shop"))
        assertEquals(setOf("shop"), vm.state.value.places.settings.captureOverrides)
        vm.onIntent(Intent.NeverSaveFor("shop"))
        assertEquals(setOf("shop"), vm.state.value.places.settings.skipOverrides)
        assertTrue(vm.state.value.places.settings.captureOverrides.isEmpty())
        vm.onIntent(Intent.ForgetShopChoices)
        assertEquals(SpendPlaceSettings().skipOverrides, vm.state.value.places.settings.skipOverrides)
    }

    @Test fun removingAPlaceOffersUndo_andUndoBringsItBack() = runTest {
        repo.put(place)
        val vm = viewModel()
        vm.onIntent(Intent.RemovePlace(place.key))
        assertTrue(vm.state.value.places.places.isEmpty())
        val effect = vm.effects.first() as Effect.PlaceRemoved
        assertEquals(place, effect.place)
        vm.onIntent(Intent.RestorePlace(effect.place))
        assertEquals(setOf(place.key), vm.state.value.places.places.keys)
    }

    @Test fun removingAPlaceThatIsGoneSaysNothing() {
        val vm = viewModel()
        vm.onIntent(Intent.RemovePlace("none"))
        assertTrue(vm.state.value.places.places.isEmpty())
    }

    @Test fun aSpotCanBeNamed_andDeleteAllForgetsPlacesAndNames() {
        repo.put(place)
        val vm = viewModel()
        vm.onIntent(Intent.NameSpot(SpendPlace.spotKey(place.lat, place.lon), "Corner shop"))
        assertEquals("Corner shop", vm.state.value.places.names.values.single())
        vm.onIntent(Intent.DeleteAll)
        assertTrue(vm.state.value.places.places.isEmpty())
        assertTrue(vm.state.value.places.names.isEmpty())
    }

    @Test fun resumingReadingIsDoneByTheOwnerOfTheSetting_andThePausedFlagIsFollowed() {
        val vm = viewModel()
        paused.value = true
        assertTrue(vm.state.value.readingPaused)
        vm.onIntent(Intent.ResumeReading)
        assertEquals(1, resumed)
    }

    @Test fun theMapIsWorkedOutOnlyWhileItIsShown() {
        val vm = viewModel()
        assertTrue(vm.state.value.points.isEmpty())
        vm.onIntent(Intent.MapShown)
        vm.onIntent(Intent.MapShown)
        assertTrue(vm.state.value.points.isEmpty())
        vm.onIntent(Intent.MapHidden)
        assertTrue(vm.state.value.points.isEmpty())
    }
}
