package com.zyke.message.presentation.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.insights.HintKind
import com.zyke.message.domain.insights.RecurringGroups
import com.zyke.message.domain.insights.RecurringListItem
import com.zyke.message.domain.insights.SubscriptionHint
import com.zyke.message.domain.insights.SubscriptionLine
import com.zyke.message.domain.insights.SubscriptionSort
import com.zyke.message.domain.insights.SubscriptionState
import com.zyke.message.domain.model.MerchantLogo
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.EmptyState
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.HIDDEN_AMOUNT
import com.zyke.message.presentation.common.LocalPrivacyMode
import com.zyke.message.presentation.common.SegmentedTabs
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.home.HomeContract.Intent
import com.zyke.message.presentation.home.HomeContract.State
import com.zyke.message.presentation.messages.components.AmountText
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.MerchantChip
import com.zyke.message.presentation.messages.components.mutedColor
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import com.zyke.message.presentation.format.FormatCache

private val DayMonth = FormatCache.pattern("d MMM", Locale.getDefault())

private fun plural(count: Int, one: String, many: String) = if (count == 1) "1 $one" else "$count $many"

/** What the chips filter by; [state] null is "All". */
internal enum class SubFilter(val label: String, val state: SubscriptionState?) {
    ACTIVE("Active", SubscriptionState.ACTIVE),
    PAUSED("Paused", SubscriptionState.PAUSED),
    CANCELLED("Cancelled", SubscriptionState.CANCELLED),
    ALL("All", null)
}

private val SORTS = SubscriptionSort.values().toList()

/**
 * Every charge that comes round: first anything charged after it was cancelled, then what the active ones cost in a
 * year (with the biggest five as a bar), then the list, filtered by chips and sorted by one of three orders. A row
 * keeps its "Cancel" / "Still using it" button; price rises and other questions fold into one "Check" chip.
 */
