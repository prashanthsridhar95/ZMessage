package com.zyke.message.presentation.messages.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.conversation.Conversation
import com.zyke.message.domain.conversation.SenderDisplay
import com.zyke.message.domain.conversation.SenderLabel
import com.zyke.message.domain.model.MerchantLogo
import com.zyke.message.presentation.common.LocalBarClearance
import com.zyke.message.presentation.common.SenderTitle
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.format.displayName
import com.zyke.message.presentation.motion.itemMotion
import com.zyke.message.presentation.theme.Spacing
import java.time.LocalDate

/** The inbox grouped by sender, latest conversation first. */
@Composable
fun SendersList(
    conversations: List<Conversation>,
    today: LocalDate,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(modifier, contentPadding = PaddingValues(bottom = LocalBarClearance.current)) {
        items(conversations.distinctBy { it.key }, key = { it.key }, contentType = { "sender" }) { conversation ->
            SenderRow(conversation, today, itemMotion()) { onOpen(conversation.key) }
        }
    }
}

internal fun Conversation.title(): String =
    if (merchant.renamed || merchant.logo != MerchantLogo.PERSON) merchant.displayName else address

/** The name this conversation is shown under, and whether its header is a registered one: a name the person gave wins, a registered header shows its name alone. */
internal fun Conversation.senderLabel(): SenderLabel {
    val base = SenderDisplay.of(newest.message.sender, merchant.name.takeIf { merchant.renamed }, body = newest.message.body)
    return if (merchant.renamed || base.verified) base else SenderLabel(title(), false)
}

@Composable
private fun SenderRow(conversation: Conversation, today: LocalDate, modifier: Modifier, onClick: () -> Unit) {
    val newest = conversation.newest.message
    val stamp = remember(newest.date, today) { DisplayFormatters.listStamp(newest.date, today = today) }
    val preview = remember(newest.body) { newest.body.replace(Regex("\\s+"), " ").trim() }
    val unread = conversation.unreadCount

    MessageRow(onClick = onClick, modifier = modifier) {
        MerchantChip(conversation.merchant.logo, size = RowTile, imageKey = conversation.merchant.imageKey, name = conversation.merchant.name, originalName = conversation.merchant.originalName, description = conversation.title(), isUnread = false)
        Spacer(Modifier.width(Spacing.lg))

        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SenderTitle(remember(conversation.key, conversation.merchant, newest.date) { conversation.senderLabel() }, Modifier.weight(1f))
                Spacer(Modifier.width(Spacing.sm))
                Caption(stamp, color = if (unread > 0) MaterialTheme.colorScheme.primary else mutedColor())
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Caption(
                    text = preview,
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.secondary
                )
                if (unread > 0) {
                    Spacer(Modifier.width(Spacing.sm))
                    UnreadCount(unread)
                }
            }
            if (conversation.isGroup) {
                // Senders the person gave one name and one category are one row; the raw headers stay visible, quietly.
                val members = remember(conversation.memberSenders, conversation.isMuted) {
                    val senders = conversation.memberSenders
                    (if (conversation.isMuted) "Muted \u00B7 " else "") + DisplayFormatters.count(senders.size, "sender", "senders") + " \u00B7 " + senders.joinToString(", ")
                }
                Caption(text = members, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun UnreadCount(count: Int) {
    Box(
        Modifier
            .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onPrimary
        )
    }
}

