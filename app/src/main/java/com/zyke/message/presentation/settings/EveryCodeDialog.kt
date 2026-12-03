package com.zyke.message.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.sharing.EveryCode
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.common.Text

/**
 * The warning before one person gets every code. It reads the whole risk in plain words (bank and payment codes included, and the
 * scam this is used for) and turns on only once [EveryCode.AGREE_WORD] is typed: a tap alone, or a tap someone talks the user into,
 * is never enough. [name] is who the codes would go to.
 */
@Composable
internal fun EveryCodeDialog(name: String, onAgree: () -> Unit, onDismiss: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    val agreed = EveryCode.agreed(typed)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(EveryCode.TITLE) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val who = name.ifBlank { "this person" }
                Text(
                    "Codes will go to $who.", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                EveryCode.DISCLAIMER.forEachIndexed { i, line ->
                    Text(
                        line, style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (i == 1 || i == 3) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (i == 1 || i == 3) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    )
                }
                FormField(
                    "Type ${EveryCode.AGREE_WORD} to turn this on", typed, { typed = it },
                    Modifier.fillMaxWidth(), placeholder = EveryCode.AGREE_WORD
                )
            }
        },
        confirmButton = { TextButton(onClick = onAgree, enabled = agreed) { Text("Turn on") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
