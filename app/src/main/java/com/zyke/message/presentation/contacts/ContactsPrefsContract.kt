package com.zyke.message.presentation.contacts

import com.zyke.message.domain.contacts.ContactAccount
import com.zyke.message.domain.contacts.ContactsPreferences
import com.zyke.message.domain.contacts.NameOrder

/** Settings of Zyke Contacts: sort order, name format, the account new contacts go to, and vCard import and export. */
object ContactsPrefsContract {
    data class State(
        val preferences: ContactsPreferences = ContactsPreferences(),
        /** The accounts a contact can be saved in (the default account choice). */
        val accounts: List<ContactAccount> = emptyList(),
        val defaultAccount: ContactAccount = ContactAccount.DEVICE,
        val busy: Boolean = false
    )

    sealed interface Intent {
        data object Started : Intent
        data class SortChosen(val order: NameOrder) : Intent
        data class DisplayChosen(val order: NameOrder) : Intent
        data class AccountChosen(val account: ContactAccount) : Intent
        data object ImportTapped : Intent
        data class ImportPicked(val location: String) : Intent
        data object ExportTapped : Intent
        data class ExportPicked(val location: String) : Intent
        data object AddAccountTapped : Intent
    }

    sealed interface Effect {
        data object PickImport : Effect
        data class PickExport(val fileName: String) : Effect
        data class NeedWrite(val then: Intent) : Effect
        data class ShowMessage(val text: String) : Effect
    }

    const val EXPORT_FILE = "zyke-contacts.vcf"

    fun imported(count: Int, skipped: Int): String = when {
        count == 0 -> "No contacts found in that file"
        skipped == 0 -> "Imported ${plural(count)}"
        else -> "Imported ${plural(count)}, $skipped could not be saved"
    }

    fun exported(count: Int): String = "Exported ${plural(count)}"

    private fun plural(count: Int) = if (count == 1) "1 contact" else "$count contacts"
}
