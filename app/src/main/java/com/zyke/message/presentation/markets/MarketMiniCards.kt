package com.zyke.message.presentation.markets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.domain.markets.MarketRow
import com.zyke.message.domain.markets.MarketSymbols
import com.zyke.message.domain.markets.StockNames
import com.zyke.message.presentation.home.homeStacked
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.mutedColor
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.theme.Tonal
import com.zyke.message.presentation.theme.tonalFill

/** The cards Home shows: NIFTY 50 and SENSEX first, then the other watched items in list order, each once, at most [MINI_MAX]. */
internal fun miniCardRows(rows: List<MarketRow>): List<MarketRow> {
    val first = listOf(MarketSymbols.NIFTY, MarketSymbols.SENSEX).mapNotNull { symbol -> rows.firstOrNull { it.symbol == symbol } }
    return (first + rows.filter { it !in first }).take(MINI_MAX)
}

/** The round badge at a mini card's right: an up or down triangle, so direction never depends on the colour. A dash when unchanged. */
@Composable
private fun MoveBadge(row: MarketRow) {
    val color = moveColor(row)
    Box(Modifier.size(MINI_BADGE).clip(CircleShape).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Text(
            when {
                row.isUp -> "▲"
                row.isDown -> "▼"
                else -> "–"
            },
            style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, softWrap = false
        )
    }
}

/** One mini market card: name and change percent on a line, the level beneath, the badge at the right. Opens Market watch. */
@Composable
private fun MiniMarketCard(row: MarketRow, width: Dp, onOpen: () -> Unit) {
    val percent = signedPercent(row, brackets = false)
    Column(
        Modifier
            .width(width)
            .heightIn(min = 84.dp)
            .clip(AppShapes.control)
            .background(tonalFill(Tonal.Quiet))
            .border(Dp.Hairline, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f), AppShapes.control)
            .clearAndSetSemantics {
                contentDescription = spoken(row)
                role = Role.Button
                onClick(label = "Open market watch") { onOpen(); true }
            }
            .clickable(role = Role.Button, onClickLabel = "Open market watch", onClick = onOpen)
            .padding(horizontal = Spacing.md, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    StockNames.short(row.label), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelMedium,
                    color = mutedColor(), maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (percent != null) {
                    Text(
                        percent, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = TABULAR), fontWeight = FontWeight.SemiBold,
                        color = moveColor(row), maxLines = 1, softWrap = false
                    )
                }
            }
            MoveBadge(row)
        }
        Text(
            priceText(row), style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = TABULAR),
            color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false
        )
    }
}

/** A mini card with nothing in it yet: static bars, no shimmer. */
@Composable
private fun MiniSkeleton(width: Dp) {
    val bar = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    Column(
        Modifier
            .width(width)
            .heightIn(min = 84.dp)
            .clip(AppShapes.control)
            .background(tonalFill(Tonal.Quiet))
            .border(Dp.Hairline, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f), AppShapes.control)
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Box(Modifier.width(88.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(bar))
        Box(Modifier.width(96.dp).height(20.dp).clip(RoundedCornerShape(6.dp)).background(bar))
    }
}

/**
 * Home's first item: a horizontally scrollable row of mini market cards (NIFTY 50 and SENSEX first, then other watched items, at
 * most eight). Each card is name and change percent, the level beneath and a round up or down badge; a tap opens the Market watch
 * page. Nothing moves on its own, so reduced motion and Lite look the same. Loading is two static skeleton cards, offline with no
 * prices one slim caption card. Public quotes, so Hide amounts does not apply.
 */
@Composable
fun MarketStrip(onOpen: () -> Unit) {
    val listState by LocalMarketList.current.state.collectAsStateWithLifecycle()
    val state = listState.quotes
    val cards = miniCardRows(state.rows)
    val width = if (homeStacked()) MINI_WIDTH_NARROW else MINI_WIDTH
    if (cards.isEmpty() && state.offline) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(AppShapes.control)
                .background(tonalFill(Tonal.Quiet))
                .border(Dp.Hairline, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f), AppShapes.control)
                .clickable(role = Role.Button, onClickLabel = "Open market watch", onClick = onOpen)
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            contentAlignment = Alignment.CenterStart
        ) { Caption("Can't reach the price service · tap for details", maxLines = 2) }
    } else {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            if (cards.isEmpty()) {
                Row(
                    Modifier.clearAndSetSemantics { contentDescription = "Loading prices" },
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    MiniSkeleton(width)
                    MiniSkeleton(width)
                }
            } else {
                cards.forEach { row -> MiniMarketCard(row, width, onOpen) }
            }
        }
    }
}