@Composable
internal fun SubscriptionsPage(state: State, onIntent: (Intent) -> Unit, onBack: () -> Unit) {
    val overview = state.subscriptionOverview
    val today = LocalDate.ofInstant(state.now, ZoneId.systemDefault())
    val handler = rememberPlanActionHandler(onIntent)
    var cancellingKey by rememberSaveable { mutableStateOf<String?>(null) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var sortIndex by rememberSaveable { mutableIntStateOf(0) }
    // A local copy of the lines, so the sheet looks the row up in what the page shows.
    val lines = overview.lines
    val cancelling = cancellingKey?.let { key -> lines.firstOrNull { it.key == key } }
    val charges = state.review.cancelledCharges
    val merge = rememberMergeActions(state, onIntent)
    // Picking several entries to merge or group: which are picked survives rotation; leaving the page ends it.
    var picking by rememberSaveable { mutableStateOf(false) }
    var pickedKeys by rememberSaveable { mutableStateOf(emptyList<String>()) }
    fun endPicking() { picking = false; pickedKeys = emptyList() }
    val group = rememberGroupActions(state, onIntent, onSaved = { endPicking() })
    // A picked key is an entry's key or "group:<id>" for a group row.
    val liveKeys = remember(lines, state.recurringGroups) { lines.map { it.key }.toSet() + state.recurringGroups.map { RecurringGroups.listKey(it.id) } }
    val mergePicked = remember(pickedKeys, liveKeys) { pickedKeys.filter { it in liveKeys } }
    val pickedGroupIds = remember(mergePicked) { mergePicked.mapNotNull { RecurringGroups.groupIdOf(it) } }
    val pickedEntryKeys = remember(mergePicked) { mergePicked.filter { !RecurringGroups.isGroupKey(it) } }
    // Entries a group action would file: the ticked ones and the members of ticked groups.
    val pickedFromGroups = remember(pickedGroupIds, lines, state.recurringGroups) {
        val wanted = state.recurringGroups.filter { it.id in pickedGroupIds }.flatMap { it.memberKeys }.toSet()
        lines.filter { l -> RecurringGroups.keysOf(l.subscription).any { it in wanted } }.map { it.key }
    }
    val groupEntryCount = (pickedEntryKeys + pickedFromGroups).distinct().size
    val canGroup = groupEntryCount >= 2 && (pickedGroupIds.size != 1 || pickedEntryKeys.isNotEmpty())
    val canMerge = pickedGroupIds.isEmpty() && pickedEntryKeys.size >= 2
    fun toggle(key: String) {
        picking = true
        pickedKeys = if (key in mergePicked) mergePicked - key else mergePicked + key
    }

    fun stillUsing(key: String, name: String) {
        onIntent(Intent.RestoreSubscription(key))
        handler.announce("$name is back in your subscriptions") { onIntent(Intent.CancelSubscription(key, today)) }
    }

    AppPage(
        "Subscriptions", onBack,
        footer = if (picking) {
            {
                MergeSelectionBar(
                    mergePicked.size, canMerge = canMerge, canGroup = canGroup,
                    onMerge = { merge.mergeKeys(pickedEntryKeys) },
                    // A ticked group takes the others in: the first one is added to, the rest fold into it.
                    onGroup = { group.open((pickedEntryKeys + pickedFromGroups).distinct(), pickedGroupIds.firstOrNull(), null) },
                    onClear = { pickedKeys = emptyList() }, onDone = { endPicking() }
                )
            }
        } else null
    ) {
        // Back leaves selection mode first, and the page only after that.
        androidx.activity.compose.BackHandler(enabled = picking) { endPicking() }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (overview.isEmpty) {
                EmptyState(
                    "No subscriptions found",
                    "A payment that comes round every month, to the same place for about the same amount, is listed here once three have arrived."
                )
            } else {
                if (charges.isNotEmpty()) {
                    ChargedAfterCancelling(
                        charges,
                        onOpen = { onIntent(Intent.OpenMessage(it.message.id)) },
                        onStillUsing = { charge -> stillUsing(charge.key, charge.name) }
                    )
                }
                if (!picking) SubscriptionSuggestions(state, merge, group, handler, onIntent)
                SubscriptionsHero(overview)

                val filters = remember(overview) {
                    SubFilter.values().filter { it == SubFilter.ALL || (it.state != null && overview.count(it.state) > 0) }
                }
                val filter = filters.firstOrNull { it.name == picked } ?: filters.first()
                FilterRow(filters, filter, overview) { picked = it.name }
                SegmentedTabs(SORTS.map { it.label }, sortIndex, { sortIndex = it })
                val rows = remember(overview, filter, sortIndex) { overview.view(filter.state, SORTS[sortIndex]) }
                // The same payment reported under two names is merged here: one obvious button, then tap the entries.
                if (!picking && rows.size >= 2) {
                    AppButton(
                        "Merge duplicate entries", { picking = true },
                        Modifier.fillMaxWidth().semantics { contentDescription = "Merge duplicate subscription entries: pick the entries that are the same payment, or group different payments to one provider" },
                        style = ButtonStyle.TONAL
                    )
                } else if (picking) {
                    Caption("Tap the entries, then tap Merge (the same payment under two names) or Group (different payments to one provider).", maxLines = 4)
                }
                // Groups only fold rows together here; the totals above and every other screen still read each entry.
                val items = remember(rows, state.recurringGroups) { RecurringGroups.arrange(rows, state.recurringGroups, { it.subscription }, { it.state }) }
                FintechCard {
                    items.forEachIndexed { index, item ->
                        key(item.listKey) {
                            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                            val row: @Composable (SubscriptionLine, Boolean) -> Unit = { line, grouped ->
                                SubscriptionLineRow(
                                    line, today, showState = filter == SubFilter.ALL,
                                    picking = picking, picked = line.key in mergePicked, onToggle = { toggle(line.key) },
                                    menu = merge.menuFor(line.subscription, group.entryMenu(line.subscription, grouped)) { toggle(line.key) },
                                    onCancel = { cancellingKey = line.key },
                                    onStillUsing = { stillUsing(line.key, line.label) },
                                    onOpenMessage = { onIntent(Intent.OpenMessage(line.subscription.messageId)) }
                                )
                            }
                            when (item) {
                                is RecurringListItem.Single -> row(item.item, false)
                                is RecurringListItem.Group -> SubscriptionGroupBlock(
                                    item, picking = picking, picked = item.listKey in mergePicked, onPick = { toggle(item.listKey) }, group = group
                                ) { line -> row(line, true) }
                            }
                        }
                    }
                }
                Caption(
                    "Found from the payments in your messages, so it can miss one or include one that is not. Only active ones are counted in the total.",
                    maxLines = 4
                )
            }
        }
    }

    cancelling?.let { line ->
        CancelSheet(
            line,
            onDismiss = { cancellingKey = null },
            onCancelled = {
                cancellingKey = null
                onIntent(Intent.CancelSubscription(line.key, today))
                handler.announce("Marked ${line.label} as cancelled") { onIntent(Intent.RestoreSubscription(line.key)) }
            }
        )
    }
}

