package com.zyke.message.presentation.contacts

import com.zyke.message.domain.contacts.Contact
import com.zyke.message.domain.contacts.ContactAccount
import com.zyke.message.domain.contacts.ContactDraft
import com.zyke.message.domain.contacts.ContactDraftProblem
import com.zyke.message.domain.contacts.ContactEmail
import com.zyke.message.domain.contacts.ContactPhone
import com.zyke.message.domain.contacts.EmailKind
import com.zyke.message.domain.contacts.PartialDate
import com.zyke.message.domain.contacts.PhoneKind

/** The create and edit form. Everything typed lives in [State] until Save; nothing is written before. */
object ContactEditorContract {
    data class PhoneField(val number: String = "", val kind: PhoneKind = PhoneKind.MOBILE)

    data class EmailField(val address: String = "", val kind: EmailKind = EmailKind.HOME)

    data class State(
        /** Null creates a contact. */
        val id: Long? = null,
        val loading: Boolean = false,
        val given: String = "",
        val family: String = "",
        val organization: String = "",
        val note: String = "",
        val phones: List<PhoneField> = listOf(PhoneField()),
        val emails: List<EmailField> = listOf(EmailField()),
        val birthday: PartialDate? = null,
        val accounts: List<ContactAccount> = emptyList(),
        val account: ContactAccount? = null,
        val photoChosen: Boolean = false,
        val hasPhoto: Boolean = false,
        val problem: ContactDraftProblem? = null,
        val saving: Boolean = false,
        val askDiscard: Boolean = false,
        val dirty: Boolean = false,
        /** Rows the form does not show, kept so an edit never loses them. */
        val original: Contact? = null
    ) {
        val editing: Boolean get() = id != null

        fun toDraft(): ContactDraft = ContactDraft(
            id = id, givenName = given.trim(), familyName = family.trim(),
            phones = phones.filter { it.number.isNotBlank() }.map { ContactPhone(it.number.trim(), it.kind) },
            emails = emails.filter { it.address.isNotBlank() }.map { ContactEmail(it.address.trim(), it.kind) },
            organization = organization.trim().ifEmpty { null }, note = note.trim().ifEmpty { null }, birthday = birthday,
            account = if (editing) null else account
        )
    }

    sealed interface Intent {
        data class Started(val id: Long?, val number: String? = null, val name: String? = null) : Intent
        data class GivenChanged(val text: String) : Intent
        data class FamilyChanged(val text: String) : Intent
        data class OrganizationChanged(val text: String) : Intent
        data class NoteChanged(val text: String) : Intent
        data class PhoneChanged(val index: Int, val number: String) : Intent
        data class PhoneKindChanged(val index: Int, val kind: PhoneKind) : Intent
        data object PhoneAdded : Intent
        data class PhoneRemoved(val index: Int) : Intent
        data class EmailChanged(val index: Int, val address: String) : Intent
        data class EmailKindChanged(val index: Int, val kind: EmailKind) : Intent
        data object EmailAdded : Intent
        data class EmailRemoved(val index: Int) : Intent
        data class BirthdayPicked(val date: PartialDate?) : Intent
        data class AccountPicked(val account: ContactAccount) : Intent
        data object PhotoTapped : Intent
        class PhotoPicked(val image: ByteArray) : Intent
        data object SaveTapped : Intent
        data object CloseTapped : Intent
        data object DiscardConfirmed : Intent
        data object DiscardDismissed : Intent
    }

    sealed interface Effect {
        data object PickPhoto : Effect
        data class NeedWrite(val then: Intent) : Effect
        data class Saved(val id: Long) : Effect
        data object Close : Effect
        data class ShowMessage(val text: String) : Effect
    }

    fun problemText(problem: ContactDraftProblem): String = when (problem) {
        ContactDraftProblem.EMPTY -> "Add a name, a number, an email or an organisation"
        ContactDraftProblem.NUMBER_INVALID -> "One of the numbers does not look right"
        ContactDraftProblem.EMAIL_INVALID -> "One of the email addresses does not look right"
        ContactDraftProblem.TOO_MANY_ENTRIES -> "Too many numbers or emails"
    }

    const val SAVE_FAILED = "Could not save this contact"
    const val MAX_ROWS = 20

    /** The year a birthday without a year is shown with in the date picker (a leap year, so 29 February can be chosen). */
    const val YEARLESS_YEAR = 2000
}
