package com.zyke.message.presentation

import androidx.compose.ui.unit.dp

/** What the app reads, why, and what it does with it, before Android asks for permission to read messages. */
@androidx.compose.runtime.Composable
internal fun SmsExplainer(onContinue: () -> Unit, onLater: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onLater,
        title = { com.zyke.message.presentation.common.Text("Why Zyke Message reads your messages") },
        text = {
            androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                com.zyke.message.presentation.common.Text("To turn bank and payment texts into a picture of your money: what you spent, what is due, and where you stand.")
                com.zyke.message.presentation.common.Text("\u2022 Everything is read and kept on this phone. Nothing is uploaded.")
                com.zyke.message.presentation.common.Text("\u2022 It never changes or deletes a message, and sends one only if you switch on sharing codes with people you trust.")
                com.zyke.message.presentation.common.Text("\u2022 You can pause reading, export your data, or delete it all from Settings at any time.")
                com.zyke.message.presentation.common.Text("Without this permission the app has nothing to show, but you can still add entries by hand.")
            }
        },
        confirmButton = {
            com.zyke.message.presentation.common.AppButton(
                "Continue", onContinue,
                style = com.zyke.message.presentation.common.ButtonStyle.TEXT,
                size = com.zyke.message.presentation.common.ButtonSize.COMPACT
            )
        },
        dismissButton = {
            com.zyke.message.presentation.common.AppButton(
                "Not now", onLater,
                style = com.zyke.message.presentation.common.ButtonStyle.TEXT,
                size = com.zyke.message.presentation.common.ButtonSize.COMPACT
            )
        }
    )
}

/** Why notification access is asked for, in plain words, before the phone's own settings page is opened. */
@androidx.compose.runtime.Composable
internal fun NotificationAccessPrompt(onOpenSettings: () -> Unit, onLater: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onLater,
        title = { com.zyke.message.presentation.common.Text("Allow notification access") },
        text = {
            com.zyke.message.presentation.common.Text(
                "Zyke Message can read notifications from your messaging app and Google Pay, so chats and UPI Lite top-ups " +
                    "are counted too. It only reads those, and nothing leaves your phone. Android asks you to allow this on " +
                    "its own settings page: switch Zyke Message on there."
            )
        },
        confirmButton = {
            com.zyke.message.presentation.common.AppButton(
                "Open settings", onOpenSettings,
                style = com.zyke.message.presentation.common.ButtonStyle.TEXT,
                size = com.zyke.message.presentation.common.ButtonSize.COMPACT
            )
        },
        dismissButton = {
            com.zyke.message.presentation.common.AppButton(
                "Not now", onLater,
                style = com.zyke.message.presentation.common.ButtonStyle.TEXT,
                size = com.zyke.message.presentation.common.ButtonSize.COMPACT
            )
        }
    )
}