/** Duplicates and groups the page noticed, each as a card with "yes" and "no, don't ask again". */
@Composable
private fun SubscriptionSuggestions(
    state: State,
    merge: MergeActions,
    group: GroupActions,
    handler: PlanActionHandler,
    onIntent: (Intent) -> Unit
) {
    if (state.mergeSuggestions.isNotEmpty()) {
        MergeSuggestionCard(
            state.mergeSuggestions,
            onMerge = { s -> merge.mergeKeys(s.keys) },
            onNo = { s ->
                onIntent(Intent.DismissMergeSuggestion(s.id))
                handler.announce("Okay, will not ask again") { onIntent(Intent.RestoreMergeSuggestion(s.id)) }
            }
        )
    }
    if (state.groupSuggestions.isNotEmpty()) {
        GroupSuggestionCard(
            state.groupSuggestions,
            onGroup = { s -> group.open(s.keys, null, s.name) },
            onNo = { s ->
                onIntent(Intent.DismissGroupSuggestion(s.id))
                handler.announce("Okay, will not ask again") { onIntent(Intent.RestoreGroupSuggestion(s.id)) }
            }
        )
    }
}

/** A group on the subscriptions list: its header (yearly total) and, when opened, its entries as ordinary rows. */
@Composable
private fun SubscriptionGroupBlock(
    item: RecurringListItem.Group<SubscriptionLine>,
    picking: Boolean,
    picked: Boolean,
    onPick: () -> Unit,
    group: GroupActions,
    row: @Composable (SubscriptionLine) -> Unit
) {
    // Closed to begin with; remembered per group, and across rotation.
    var expanded by rememberSaveable(item.group.id) { mutableStateOf(false) }
    val sub = item.members.first()
    val subtitle = item.countLabel() + " \u00b7 " + DisplayFormatters.rupees(item.monthly) + " a month" +
        (item.stateSummary.takeIf { it.isNotEmpty() }?.let { " \u00b7 $it" } ?: "")
    GroupHeaderRow(
        name = item.name, subtitle = subtitle, spokenAmounts = item.spokenTotals(),
        expanded = expanded, onToggle = { expanded = !expanded },
        picking = picking, picked = picked, onPick = onPick,
        menu = group.groupMenu(item.group, canCancel = item.cancelledCount < item.count),
        leading = { MerchantChip(sub.merchant?.logo ?: MerchantLogo.UPI, size = 44.dp, imageKey = sub.merchant?.imageKey, name = item.name, description = null) }
    ) {
        Column(horizontalAlignment = Alignment.End) {
            AmountText(DisplayFormatters.rupees(item.yearly), if (item.dormant) mutedColor() else MaterialTheme.colorScheme.primary)
            Caption("a year")
        }
    }
    GroupMembers(expanded) {
        item.members.forEach { line -> key(line.key) { row(line) } }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun SubscriptionLineRow(
    line: SubscriptionLine,
    today: LocalDate,
    showState: Boolean,
    picking: Boolean,
    picked: Boolean,
    onToggle: () -> Unit,
    menu: List<MenuEntry>,
    onCancel: () -> Unit,
    onStillUsing: () -> Unit,
    onOpenMessage: () -> Unit
) {
    val sub = line.subscription
    val hidden = LocalPrivacyMode.current.hidden
    val cancelled = line.state == SubscriptionState.CANCELLED
    var checking by rememberSaveable(line.key) { mutableStateOf(false) }
    val actions = buildList {
        if (cancelled) {
            add(RowAction("Still using it", ButtonStyle.TONAL, "I still use ${line.label}, bring it back") { onStillUsing() })
        } else {
            add(RowAction("Cancel", ButtonStyle.TONAL, "How to cancel ${line.label}") { onCancel() })
        }
        add(RowAction("Last charge", ButtonStyle.TEXT, "Open the last ${line.label} charge, ${DisplayFormatters.rupees(sub.amount).takeIf { !hidden } ?: "amount hidden"}") { onOpenMessage() })
    }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth()
            .then(
                if (picking) Modifier.semantics(mergeDescendants = true) { role = Role.Checkbox; toggleableState = ToggleableState(picked) } else Modifier
            )
            .clip(shape)
            .combinedClickable(
                onClickLabel = if (picking) (if (picked) "Drop from selection" else "Add to selection") else "Open the last charge",
                onClick = { if (picking) onToggle() else onOpenMessage() },
                onLongClickLabel = "Pick several to merge or group",
                onLongClick = onToggle
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (picking) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { androidx.compose.material3.Checkbox(checked = picked, onCheckedChange = null) }
        Box(Modifier.weight(1f)) {
        PlanRow(
            title = line.name,
            leading = {
                MerchantChip(
                    line.merchant?.logo ?: MerchantLogo.UPI, size = 44.dp, imageKey = line.merchant?.imageKey, name = line.name, description = null
                )
            },
            caption = {
                Caption(listOf(line.cadence.label, sub.reference).filter { it.isNotEmpty() }.joinToString(" \u00b7 ") + " \u00b7 " + if (cancelled) "cancelled ${line.cancelledOn?.let { DayMonth.format(it) }.orEmpty()}" else nextLabel(line, today), maxLines = 2)
            },
            amount = {
                Column(horizontalAlignment = Alignment.End) {
                    AmountText(DisplayFormatters.rupees(line.yearly), if (cancelled) mutedColor() else MaterialTheme.colorScheme.primary)
                    Caption("a year")
                }
            },
            more = if (picking) null else ({ RowMenu(line.label, menu) }),
            actions = if (picking) emptyList() else actions,
            below = {
                val hasCheck = line.hints.isNotEmpty() && !cancelled
                val several = sub.suffix.isNotEmpty()
                if (showState || hasCheck || several) {
                    FlowRow(
                        Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        if (several) StatusPill(sub.suffix, Tone.NEUTRAL)
                        if (showState) StatusPill(line.state.label, stateTone(line.state))
                        if (hasCheck) CheckChip(line.hints.size, checking, line.label) { checking = !checking }
                    }
                }
                if (hasCheck && checking) {
                    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        line.hints.forEach { hint ->
                            Column {
                                Text(hintLabel(hint.kind), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = toneColor(Tone.WARN))
                                Caption(hintText(hint, hidden), maxLines = 4)
                            }
                        }
                    }
                }
            }
        )
        }
    }
}

/** One quiet chip for everything worth a second look; it unfolds the questions in place. */
@Composable
private fun CheckChip(count: Int, expanded: Boolean, name: String, onToggle: () -> Unit) {
    val label = if (count > 1) "Check \u00b7 $count" else "Check"
    val action = if (expanded) "Hide what to check for $name" else "Show what to check for $name"
    Row(
        Modifier.heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = action, onClick = onToggle)
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusPill(label, Tone.WARN)
        Spacer(Modifier.width(4.dp))
        Text(if (expanded) "\u25B4" else "\u25BE", style = MaterialTheme.typography.labelMedium, color = mutedColor())
    }
}

private fun hintLabel(kind: HintKind) = when (kind) {
    HintKind.PRICE_UP -> "Price went up"
    HintKind.NEW -> "New"
    HintKind.SIMILAR -> "Similar service"
}

private fun stateTone(state: SubscriptionState) = when (state) {
    SubscriptionState.ACTIVE -> Tone.GOOD
    SubscriptionState.PAUSED -> Tone.WARN
    SubscriptionState.CANCELLED -> Tone.NEUTRAL
}

private fun nextLabel(line: SubscriptionLine, today: LocalDate): String =
    if (line.state == SubscriptionState.PAUSED) "no charge since ${DayMonth.format(line.subscription.lastPaid)}"
    else "next ~${DayMonth.format(line.subscription.nextDue)}"

/** Hint wording with any rupee amount taken out in privacy mode. */
private fun hintText(hint: SubscriptionHint, hidden: Boolean): String =
    if (hidden) hint.text.replace(Regex("\u20b9[\\d,.]+"), HIDDEN_AMOUNT) else hint.text

