package com.zyke.message.presentation.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.zyke.message.R
import com.zyke.message.domain.model.UserCard
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.faceCard
import com.zyke.message.presentation.common.fullWidthClickable
import com.zyke.message.presentation.dashboard.components.SectionCard
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.RowTitle
import com.zyke.message.presentation.theme.Spacing

/**
 * Every card and account the app knows, those found in the messages as well as those added by hand. A found one can be
 * given its details (a name, a statement day); an added one can be edited or removed.
 */
@Composable
internal fun CardsSection(
    accounts: List<com.zyke.message.domain.accounts.AccountSummary>,
    cards: List<UserCard>,
    onSave: (UserCard) -> Unit,
    onDelete: (String) -> Unit
) {
    var editing by remember { mutableStateOf<UserCard?>(null) }
    var editingIsNew by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }

    if (accounts.isEmpty()) {
        com.zyke.message.presentation.common.EmptyState(
            "No cards or accounts yet",
            "They appear when a message mentions one, or add one by its last four digits.",
            icon = R.drawable.ic_card_24,
            actionLabel = "Add a card or account",
            onAction = { adding = true }
        )
    } else {
        SectionCard("Found and added") {
            Caption("Messages are matched to these by their last four digits", maxLines = 2)
            val editAccount = { account: com.zyke.message.domain.accounts.AccountSummary ->
                val own = account.userCard
                editingIsNew = own == null
                editing = own ?: account.faceCard().let { face ->
                    face.copy(id = java.util.UUID.randomUUID().toString())
                }
            }
            val deckCards = accounts.filter { it.isCard }
            if (deckCards.isNotEmpty()) {
                val deckState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { deckCards.size })
                com.zyke.message.presentation.common.CardDeck(
                    deckCards.map { com.zyke.message.presentation.common.DeckCard(it.key, it.faceCard()) },
                    deckState,
                    onOpen = { entry -> deckCards.firstOrNull { it.key == entry.key }?.let(editAccount) },
                    modifier = Modifier.padding(top = Spacing.md)
                )
            }
            accounts.forEach { account ->
                val own = account.userCard
                val edit = { editAccount(account) }
                Row(
                    Modifier.fillMaxWidth().fullWidthClickable(role = Role.Button, onClickLabel = "Edit ${account.title}", onClick = edit).padding(top = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        RowTitle(account.title)
                        Caption(
                            listOfNotNull(
                                "${account.kind.label} \u2022\u2022 ${account.last4}",
                                own?.statementDay?.let { "statement on day $it" }
                            ).joinToString(" \u00B7 ")
                        )
                    }
                    com.zyke.message.presentation.home.StatusPill(
                        if (own != null) "Added" else "Found",
                        if (own != null) com.zyke.message.presentation.home.Tone.GOOD else com.zyke.message.presentation.home.Tone.NEUTRAL
                    )
                    AppButton(if (own != null) "Edit" else "Add details", edit, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
                }
            }
            AppButton(
                text = "Add a card or account",
                onClick = { adding = true },
                style = ButtonStyle.OUTLINE,
                modifier = Modifier.padding(top = Spacing.md)
            )
        }
    }

    if (adding) {
        CardDialog(initial = null, onSave = { onSave(it); adding = false }, onDelete = null, onDismiss = { adding = false })
    }
    editing?.let { card ->
        CardDialog(
            initial = card,
            onSave = { onSave(it); editing = null },
            onDelete = if (editingIsNew) null else ({ onDelete(card.id); editing = null }),
            onDismiss = { editing = null }
        )
    }
}
