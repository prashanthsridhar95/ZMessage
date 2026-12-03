package com.zyke.message.presentation.settings

import android.content.Intent
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.domain.demo.AppDemo
import com.zyke.message.domain.sharing.CodeSharing
import com.zyke.message.domain.sharing.ContactResult
import com.zyke.message.domain.sharing.PhoneNumbers
import com.zyke.message.domain.sharing.ReceivedCodeSenders
import com.zyke.message.domain.sharing.ShareLogEntry
import com.zyke.message.domain.sharing.ShareSource
import com.zyke.message.domain.sharing.ShareSources
import com.zyke.message.domain.sharing.ShareStatus
import com.zyke.message.domain.sharing.TrustedContact
import com.zyke.message.domain.sharing.TrustedContacts
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.FormField
import com.zyke.message.presentation.common.FormGroup
import com.zyke.message.presentation.common.FormSheet
import com.zyke.message.presentation.common.ResponsiveRow
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.fullWidthClickable
import com.zyke.message.presentation.dashboard.components.SectionCard
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.RowTitle
import com.zyke.message.presentation.messages.components.mutedColor
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The one row in Reminders and alerts that opens "Share codes with trusted people". */
@Composable
internal fun CodeSharingEntry() {
    var open by rememberSaveable { mutableStateOf(false) }
    val shared by LocalCodeSharing.current.state.collectAsStateWithLifecycle()
    val rules = shared.rules
    SectionCard("Share codes with trusted people") {
        Row(
            Modifier.fillMaxWidth().fullWidthClickable(role = Role.Button, onClickLabel = "Open share codes with trusted people") { open = true },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                RowTitle(if (AppDemo.active) "Not in Demo mode" else CodeSharing.summary(rules, System.currentTimeMillis()))
                Caption("Send a login code from any service you choose, such as Netflix, JioHotstar or Swiggy, on to family, so they can sign in while you are busy", maxLines = 4)
            }
            Text("›", color = mutedColor())
        }
    }
    if (open) CodeSharingPage { open = false }
}

/** The page: switch, people, pause, hours, health and the recent log. Everything is off until the person turns it on. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CodeSharingPage(onDismiss: () -> Unit) {
    AppPage("Share codes with trusted people", onDismiss) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (AppDemo.active) {
                FintechCard {
                    RowTitle("Not available in Demo mode")
                    Caption("Demo mode never sends a text and never reads your contacts. Leave Demo mode to set this up.", Modifier.padding(top = 4.dp), maxLines = 4)
                }
            } else {
                CodeSharingContent()
            }
        }
    }
}

@Composable
private fun CodeSharingContent() {
    val viewModel = LocalCodeSharing.current
    val shared by viewModel.state.collectAsStateWithLifecycle()
    val ui = rememberCodeSharingUi()
    var now by ui.now
    var recheck by ui.recheck
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = System.currentTimeMillis()
        }
    }
    // Coming back from the system's permission page looks again.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val watcher = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                recheck += 1
                now = System.currentTimeMillis()
            }
        }
        lifecycle.addObserver(watcher)
        onDispose { lifecycle.removeObserver(watcher) }
    }
    val perms = rememberSharePermissions(viewModel, ui)

    CodeSharingIntro(shared)
    CodeSharingSwitch(viewModel, shared, perms)
    CodeSharingStatusCard(viewModel, shared, ui, perms)
    CodeSharingPeople(viewModel, shared, ui, perms)
    CodeSharingSenders(shared, ui)
    CodeSharingPauseAndHours(viewModel, shared, ui)
    CodeSharingSeen(shared, ui, perms)
    CodeSharingRecent(shared, ui)
    CodeSharingDialogsA(viewModel, shared, ui, perms)
    CodeSharingDialogsB(viewModel, shared, ui, perms)
}

internal const val NEW = "new"
internal const val MAX_LOG_SHOWN = 12

/** "Removed Sister" with an Undo; the person comes back as they were. */
internal fun undoRemove(scope: CoroutineScope, snackbar: androidx.compose.material3.SnackbarHostState, person: TrustedContact, restore: () -> Unit) {
    scope.launch {
        val result = snackbar.showSnackbar("Removed ${person.name}", actionLabel = "Undo", duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) restore()
    }
}

