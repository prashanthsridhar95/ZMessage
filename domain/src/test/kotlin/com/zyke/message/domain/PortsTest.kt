package com.zyke.message.domain

import com.zyke.message.domain.balance.AppBalanceSender
import com.zyke.message.domain.balance.BalanceSendResult
import com.zyke.message.domain.balance.BalanceSender
import com.zyke.message.domain.balance.NoBalanceSender
import com.zyke.message.domain.dashboard.DashboardPeriod
import com.zyke.message.domain.dashboard.FlowDirection
import com.zyke.message.domain.flight.BookedFlight
import com.zyke.message.domain.flight.FlightLive
import com.zyke.message.domain.flight.NoFlightLiveSource
import com.zyke.message.domain.messaging.DefaultAppCopy
import com.zyke.message.domain.messaging.InMemoryMessagingSettings
import com.zyke.message.domain.places.AppPlaces
import com.zyke.message.domain.places.NoPlacesSystem
import com.zyke.message.domain.places.PlacesSystem
import com.zyke.message.domain.privacy.AppDataEraser
import com.zyke.message.domain.privacy.DataEraser
import com.zyke.message.domain.privacy.NoDataEraser
import com.zyke.message.domain.repository.NoInsightsFilter
import com.zyke.message.domain.repository.SavedInsightsFilter
import com.zyke.message.domain.train.NoTrainLiveSource
import com.zyke.message.domain.train.TrainLiveState
import com.zyke.message.domain.trip.AppTripTracking
import com.zyke.message.domain.trip.LiveUpdatesPort
import com.zyke.message.domain.trip.NoLiveUpdates
import com.zyke.message.domain.trip.NoTripTracking
import com.zyke.message.domain.trip.TripTrackingPort
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The ports a screen asks things of: inert until the Application installs something, and then exactly what was installed. */
class PortsTest {
    @Test
    fun theBalanceSenderSendsNothingUntilOneIsInstalled_andThenAsksIt() {
        assertEquals(BalanceSendResult.NO_PERMISSION, NoBalanceSender.send("k", "567676", "BAL"))
        assertEquals(BalanceSendResult.NO_PERMISSION, AppBalanceSender.send("k", "567676", "BAL"))
        val asked = ArrayList<String>()
        AppBalanceSender.install(BalanceSender { key, number, text -> asked += "$key|$number|$text"; BalanceSendResult.QUEUED })
        try {
            assertEquals(BalanceSendResult.QUEUED, AppBalanceSender.send("k", "567676", "BAL"))
            assertEquals(listOf("k|567676|BAL"), asked)
        } finally {
            AppBalanceSender.install(NoBalanceSender)
        }
    }

    @Test
    fun deleteAllDataDoesNothingUntilAnEraserIsInstalled() {
        NoDataEraser.eraseAll()
        AppDataEraser.eraseAll()
        var erased = 0
        AppDataEraser.install(DataEraser { erased++ })
        try {
            AppDataEraser.eraseAll()
            assertEquals(1, erased)
        } finally {
            AppDataEraser.install(NoDataEraser)
        }
    }

    @Test
    fun noPlacesSystemAllowsAndNamesNothing_andTheProcessHolderKeepsWhatWasInstalled() = runBlocking {
        assertFalse(NoPlacesSystem.hasLocationPermission())
        assertEquals(false to false, NoPlacesSystem.permissionFacts())
        assertFalse(NoPlacesSystem.locationServicesOn() || NoPlacesSystem.canHearTexts() || NoPlacesSystem.receiverOn())
        assertNull(NoPlacesSystem.nameOf(12.9, 77.6))
        assertSame(NoPlacesSystem, AppPlaces.system)
        val other = object : PlacesSystem by NoPlacesSystem {
            override fun hasLocationPermission(): Boolean = true
        }
        AppPlaces.install(other)
        try {
            assertTrue(AppPlaces.system.hasLocationPermission())
        } finally {
            AppPlaces.install(NoPlacesSystem)
        }
    }

