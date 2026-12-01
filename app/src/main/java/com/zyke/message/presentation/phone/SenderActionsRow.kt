package com.zyke.message.presentation.phone

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.zyke.message.domain.demo.AppDemo
import com.zyke.message.domain.dialer.CallingCodes
import com.zyke.message.domain.suite.AppSuiteNavigator
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.ResponsiveRow
import java.util.Locale

/**
 * Call and WhatsApp for the sender of a message, when the sender is a phone number (a name such as `AX-HDFCBK` offers nothing, and nothing is
 * shown in Demo mode). Each is a [com.zyke.message.domain.suite.SuiteLink] handed to the navigator on a tap: Call opens Zyke Phone's dial
 * pad with the number filled in (the person still presses Call), WhatsApp opens the chat. A number without its own country code uses the
 * country of the phone's language setting.
 */
@Composable
fun SenderActionsRow(address: String, modifier: Modifier = Modifier) {
    val actions = remember(address) { SuiteLinks.senderActions(address, CallingCodes.defaultFor(null, Locale.getDefault().country).code) }
    val dial = actions.dial
    val chat = actions.whatsApp
    if (AppDemo.active || (dial == null && chat == null)) return
    ResponsiveRow(modifier) {
        if (dial != null) AppButton("Call", { AppSuiteNavigator.open(dial) }, Modifier.cell(), style = ButtonStyle.TONAL)
        if (chat != null) AppButton("WhatsApp", { AppSuiteNavigator.open(chat) }, Modifier.cell(), style = ButtonStyle.TONAL)
    }
}
