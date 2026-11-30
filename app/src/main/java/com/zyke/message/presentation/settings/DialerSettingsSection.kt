package com.zyke.message.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.zyke.message.domain.dialer.CallingCodes
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.LearnMore
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.dashboard.components.SectionCard
import com.zyke.message.presentation.dialer.CountryPickerSheet
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.settings.SettingsContract.Intent
import com.zyke.message.presentation.settings.SettingsContract.State
import com.zyke.message.presentation.theme.Spacing

/**
 * Settings, Appearance: the "Chat on WhatsApp" home-screen widget. What it does in one line, the country its number pad starts
 * on, the WhatsApp app it opens when both are installed, how to add it, and a button that asks the launcher to pin it. Stateless:
 * it draws [state] and sends [Intent]s; only whether the country list is open lives here.
 */
@Composable
internal fun DialerSettingsSection(state: State, onIntent: (Intent) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val country = remember(state.dialerCountryIso) { CallingCodes.byIso(state.dialerCountryIso) }
    val app = state.dialerApp
    SectionCard("WhatsApp dialer widget") {
        Caption("A home-screen tile that opens a number pad, then WhatsApp.", maxLines = 2)
        LearnMore(
            "Type a number, tap Open WhatsApp, and its chat opens. Zyke only hands the number to WhatsApp and never sees your chats. " +
                "The number is not saved."
        )
        Caption("COUNTRY CODE", Modifier.padding(top = Spacing.lg))
        AppButton(
            text = if (country != null) "${country.name}  ${country.plusCode}" else "Automatic (your SIM and language)",
            onClick = { picking = true },
            style = ButtonStyle.OUTLINE,
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm)
        )
        Caption("Put in front of a number typed without one. A + number keeps its own.", Modifier.padding(top = Spacing.xs), maxLines = 2)
        if (app != null) {
            Caption("OPENS IN", Modifier.padding(top = Spacing.lg))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(app.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                AppButton("Ask again", { onIntent(Intent.ForgetDialerApp) }, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
            }
        }
        Caption("HOW TO ADD", Modifier.padding(top = Spacing.lg))
        Caption("Touch and hold the home screen, choose Widgets, then Chat on WhatsApp.", maxLines = 2)
        if (state.dialerCanPin) {
            AppButton(
                text = "Pin widget to home screen",
                onClick = { onIntent(Intent.PinDialerWidget) },
                style = ButtonStyle.TONAL,
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.md)
            )
        }
    }
    if (picking) {
        CountryPickerSheet(
            selectedIso = state.dialerCountryIso.orEmpty(),
            onPick = { onIntent(Intent.SetDialerCountry(it)); picking = false },
            onDismiss = { picking = false }
        )
    }
}