    @Test
    fun theTripPortsAreInertUntilInstalled() {
        NoTripTracking.onForeground(emptyList())
        NoTripTracking.manualSaved("key")
        NoTripTracking.rearm()
        assertNull(NoLiveUpdates.canPost())
        assertFalse(NoLiveUpdates.lockScreenHidesContent() || NoLiveUpdates.openSettings() || NoLiveUpdates.openLockScreenSettings())
        assertSame(NoTripTracking, AppTripTracking.flights)
        assertSame(NoTripTracking, AppTripTracking.trains)
        assertSame(NoLiveUpdates, AppTripTracking.liveUpdates)

        val rearmed = ArrayList<String>()
        val flights = object : TripTrackingPort<BookedFlight> {
            override fun onForeground(fromTexts: List<BookedFlight>) = Unit
            override fun manualSaved(key: String) = Unit
            override fun rearm() { rearmed += "flights" }
        }
        val updates = object : LiveUpdatesPort by NoLiveUpdates {
            override fun canPost(): Boolean? = true
        }
        AppTripTracking.install(flights, NoTripTracking, updates)
        try {
            AppTripTracking.flights.rearm()
            assertEquals(listOf("flights"), rearmed)
            assertSame(NoTripTracking, AppTripTracking.trains)
            assertEquals(true, AppTripTracking.liveUpdates.canPost())
        } finally {
            AppTripTracking.install(NoTripTracking, NoTripTracking, NoLiveUpdates)
        }
    }

    @Test
    fun noFlightLiveSourceHasEverythingOffExceptTheLockScreenDetails() = runBlocking {
        assertEquals(FlightLive(), NoFlightLiveSource.live.value)
        assertFalse(NoFlightLiveSource.liveEnabled.value || NoFlightLiveSource.trackingEnabled.value)
        assertTrue(NoFlightLiveSource.lockScreenDetails.value)
        NoFlightLiveSource.setLiveEnabled(true)
        assertFalse("switching it on changes nothing: there is no source", NoFlightLiveSource.liveEnabled.value)
        NoFlightLiveSource.refresh(emptyList(), java.time.ZoneId.of("UTC"), manual = true)
        assertFalse(NoFlightLiveSource.live.value.loading)
    }

    @Test
    fun noTrainLiveSourceHasEverythingOff_andAKeyIsNeverAccepted() = runBlocking {
        assertEquals(TrainLiveState(), NoTrainLiveSource.live.value)
        assertFalse(NoTrainLiveSource.liveEnabled.value || NoTrainLiveSource.trackingEnabled.value || NoTrainLiveSource.hasKey.value)
        assertEquals(0, NoTrainLiveSource.requestsToday.value)
        assertFalse(NoTrainLiveSource.saveKey("abcdef"))
        assertEquals("", NoTrainLiveSource.maskedKey())
        NoTrainLiveSource.refresh(emptyList(), manual = true)
        assertFalse(NoTrainLiveSource.live.value.loading)
    }

    @Test
    fun theInMemoryMessagingSettingsStartOffAndCountPictures() {
        val repo = InMemoryMessagingSettings()
        assertFalse(repo.settings.value.showTextOnLockScreen)
        assertEquals(0, repo.settings.value.unopenedPictures)
        repo.setShowTextOnLockScreen(true)
        repo.notePictureReceived()
        repo.notePictureReceived()
        assertTrue(repo.settings.value.showTextOnLockScreen)
        assertEquals(2, repo.settings.value.unopenedPictures)
        repo.clearPictures()
        assertEquals(0, repo.settings.value.unopenedPictures)
        assertTrue("clearing the count leaves the switch alone", repo.settings.value.showTextOnLockScreen)
    }

    @Test
    fun theDefaultAppPageWordsTheCountOfUnopenedPictures() {
        assertEquals("", DefaultAppCopy.pictures(0))
        assertEquals("", DefaultAppCopy.pictures(-3))
        assertEquals("1 picture or group message could not be opened. Zyke cannot open these yet.", DefaultAppCopy.pictures(1))
        assertEquals("4 picture or group messages could not be opened. Zyke cannot open these yet.", DefaultAppCopy.pictures(4))
    }

    @Test
    fun noInsightsFilterLoadsTheDefaultChoiceAndForgetsWhatIsSaved() {
        val fresh = NoInsightsFilter.load()
        assertEquals(SavedInsightsFilter(), fresh)
        assertEquals(DashboardPeriod.THIS_MONTH, fresh.period)
        assertEquals(FlowDirection.SPENT, fresh.direction)
        NoInsightsFilter.save(fresh.copy(direction = FlowDirection.RECEIVED))
        assertEquals(FlowDirection.SPENT, NoInsightsFilter.load().direction)
    }
}
