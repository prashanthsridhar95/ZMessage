package com.zyke.message.presentation.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.sharing.SeenCodes
import com.zyke.message.domain.sharing.SeenOutcome
import com.zyke.message.domain.sharing.ShareStatus
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.ResponsiveRow
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.heading
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.RowTitle
import com.zyke.message.presentation.messages.components.mutedColor

/** Recent codes seen: why was it (not) sent? */
@Composable
internal fun CodeSharingSeen(viewModel: CodeSharingViewModel, shared: CodeSharingContract.State, ui: CodeSharingUi, perms: SharePermissions) {
    val rules = shared.rules
    val seen = shared.seen
    var clearing by ui.clearing
    var sharing by ui.sharing
    var shareTargets by ui.shareTargets
    val say = perms.say
    val context = LocalContext.current
    Text("Recent codes seen", Modifier.padding(start = 4.dp, top = 8.dp).heading(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
    FintechCard {
        RowTitle("Why wasn't it sent?")
        Caption(
            "Each code-like text Zyke heard, with its sender name, the service it was taken for and what happened. Never the code or the message.",
            Modifier.padding(top = 4.dp), maxLines = 4
        )
        if (seen.isEmpty()) {
            Caption("Nothing yet. After the next login code arrives, it is listed here.", Modifier.padding(top = 12.dp), maxLines = 3)
        } else {
            seen.forEachIndexed { index, entry ->
                androidx.compose.runtime.key(entry.id) {
                    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        Text(
                            entry.header.ifEmpty { "(no sender)" } + " · " + SeenCodes.serviceLabel(entry, rules.sources),
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2
                        )
                        Caption(
                            DisplayFormatters.listStamp(entry.at) + " · " + SeenCodes.reason(entry, rules.sources),
                            color = if (entry.outcome == SeenOutcome.SEND_FAILED) MaterialTheme.colorScheme.error else mutedColor(),
                            maxLines = 4
                        )
                        ResponsiveRow(Modifier.fillMaxWidth().padding(top = 4.dp), spacing = 8.dp) {
                            if (entry.header.isNotEmpty() && !entry.header.startsWith("•")) {
                                AppButton("Copy sender", {
                                    runCatching {
                                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Sender", entry.header))
                                    }
                                    say("Copied ${entry.header}")
                                }, Modifier.cell(), style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
                            }
                            if (SeenCodes.shareable(entry, rules.sources) != null) {
                                AppButton("Share this sender's codes", { shareTargets = emptyList(); sharing = entry.id }, Modifier.cell(), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
                            }
                        }
                    }
                }
            }
            AppButton(
                "Clear this list", { clearing = 1 },
                Modifier.fillMaxWidth().padding(top = 12.dp), style = ButtonStyle.TEXT, size = ButtonSize.COMPACT
            )
        }
    }
}

/** What was passed on, never the code itself. */
@Composable
internal fun CodeSharingRecent(viewModel: CodeSharingViewModel, shared: CodeSharingContract.State, ui: CodeSharingUi, perms: SharePermissions) {
    val log = shared.log
    val now by ui.now
    var clearing by ui.clearing
    Text("Recent", Modifier.padding(start = 4.dp, top = 8.dp).heading(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
    FintechCard {
        if (log.isEmpty()) {
            Caption("Nothing sent yet. Each code you pass on is listed here, never the code itself.", maxLines = 2)
        } else {
            log.take(MAX_LOG_SHOWN).forEachIndexed { index, entry ->
                androidx.compose.runtime.key(entry.id) {
                    Column(Modifier.fillMaxWidth().padding(top = if (index == 0) 0.dp else 12.dp)) {
                        Text(logLine(entry), style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                        val status = statusLabel(entry, now)
                        Caption(
                            DisplayFormatters.listStamp(entry.at) + " · " + status,
                            color = if (entry.status == ShareStatus.FAILED) MaterialTheme.colorScheme.error else mutedColor(),
                            maxLines = 2
                        )
                    }
                }
            }
            AppButton(
                "Clear the log", { clearing = 2 },
                Modifier.fillMaxWidth().padding(top = 12.dp), style = ButtonStyle.TEXT, size = ButtonSize.COMPACT
            )
        }
    }
}
