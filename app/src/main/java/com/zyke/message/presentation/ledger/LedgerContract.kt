package com.zyke.message.presentation.ledger

import com.zyke.message.domain.categories.CustomCategoryState
import com.zyke.message.domain.logo.LogoEntry
import com.zyke.message.domain.model.CustomCategory
import com.zyke.message.domain.model.MessageCategory
import com.zyke.message.domain.nickname.NamingEdits
import com.zyke.message.domain.notes.PaymentNotes

/**
 * What the person has taught the app about senders, receivers and single payments: their names, categories (built-in and their own),
 * word rules, pictures and the web addresses of pictures chosen from the web. Every sheet and page that names, files or forgets
 * something reads this one state and sends these intents.
 */
object LedgerContract {
    data class State(
        val nicknames: Map<String, String> = emptyMap(),
        /** The category chosen for a sender, receiver or payment, by [com.zyke.message.domain.categories.CategoryKey]. */
        val overrides: Map<String, MessageCategory> = emptyMap(),
        /** The categories the person made and what is filed under them. */
        val customCategories: CustomCategoryState = CustomCategoryState(),
        /** "Anything with this word" rules, by lowercase word. */
        val wordRules: Map<String, MessageCategory> = emptyMap(),
        /** Keys that have a picture the person chose. */
        val pictureKeys: Set<String> = emptySet(),
        /** The person's own note and tags, by [com.zyke.message.domain.categories.CategoryKey.messageKey]. */
        val paymentNotes: Map<String, PaymentNotes> = emptyMap(),
        /** The shops whose picture came from the web, for "Export logo list". */
        val logoEntries: List<LogoEntry> = emptyList(),
        /** The answer to the last [Intent.SaveCategory], until [Intent.CategorySaveHandled]. */
        val categorySave: CategorySave? = null
    )

    sealed interface CategorySave {
        data class Saved(val category: CustomCategory) : CategorySave
        data class Refused(val reason: String) : CategorySave
    }

    sealed interface Intent {
        /** Takes the names and / or categories of [keys] away, and offers [undoText] with an Undo that puts them back. */
        data class Clear(val keys: List<String>, val names: Boolean, val categories: Boolean, val undoText: String) : Intent

        /** Puts the keys of [receipt] back as they were (the Undo of a choice the screen made). */
        data class Undo(val receipt: NamingEdits.Receipt) : Intent

        /** Files [key] under the person's own category [id]; null takes it away. */
        data class AssignCustom(val key: String, val id: String?) : Intent

        /** Sets the built-in category of many keys at once; null goes back to automatic. */
        data class SetCategories(val changes: Map<String, MessageCategory?>) : Intent

        data class SetWordRule(val token: String, val category: MessageCategory?) : Intent

        /** Deletes a word rule and offers an Undo that adds it back. */
        data class ForgetWordRule(val token: String, val category: MessageCategory) : Intent

        /** Gives [toKey] its own copy of [fromKey]'s picture. */
        data class CopyPicture(val fromKey: String, val toKey: String) : Intent
        data class RemovePicture(val key: String) : Intent

        /** A picture chosen from the web at [address] was kept for [name]; no address (or one that is not clean) forgets the entry instead. */
        data class RecordLogo(val name: String, val address: String?) : Intent
        data class ForgetLogo(val name: String) : Intent

        /** Keeps the note on a payment (the tags stay). */
        data class SaveNote(val key: String, val note: String) : Intent
        data class AddTag(val key: String, val tag: String) : Intent

        /** Removes a tag and offers an Undo that puts it back. */
        data class RemoveTag(val key: String, val tag: String) : Intent

        /** Makes a category ([existing] null) or changes one; the answer is in [State.categorySave]. */
        data class SaveCategory(val existing: CustomCategory?, val name: String, val emoji: String?, val colourIndex: Int) : Intent
        data object CategorySaveHandled : Intent

        /** Deletes one of the person's own categories (what was filed under it goes back to automatic) and offers an Undo. */
        data class DeleteCategory(val id: String) : Intent
    }

    sealed interface Effect {
        /** A message with one action for the person to take or ignore; shown once, by the app shell. */
        data class Offer(
            val message: String,
            val actionLabel: String,
            /** An Undo replaces whatever offer is showing and gives the tap feedback; a suggestion queues behind it. */
            val isUndo: Boolean,
            val action: () -> Unit
        ) : Effect
    }
}
