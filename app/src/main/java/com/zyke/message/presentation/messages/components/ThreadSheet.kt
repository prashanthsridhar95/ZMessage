package com.zyke.message.presentation.messages.components

import com.zyke.message.presentation.motion.itemMotion
import com.zyke.message.presentation.theme.Spacing
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.conversation.SenderKey
import com.zyke.message.domain.conversation.Thread
import com.zyke.message.domain.messaging.ThreadRow
import com.zyke.message.domain.messaging.ThreadTimeline
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.messaging.ComposerBar
import com.zyke.message.presentation.messaging.ComposerContract
import com.zyke.message.presentation.messaging.tidyable
import com.zyke.message.presentation.messaging.SentBubble
import com.zyke.message.domain.feed.SectionId
import com.zyke.message.presentation.format.DateFormatters
import com.zyke.message.presentation.common.SenderTitle
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.messages.MessagesContract.State
import java.time.LocalDate
import java.time.ZoneId

/**
 * Everything one sender has sent, newest first, in a bottom sheet over the Inbox, with the texts this phone sent to them in time order. Tapping a
 * message opens its own detail sheet on top; closing that returns here. When opened from a message, the sheet scrolls to it. Under the list is the
 * composer (reply), shown only for a conversation with one number or sender id.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ThreadSheet(
    thread: Thread,
    state: State,
    actions: FeedActions,
    composer: ComposerContract.State,
    onComposer: (ComposerContract.Intent) -> Unit,
    onDismiss: () -> Unit
) {
    val conversation = thread.conversation
    val today = LocalDate.ofInstant(state.now, ZoneId.systemDefault())
    val listState = rememberLazyListState()
    var confirmDelete by remember { mutableStateOf(false) }

    val rows = remember(thread, state.sentTexts) {
        val keys = if (conversation.isGroup) conversation.memberSenders.map(SenderKey::of).toSet() else setOf(conversation.key)
        ThreadTimeline.build(thread.sections, ThreadTimeline.sentFor(state.sentTexts, keys), ZoneId.systemDefault()).distinctBy { it.key }
    }
    // Index of the focused message once section headers and sent texts are counted in.
    val focusIndex = remember(rows, state.focusMessageId) {
        rows.indexOfFirst { it is ThreadRow.Received && it.item.newest.id == state.focusMessageId }
    }
    LaunchedEffect(conversation.key, state.focusMessageId) {
        if (focusIndex >= 0) listState.scrollToItem(focusIndex)
    }

    // Only a conversation with one number or sender id, and plain texts, can be answered here.
    val newest = conversation.newest.message
    val replyAddress = newest.sender
    val canReply = !conversation.isGroup && !newest.isRcs && !newest.isEmail && !newest.isMms
    LaunchedEffect(conversation.key, canReply, replyAddress) {
        if (canReply) onComposer(ComposerContract.Intent.OpenThread(replyAddress))
    }
    DisposableEffect(conversation.key) { onDispose { onComposer(ComposerContract.Intent.CloseThread) } }

    // Reply ideas answer the newest text only while it is still unanswered and the box is empty.
    val answered = remember(rows, newest.date) { rows.any { it is ThreadRow.Sent && it.text.date > newest.date } }
    val showIdeas = !answered && composer.body.isEmpty() && composer.canSendHere
    val footer: (@Composable ColumnScope.() -> Unit)? = if (canReply && composer.mode == ComposerContract.Mode.THREAD) {
        {
            // Just dictated: the AI's tidied versions of what was said come first; otherwise, reply ideas for the newest text.
            val spoken = composer.tidyable
            if (spoken != null && composer.canSendHere) {
                com.zyke.message.presentation.ai.AiTidyIdeas(spoken) { onComposer(ComposerContract.Intent.UseTidy(spoken, it)) }
            } else if (showIdeas) {
                com.zyke.message.presentation.ai.AiReplyIdeas(replyAddress, newest.body) {
                    onComposer(ComposerContract.Intent.UseReply(it))
                }
            }
            ComposerBar(composer, onComposer)
        }
    } else {
        null
    }
    val menu: (@Composable RowScope.() -> Unit)? = if (state.isDefaultApp) {
        { TextButton(onClick = { confirmDelete = true }) { Text("Delete") } }
    } else {
        null
    }

    // A whole conversation is always big: it is a page, whose list scrolls by itself.
    com.zyke.message.presentation.common.AppPage(conversation.title(), onDismiss, scrollable = false, footer = footer, actions = menu) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            MerchantChip(conversation.merchant.logo, imageKey = conversation.merchant.imageKey, name = conversation.merchant.name, originalName = conversation.merchant.originalName, description = null, size = 44.dp)
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                SenderTitle(remember(conversation.key, conversation.merchant, conversation.newest.message.date) { conversation.senderLabel() })
                Caption(
                    "${DisplayFormatters.count(conversation.messages.size, "message", "messages")} · " +
                        if (conversation.isGroup) conversation.memberSenders.joinToString(", ") else conversation.address
                )
            }
        }
        HorizontalDivider(
            Modifier.padding(top = 8.dp).padding(horizontal = 8.dp),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
        )

        LazyColumn(Modifier.fillMaxWidth(), state = listState) {
            rows.forEach { row ->
                when (row) {
                    is ThreadRow.Header -> stickyHeader(key = "thread-${row.key}", contentType = "header") {
                        SectionHeader(
                            when (val id = row.id) {
                                SectionId.Pinned -> "Pinned"
                                is SectionId.Day -> DateFormatters.dayHeader(id.date, today)
                            }
                        )
                    }
                    is ThreadRow.Received -> item(key = row.key, contentType = "message") {
                        val item = row.item
                        val related = (item as? com.zyke.message.domain.feed.FeedItem.Single)?.related ?: emptyList()
                        if (conversation.isGroup) {
                            // Senders the person gave one name are one conversation; each message says which of them sent it, quietly.
                            Column(itemMotion()) {
                                MessageItem(item = item.newest, state = state, actions = actions, related = related)
                                Caption(item.newest.message.sender, Modifier.padding(start = Spacing.lg, bottom = Spacing.xs))
                            }
                        } else {
                            MessageItem(item = item.newest, state = state, actions = actions, modifier = itemMotion(), related = related)
                        }
                    }
                    is ThreadRow.Sent -> item(key = row.key, contentType = "sent") {
                        val text = row.text
                        SentBubble(
                            text = text,
                            canDelete = state.isDefaultApp,
                            onRetry = { onComposer(ComposerContract.Intent.Retry(text.id, text.address, text.body)) },
                            onCopy = { onComposer(ComposerContract.Intent.Copy(text.body)) },
                            onForward = { onComposer(ComposerContract.Intent.Forward(text.body)) },
                            onShare = { onComposer(ComposerContract.Intent.Share(text.body)) },
                            onDelete = { onComposer(ComposerContract.Intent.DeleteSent(text.id)) }
                        )
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        com.zyke.message.presentation.common.ConfirmDialog(
            title = "Delete this conversation?",
            body = "Its texts are removed from this phone. You can undo for a few seconds.",
            confirmLabel = "Delete",
            onConfirm = { confirmDelete = false; actions.onDeleteThread() },
            onDismiss = { confirmDelete = false }
        )
    }
}
