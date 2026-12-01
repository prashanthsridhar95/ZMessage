package com.zyke.message.presentation.markets

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.markets.MarketCalendar
import com.zyke.message.domain.markets.MarketGroup
import com.zyke.message.domain.markets.MarketRow
import com.zyke.message.domain.markets.MarketSymbols
import com.zyke.message.domain.markets.StockNames
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.home.homeStacked
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.mutedColor
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.theme.Tonal
import com.zyke.message.presentation.theme.tonalFill
import java.time.Instant
import java.util.Locale

@Composable
internal fun WatchDivider() = HorizontalDivider(thickness = Dp.Hairline, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))

/** An index in the header: NAME muted, its level, and today's move beneath (only the move takes green or red). Opens its sheet. */
@Composable
private fun IndexCell(row: MarketRow, onOpen: (MarketRow) -> Unit, modifier: Modifier) {
    val open = row.symbol.isNotEmpty()
    Column(
        modifier
            .heightIn(min = ROW_HEIGHT)
            .clearAndSetSemantics {
                contentDescription = spoken(row)
                if (open) {
                    role = Role.Button
                    onClick(label = "Open chart") { onOpen(row); true }
                }
            }
            .then(if (open) Modifier.clickable(role = Role.Button, onClickLabel = "Open chart") { onOpen(row) } else Modifier)
            .padding(vertical = Spacing.sm),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            row.label.uppercase(Locale.ROOT), style = MaterialTheme.typography.labelMedium, color = mutedColor(),
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Text(
            priceText(row), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TABULAR),
            color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false
        )
        moveLine(row).takeIf { it.isNotEmpty() }?.let {
            Text(it, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = TABULAR), color = moveColor(row), maxLines = 1, softWrap = false)
        }
    }
}

/** The two indices on one fixed line (stacked at 320 dp and large text). No accordion: a tap opens that index's sheet. */
@Composable
internal fun IndexLine(indices: List<MarketRow>, onOpen: (MarketRow) -> Unit) {
    if (homeStacked()) {
        Column(Modifier.fillMaxWidth()) {
            indices.forEachIndexed { i, row ->
                IndexCell(row, onOpen, Modifier.fillMaxWidth())
                if (i < indices.lastIndex) WatchDivider()
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            indices.forEach { row -> IndexCell(row, onOpen, Modifier.weight(1f)) }
        }
    }
}

/** Kite's "Search & add" bar: opens the add box. The count is how many of the allowed names are on the list. */
@Composable
internal fun SearchAddBar(count: Int, onActivate: () -> Unit) {
    val summary = "Search and add. $count of ${MarketSymbols.MAX_WATCH} names on your list"
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(AppShapes.control)
            .background(tonalFill(Tonal.Quiet))
            .clearAndSetSemantics {
                contentDescription = summary
                role = Role.Button
                onClick(label = "Edit the watch list") { onActivate(); true }
            }
            .clickable(role = Role.Button, onClickLabel = "Edit the watch list", onClick = onActivate)
            .padding(horizontal = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_search_24), contentDescription = null, Modifier.size(20.dp), tint = mutedColor())
        Text("Search & add", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = mutedColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            "$count/${MarketSymbols.MAX_WATCH}", style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = TABULAR),
            color = mutedColor(), maxLines = 1, softWrap = false
        )
    }
}

