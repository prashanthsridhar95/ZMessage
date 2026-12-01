package com.zyke.message.presentation.contacts

import android.app.Activity
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.zyke.message.domain.contacts.ContactsSettings
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuitePermission
import com.zyke.message.domain.suite.SuitePermissionStates
import com.zyke.message.domain.suite.SuitePermissions

/** Reads what the phone says about a contacts permission. The rule that turns the three answers into a state is `SuitePermissions.resolve`. */
class ContactsPermissionStates(private val activity: Activity, private val settings: ContactsSettings) : SuitePermissionStates {
    override fun state(permission: SuitePermission): PermissionState {
        val granted = ContextCompat.checkSelfPermission(activity, permission.androidName) == PackageManager.PERMISSION_GRANTED
        val rationale = ActivityCompat.shouldShowRequestPermissionRationale(activity, permission.androidName)
        return SuitePermissions.resolve(granted, settings.permissionAsked, rationale)
    }
}
