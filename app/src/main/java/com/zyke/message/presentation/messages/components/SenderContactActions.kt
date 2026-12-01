package com.zyke.message.presentation.messages.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.zyke.message.domain.contacts.AppContacts
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.domain.demo.AppDemo
import com.zyke.message.domain.suite.AppSuiteNavigator
import com.zyke.message.domain.suite.SuiteLinks
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonStyle

/**
 * Under a message from a phone number (not a name such as `AX-HDFCBK`): "Open contact" when the number is in the phone's contacts, else "Save
 * contact". Both are links handed to the suite navigator, which shows Zyke Contacts (or the phone's own contacts app) on the tap. The lookup
 * needs the Contacts permission; without it the answer is "not found" and "Save contact" is offered. Never shown in Demo mode.
 */
@Composable
internal fun SenderContactActions(sender: String, modifier: Modifier = Modifier) {
    val actions = remember(sender) { SuiteLinks.senderActions(sender) }
    val save = actions.saveContact ?: return
    if (AppDemo.active) return
    val known by produceState<ContactSummary?>(null, sender) { value = AppContacts.findByNumber(save.number.orEmpty()) }
    val found = known
    val open = found?.let { SuiteLinks.contactById(it.id) }
    if (found != null && open != null) {
        AppButton("Open contact", { AppSuiteNavigator.open(open) }, modifier.fillMaxWidth(), style = ButtonStyle.TONAL)
    } else {
        AppButton("Save contact", { AppSuiteNavigator.open(save) }, modifier.fillMaxWidth(), style = ButtonStyle.TONAL)
    }
}