/**
 * One line of the list, Kite-style: name and exchange on the left, price (green or red) with its move in muted grey beneath on the
 * right, one 56 dp height, drawn inside its market's card (see [MarketCard]). A tap opens the sheet; a long press (page only) opens the watch list editor.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WatchRow(row: MarketRow, onOpen: (() -> Unit)?, onEdit: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = ROW_HEIGHT)
            .clearAndSetSemantics {
                contentDescription = spoken(row)
                if (onOpen != null) {
                    role = Role.Button
                    onClick(label = "Open chart") { onOpen(); true }
                }
                if (onEdit != null) {
                    customActions = listOf(CustomAccessibilityAction("Edit the watch list") { onEdit(); true })
                }
            }
            .then(
                if (onOpen != null) Modifier.combinedClickable(
                    role = Role.Button, onClickLabel = "Open chart", onClick = onOpen,
                    onLongClickLabel = if (onEdit != null) "Edit the watch list" else null, onLongClick = onEdit
                ) else Modifier
            )
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(remember(row.label) { StockNames.short(row.label) }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subLine(row).takeIf { it.isNotEmpty() }?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = mutedColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                priceText(row), style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = TABULAR, fontWeight = FontWeight.Medium),
                color = moveColor(row), maxLines = 1, softWrap = false
            )
            moveLine(row).takeIf { it.isNotEmpty() }?.let {
                Text(it, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = TABULAR), color = mutedColor(), maxLines = 1, softWrap = false)
            }
        }
    }
}

/** One card for a market (or for the whole ungrouped list): header segment, hairline, body segment, all in one tonal container. */
@Composable
internal fun MarketCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(AppShapes.card).background(tonalFill(Tonal.Quiet)), content = content)
}

/** The rows of a card with a hairline between each (none above the first or below the last). */
@Composable
internal fun CardRows(rows: List<MarketRow>, onOpen: (MarketRow) -> Unit, onEdit: () -> Unit) {
    rows.forEachIndexed { i, row ->
        WatchRow(row, onOpen = if (row.symbol.isNotEmpty()) ({ onOpen(row) }) else null, onEdit = onEdit)
        if (i < rows.lastIndex) WatchDivider()
    }
}

/**
 * The top segment of a market's card: its flag (two regional-indicator letters, drawn by the phone's emoji font; a phone without
 * one shows the two letters, which still read as the country), the country name, whether its regular session is open (a hint: holidays
 * are not modelled) and the market's index with today's move when it is on the list. Read as one heading by a screen reader.
 */
@Composable
internal fun MarketHeader(group: MarketGroup, now: Instant) {
    val market = group.market
    val hint = MarketCalendar.hint(market, now)
    val index = group.index?.takeIf { it.changePercent != null }
    val indexText = index?.let { "${it.label} ${signedPercent(it, brackets = false)}" }
    val indexColor = if (index != null) moveColor(index) else mutedColor()
    val spokenIndex = index?.let { ". ${spoken(it)}" }.orEmpty()
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm)
            .clearAndSetSemantics {
                heading()
                contentDescription = market.title + (hint?.let { ". " + it.replace("\u00B7", ",") } ?: "") + spokenIndex
            },
        verticalArrangement = Arrangement.Center
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            if (market.flag.isNotEmpty()) Text(market.flag, style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
            Text(
                market.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            // Beside the name when there is room; beneath it at 320 dp and large text.
            if (indexText != null && !homeStacked()) {
                Text(
                    indexText, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = TABULAR), color = indexColor,
                    maxLines = 1, softWrap = false
                )
            }
        }
        if (hint != null) Text(hint, style = MaterialTheme.typography.labelMedium, color = mutedColor(), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (indexText != null && homeStacked()) {
            Text(indexText, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = TABULAR), color = indexColor, maxLines = 2)
        }
    }
}

/** Placeholder rows while the first prices come: the same 56 dp, no motion. */
@Composable
internal fun WatchSkeleton(count: Int = 3) {
    val bar = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Loading prices" }) {
        repeat(count) { i ->
            Row(Modifier.fillMaxWidth().height(ROW_HEIGHT).padding(horizontal = Spacing.md), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Box(Modifier.width(88.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(bar))
                    Box(Modifier.width(36.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(bar))
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Box(Modifier.width(64.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(bar))
                    Box(Modifier.width(96.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(bar))
                }
            }
            if (i < count - 1) WatchDivider()
        }
    }
}

/** What stands in for the list when there are no prices: offline with a way to retry, or nothing watched yet. */
@Composable
internal fun WatchEmpty(offline: Boolean, loading: Boolean, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            if (offline) "Can't reach the price service" else "Nothing to watch yet",
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface
        )
        Caption(if (offline) "Prices show here once you are back online." else "Add names in Settings › Market watch.", maxLines = 2)
        if (offline) {
            Spacer(Modifier.height(Spacing.sm))
            AppButton("Try again", onRetry, style = ButtonStyle.TONAL, size = ButtonSize.COMPACT, enabled = !loading)
        }
    }
}
