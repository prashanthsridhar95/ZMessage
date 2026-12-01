package com.zyke.message.data.contacts

import android.content.Context
import android.content.SharedPreferences
import com.zyke.message.domain.contacts.ContactAccount
import com.zyke.message.domain.contacts.ContactsPreferences
import com.zyke.message.domain.contacts.ContactsSettings
import com.zyke.message.domain.contacts.NameOrder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Keeps the choices of Zyke Contacts (sort order, name format, default account) in this app's own preferences on the phone. */
class ContactsSettingsStore(context: Context) : ContactsSettings {
    private val prefs: SharedPreferences = (context.applicationContext ?: context).getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())

    override val preferences: StateFlow<ContactsPreferences> get() = state

    override fun update(change: (ContactsPreferences) -> ContactsPreferences) {
        val next = change(state.value)
        prefs.edit()
            .putString(SORT, next.sortBy.name)
            .putString(DISPLAY, next.displayAs.name)
            .putString(ACCOUNT_NAME, next.defaultAccount?.name)
            .putString(ACCOUNT_TYPE, next.defaultAccount?.type)
            .apply()
        state.value = next
    }

    override val permissionAsked: Boolean get() = prefs.getBoolean(ASKED, false)

    override fun markPermissionAsked() { prefs.edit().putBoolean(ASKED, true).apply() }

    private fun read(): ContactsPreferences {
        val type = prefs.getString(ACCOUNT_TYPE, null)
        val name = prefs.getString(ACCOUNT_NAME, null)
        return ContactsPreferences(
            sortBy = order(prefs.getString(SORT, null)),
            displayAs = order(prefs.getString(DISPLAY, null)),
            defaultAccount = if (type == null || name == null) null else ContactAccount(name, type)
        )
    }

    private fun order(stored: String?): NameOrder = NameOrder.entries.firstOrNull { it.name == stored } ?: NameOrder.GIVEN_FIRST

    private companion object {
        const val FILE = "zyke_contacts_settings"
        const val SORT = "sort_by"
        const val DISPLAY = "display_as"
        const val ACCOUNT_NAME = "account_name"
        const val ACCOUNT_TYPE = "account_type"
        const val ASKED = "permission_asked"
    }
}
