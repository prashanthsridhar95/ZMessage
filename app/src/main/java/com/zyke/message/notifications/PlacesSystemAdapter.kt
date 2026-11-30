package com.zyke.message.notifications

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.zyke.message.data.places.PlaceCapturer
import com.zyke.message.data.places.PlaceNamer
import com.zyke.message.domain.places.PlacesSystem

/** What the phone allows for spending places, read through [PlaceCapturer], and the names of positions, through [PlaceNamer]. */
class PlacesSystemAdapter(context: Context) : PlacesSystem {
    private val app = context.applicationContext

    override fun refreshReceiver() = LiveAlerts.refreshReceiver(app)

    override fun hasLocationPermission(): Boolean = PlaceCapturer.hasLocationPermission(app)

    override fun permissionFacts(): Pair<Boolean, Boolean> = PlaceCapturer.permissionFacts(app)

    override fun locationServicesOn(): Boolean = PlaceCapturer.locationServicesOn(app)

    override fun canHearTexts(): Boolean = ContextCompat.checkSelfPermission(app, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED

    override fun receiverOn(): Boolean =
        app.packageManager.getComponentEnabledSetting(ComponentName(app, SmsReceiver::class.java)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    override suspend fun nameOf(lat: Double, lon: Double): String? = PlaceNamer.name(app, lat, lon)
}