/** How many tags go in a row so wrapping is even (4 become 2 and 2, never 3 and 1). */
internal fun evenRowSize(count: Int): Int = when {
    count <= 3 -> count.coerceAtLeast(1)
    else -> { val rows = (count + 2) / 3; (count + rows - 1) / rows }
}

internal fun sampleText(name: String): String =
    CodeSharing.text(ShareSources.builtIns.first(), "482913", name)

internal fun logLine(entry: ShareLogEntry): String = com.zyke.message.domain.sharing.ShareLog.headline(entry)

/** A text still "sending" long after is one the phone never reported on. */
internal fun statusLabel(entry: ShareLogEntry, now: Long): String =
    if (entry.status == ShareStatus.SENDING && now - entry.at > 10 * 60_000L) "No report from the phone" else entry.status.label

/** A service name, small and read-only. */
@Composable
internal fun ServiceTag(label: String) {
    Text(
        label,
        Modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)).padding(horizontal = 10.dp, vertical = 6.dp),
        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary, maxLines = 1
    )
}

/** A sender to tick or untick in the add sheet; ticked ones are filled and carry a tick, so it reads without colour. Always 48dp tall. */
@Composable
internal fun ServiceChoice(label: String, selected: Boolean, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier, onRemove: (() -> Unit)? = null) {
    val haptics = com.zyke.message.presentation.motion.rememberHaptics()
    val fill = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val ink = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
    Row(
        modifier.height(48.dp).clip(RoundedCornerShape(12.dp)).background(fill)
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { haptics.tick(); onToggle(it) }).padding(start = 12.dp, end = if (onRemove != null && selected) 0.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (selected) Text("\u2713 ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = ink)
        Text(
            label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, color = ink, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
        if (onRemove != null && selected) {
            Box(
                Modifier.size(48.dp).clickable(role = Role.Button, onClickLabel = "Remove $label from this person") { haptics.tick(); onRemove() },
                contentAlignment = Alignment.Center
            ) { Text("\u2715", style = MaterialTheme.typography.labelLarge, color = ink) }
        }
    }
}

/**
 * Add or edit one person. The contact picker is the system's own (ACTION_PICK on phone numbers), which hands over only the
 * row picked, so no contacts permission is asked for; a number can also be typed. Only the name and the number are kept.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PersonSheet(
    initial: TrustedContact?,
    everyone: List<TrustedContact>,
    sources: List<ShareSource>,
    now: Long,
    onDismiss: () -> Unit,
    onSave: (TrustedContact, List<ShareSource>) -> Unit,
    onRemove: (() -> Unit)?
) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var number by rememberSaveable { mutableStateOf(initial?.number?.let(PhoneNumbers::pretty).orEmpty()) }
    var services by rememberSaveable { mutableStateOf(initial?.services?.sorted().orEmpty()) }
    var id by rememberSaveable { mutableStateOf(initial?.id ?: UUID.randomUUID().toString()) }
    // Senders picked from the codes received but not saved yet: they join the list when the person is saved, so cancelling leaves nothing behind.
    var pendingRaw by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    // Every code: kept with the moment it was agreed to; turning it on goes through the typed-Agree warning first.
    var everyCodeAt by rememberSaveable { mutableStateOf(initial?.everyCodeAgreedAt?.takeIf { initial.everyCode } ?: 0L) }
    var warning by rememberSaveable { mutableStateOf(false) }
    val everyCode = everyCodeAt > 0L
    val pending = pendingRaw.mapNotNull(::decodeSource)
    val library = (sources + pending.filter { p -> sources.none { it.id == p.id } })

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.query(
                uri, arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val pickedName = cursor.getString(0).orEmpty()
                    val pickedNumber = cursor.getString(1).orEmpty()
                    if (name.isBlank()) name = TrustedContacts.cleanName(pickedName)
                    number = PhoneNumbers.normalise(pickedNumber)?.let(PhoneNumbers::pretty) ?: pickedNumber
                }
            }
        }
    }

    val built = TrustedContacts.build(
        id, name, number, services.toSet(), everyone, enabled = initial?.enabled ?: true, sources = library,
        everyCode = everyCode, everyCodeAgreedAt = everyCodeAt
    )
    val numberError = if (number.isNotBlank() && PhoneNumbers.normalise(number) == null) TrustedContacts.explain(com.zyke.message.domain.sharing.ContactProblem.NUMBER_INVALID) else null
    val duplicate = (built as? ContactResult.Bad)?.problem == com.zyke.message.domain.sharing.ContactProblem.DUPLICATE_NUMBER
    val normalised = PhoneNumbers.normalise(number)

    FormSheet(
        title = if (initial == null) "Add a person" else "Edit ${initial.name}",
        onDismiss = onDismiss,
        primaryLabel = if (initial == null) "Add person" else "Save",
        primaryEnabled = built is ContactResult.Ok,
        onPrimary = { (built as? ContactResult.Ok)?.let { ok -> onSave(ok.contact, pending.filter { p -> p.id in ok.contact.services && sources.none { it.id == p.id } }) } },
        secondaryLabel = if (onRemove != null) "Remove this person" else null,
        onSecondary = onRemove,
        hint = (built as? ContactResult.Bad)?.let { TrustedContacts.explain(it.problem) }
    ) {
        AppButton(
            "Choose from contacts",
            {
                runCatching { picker.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) }
                    .onFailure { Toast.makeText(context, "No contacts app found. Type the number instead.", Toast.LENGTH_SHORT).show() }
            },
            Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE
        )
        FormField("Name", name, { name = it }, placeholder = "Sister", capitalization = KeyboardCapitalization.Words)
        FormField(
            "Mobile number", number, { number = it }, placeholder = "98765 43210", keyboardType = KeyboardType.Phone,
            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
            error = numberError ?: if (duplicate) TrustedContacts.explain(com.zyke.message.domain.sharing.ContactProblem.DUPLICATE_NUMBER) else null,
            supporting = if (normalised != null) "Texts go to ${PhoneNumbers.pretty(normalised)}" else "10 digits, or with + and the country code"
        )
        ToggleRow(
            title = "Send every code",
            description = if (everyCode) "Every code from any sender, bank and payment codes included" else "Only the senders chosen below",
            checked = everyCode,
            onCheckedChange = { on -> if (on) warning = true else everyCodeAt = 0L },
            learnMore = "Every one-time code this phone gets goes to this person, from any sender: " +
                "bank, UPI, card, Aadhaar and SIM codes " +
                "too. You'll be asked to type ${com.zyke.message.domain.sharing.EveryCode.AGREE_WORD} first."
        )
        if (!everyCode) FormGroup("Which senders may they get?") {
            val builtIns = ShareSources.builtIns
            val customs = ShareSources.all(library).filter { !it.builtIn }
            val every = (builtIns + customs).map { it.id }
            FlowRow(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = 2
            ) {
                (builtIns + customs).forEach { source ->
                    androidx.compose.runtime.key(source.id) {
                        ServiceChoice(
                            source.label, source.id in services,
                            { on -> services = if (on) (services + source.id).distinct().sorted() else services - source.id },
                            Modifier.weight(1f),
                            onRemove = if (source.builtIn) null else ({ services = services - source.id })
                        )
                    }
                }
            }
            AppButton(
                "Choose from codes you've received", { picking = true },
                Modifier.fillMaxWidth().padding(top = 4.dp), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT
            )
            ResponsiveRow(Modifier.fillMaxWidth().padding(top = 4.dp), spacing = 8.dp) {
                AppButton("Select all", { services = every.sorted() }, Modifier.cell(), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
                AppButton("Clear", { services = emptyList() }, Modifier.cell(), style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT)
            }
            Caption("Hotstar covers Disney+ Hotstar and JioHotstar. Prime Video covers Amazon Prime.", Modifier.padding(top = 4.dp), maxLines = 3)
        }
    }
    if (warning) {
        EveryCodeDialog(
            name = TrustedContacts.cleanName(name),
            onAgree = { everyCodeAt = now.takeIf { it > 0L } ?: System.currentTimeMillis(); warning = false },
            onDismiss = { warning = false }
        )
    }
    if (picking) {
        val received by rememberReceivedSenders(true, library)
        ReceivedSendersSheet(
            title = "Choose from codes you've received",
            subtitle = null,
            senders = received,
            selected = services.toSet(),
            now = now,
            onToggle = { sender, on ->
                val source = ReceivedCodeSenders.sourceFor(sender, library)
                if (source != null) {
                    if (on && library.none { it.id == source.id }) pendingRaw = pendingRaw + encodeSource(source)
                    services = if (on) (services + source.id).distinct().sorted() else services - source.id
                }
            },
            onDismiss = { picking = false }
        )
    }
}

