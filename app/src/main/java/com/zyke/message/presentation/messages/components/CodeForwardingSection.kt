package com.zyke.message.presentation.messages.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.domain.demo.AppDemo
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.sharing.CodeForwarding
import com.zyke.message.presentation.settings.CodeSharingContract
import com.zyke.message.presentation.settings.CodeSharingPage
import com.zyke.message.presentation.settings.LocalCodeSharing
import com.zyke.message.presentation.theme.Spacing

/**
 * "Forward future codes from <sender>" on a login code's page: a switch per trusted person, the same setting as choosing the sender for
 * them under Share codes with trusted people (one step, so switching two people quickly never loses one). Nothing is sent from here and
 * this code is not forwarded now; the next one from the sender is. A bank or payment code says it never can be. When code sharing is off,
 * or nobody is added yet, the row opens that page to set it up.
 */
@Composable
internal fun CodeForwardingSection(item: ClassifiedMessage) {
    if (AppDemo.active) return
    val viewModel = LocalCodeSharing.current
    val shared by viewModel.state.collectAsStateWithLifecycle()
    val rules = shared.rules
    val choice = remember(item, rules.sources) { CodeForwarding.of(item, rules) }
    var setup by rememberSaveable { mutableStateOf(false) }
    val source = choice.source
    SettingsGroup(if (source != null) "Forward future ${source.label} codes" else "Forward future codes") {
        when {
            !choice.canForward -> {
                val every = rules.contacts.filter { it.everyCode && it.enabled }
                val line = choice.blocked.orEmpty() +
                    if (every.isEmpty()) "" else ". ${every.joinToString { it.name }} gets every code, these included"
                Caption(line, Modifier.padding(vertical = Spacing.md), maxLines = 4)
            }
            source == null -> Unit
            rules.contacts.isEmpty() -> {
                DetailRow("Add a person to forward to", null) { setup = true }
                Caption(
                    "Codes go out by SMS from your phone, only the code and the name ${source.label}",
                    Modifier.padding(bottom = Spacing.sm), maxLines = 3
                )
            }
            else -> {
                CodeForwarding.people(rules, source).forEach { (person, on) ->
                    androidx.compose.runtime.key(person.id) {
                        if (person.everyCode) {
                            // Every code already includes this sender: a switch here would do nothing, so it says so instead.
                            Caption(
                                "${person.name} gets every code, this sender's included",
                                Modifier.padding(vertical = Spacing.sm), maxLines = 2
                            )
                        } else {
                            SwitchRow(if (person.enabled) person.name else "${person.name} (paused)", on) {
                                viewModel.onIntent(CodeSharingContract.Intent.SetSourceFor(source, person.id, !on))
                            }
                        }
                    }
                }
                val summary = CodeForwarding.summary(rules, source, System.currentTimeMillis())
                Caption(summary, Modifier.padding(vertical = Spacing.xs), maxLines = 3)
                DetailRow(if (rules.enabled) "Code sharing settings" else "Turn on code sharing", null) { setup = true }
            }
        }
    }
    if (setup) CodeSharingPage { setup = false }
}
