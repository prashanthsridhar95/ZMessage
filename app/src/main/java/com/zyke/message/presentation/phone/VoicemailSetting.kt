package com.zyke.message.presentation.phone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.TelephonyManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import com.zyke.message.domain.phone.VoicemailForwarding
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.phone.PhoneContract.Intent
import com.zyke.message.presentation.suite.SuiteChip
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

/**
 * Where the voicemail number comes from: the one typed in Zyke Phone's settings, else the one the SIM gives the phone (needs Phone access,
 * which the default phone app holds). Kept in this app's private storage; nothing else is stored.
 */
internal object VoicemailNumbers {
    private const val PREFS = "zyke_voicemail"
    private const val KEY = "number"

    fun typed(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)?.takeIf { it.isNotBlank() }

    fun save(context: Context, number: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (number.isNullOrBlank()) remove(KEY) else putString(KEY, number.trim())
        }.apply()
    }

    fun fromSim(context: Context): String? {
        if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return null
        val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return null
        return try {
            telephony.voiceMailNumber?.takeIf { it.isNotBlank() }
        } catch (_: SecurityException) {
            null
        } catch (_: UnsupportedOperationException) {
            null
        }
    }

    fun current(context: Context): String? = typed(context) ?: fromSim(context)
}

/**
 * The Voicemail tray of Zyke Phone's settings. The carrier keeps the voicemail: these rows set its number, ask the carrier (with the standard
 * forwarding codes, placed like any call from Zyke Phone) to send unanswered, busy and unreachable calls there or to stop, and call it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VoicemailTray(onIntent: (Intent) -> Unit) {
    val context = LocalContext.current
    val colors = SuiteTheme.colors
    var number by remember { mutableStateOf(VoicemailNumbers.current(context)) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val usable = VoicemailForwarding.clean(number)
    SuiteTray(title = "Voicemail") {
        VoicemailRow(
            "Voicemail number",
            number ?: "Your SIM did not give one. Tap to type your carrier's voicemail number",
            onClick = { editing = true }
        )
        SuiteLedger(inset = Spacing.lg)
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text("Send calls I miss to voicemail", style = SuiteType.title, maxLines = 1)
            Text(
                "Your carrier answers calls you don't pick up, are busy on, or can't be reached for. It plays its greeting, " +
                    "asks the caller to speak after the beep, and keeps the message. Your phone shows the carrier's reply.",
                style = SuiteType.caption, color = colors.muted, maxLines = 5
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                VoicemailForwarding.turnOn(usable)?.let { code -> SuiteChip("Turn on", false, { onIntent(Intent.Call(code)) }) }
                SuiteChip("Turn off", false, { onIntent(Intent.Call(VoicemailForwarding.TURN_OFF)) })
            }
            if (usable == null) {
                Text("Add the voicemail number first to turn it on", style = SuiteType.caption, color = colors.muted, maxLines = 2)
            }
        }
        if (usable != null) {
            SuiteLedger(inset = Spacing.lg)
            VoicemailRow("Call voicemail", "Listen to your messages", onClick = { onIntent(Intent.Call(usable)) })
        }
    }
    if (editing) {
        VoicemailNumberDialog(
            start = VoicemailNumbers.typed(context) ?: number.orEmpty(),
            onSave = { typed ->
                VoicemailNumbers.save(context, typed)
                number = VoicemailNumbers.current(context)
                editing = false
            },
            onDismiss = { editing = false }
        )
    }
}

@Composable
private fun VoicemailRow(title: String, hint: String, onClick: () -> Unit) {
    val colors = SuiteTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = SuiteMetrics.tallRow).tappable(onClick, onClickLabel = title, tick = true)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = SuiteType.title, maxLines = 1)
            Text(hint, style = SuiteType.caption, color = colors.muted, maxLines = 2)
        }
        SuiteIcon(SuiteIcons.Chevron, tint = colors.muted)
    }
}

@Composable
private fun VoicemailNumberDialog(start: String, onSave: (String?) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(start) }
    val valid = text.isBlank() || VoicemailForwarding.clean(text) != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Voicemail number") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    "Your carrier's voicemail number. Leave it empty to use the one your SIM gives.",
                    style = SuiteType.caption, maxLines = 3
                )
                OutlinedTextField(
                    value = text, onValueChange = { text = it.take(VOICEMAIL_FIELD) }, singleLine = true, isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text.takeIf { it.isNotBlank() }) }, enabled = valid) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private const val VOICEMAIL_FIELD = 24
