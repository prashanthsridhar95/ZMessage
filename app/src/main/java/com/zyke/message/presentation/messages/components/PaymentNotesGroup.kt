package com.zyke.message.presentation.messages.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.ledger.LedgerContract.Intent
import com.zyke.message.presentation.ledger.LocalLedger
import com.zyke.message.domain.categories.CategoryKey
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.notes.PaymentNotes
import com.zyke.message.domain.notes.Tags
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.ChipOption
import com.zyke.message.presentation.common.Chips
import com.zyke.message.presentation.common.FormField
import kotlinx.coroutines.delay

private const val SAVE_DELAY_MS = 600L

/** The person's own note and tags on one payment; each change applies at once, and removing a tag can be undone. */
@Composable
internal fun PaymentNotesGroup(item: ClassifiedMessage) {
    val ledger = LocalLedger.current
    val key = CategoryKey.messageKey(item.id)
    val taught by ledger.state.collectAsState()
    val all = taught.paymentNotes
    val own = all[key] ?: PaymentNotes()
    var note by rememberSaveable(item.id) { mutableStateOf(own.note) }
    var typedTag by rememberSaveable(item.id) { mutableStateOf("") }

    // The note is saved a moment after typing stops.
    LaunchedEffect(note) {
        if (note == own.note) return@LaunchedEffect
        delay(SAVE_DELAY_MS)
        ledger.onIntent(Intent.SaveNote(key, note))
    }

    val tags = own.tags.sorted()
    val suggestions = remember(typedTag, all, tags) { Tags.suggest(typedTag, all.values.flatMap { it.tags }, tags) }
    val candidate = PaymentNotes.cleanTag(typedTag)
    val full = tags.size >= PaymentNotes.MAX_TAGS

    SettingsGroup("Note and tags") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FormField(
                "Note", note, { if (it.length <= PaymentNotes.MAX_NOTE) note = it }, placeholder = "Only you see this",
                capitalization = KeyboardCapitalization.Sentences, singleLine = false
            )
            if (tags.isNotEmpty()) {
                Chips(tags.map { ChipOption("$it  ×", true) }, onSelect = { index ->
                    ledger.onIntent(Intent.RemoveTag(key, tags[index]))
                })
            }
            FormField(
                "Add a tag", typedTag, { typedTag = it }, placeholder = if (full) "Up to ${PaymentNotes.MAX_TAGS} tags" else "trip, work, gift",
                suggestions = suggestions, capitalization = KeyboardCapitalization.None
            )
            AppButton(
                "Add tag",
                {
                    ledger.onIntent(Intent.AddTag(key, candidate!!))
                    typedTag = ""
                },
                Modifier, ButtonStyle.TEXT, ButtonSize.COMPACT, enabled = candidate != null && !full && candidate !in tags
            )
        }
    }
}
