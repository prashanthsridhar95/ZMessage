package com.zyke.message.presentation.messages.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.ConfirmDialog
import com.zyke.message.presentation.theme.Spacing

/**
 * What a messaging app offers on one text: copy it, forward it (opens the composer with the words filled in), share it, and, only while
 * Zyke is the default messaging app, delete it (after a question, with Undo afterwards). Nothing is sent from here.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MessageTextActions(text: String, messageId: Long, canDelete: Boolean, actions: FeedActions, modifier: Modifier = Modifier) {
    var confirm by remember { mutableStateOf(false) }
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        AppButton("Copy text", { actions.onCopyText(text) }, style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
        AppButton("Forward", { actions.onForwardText(text) }, style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
        AppButton("Share", { actions.onShareText(text) }, style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
        if (canDelete) AppButton("Delete", { confirm = true }, style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
    }
    if (confirm) {
        ConfirmDialog(
            title = "Delete this message?",
            body = "It is removed from this phone. You can undo for a few seconds.",
            confirmLabel = "Delete",
            onConfirm = { confirm = false; actions.onDeleteMessage(messageId) },
            onDismiss = { confirm = false }
        )
    }
}
