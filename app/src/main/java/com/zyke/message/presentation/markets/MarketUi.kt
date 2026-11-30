package com.zyke.message.presentation.markets

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.zyke.message.R
import com.zyke.message.ZykeMessagesApplication
import com.zyke.message.data.markets.MarketState
import com.zyke.message.data.markets.MarketTicker
import com.zyke.message.domain.markets.CurrencySymbols
import com.zyke.message.domain.markets.MarketCalendar
import com.zyke.message.domain.markets.MarketGrouping
import com.zyke.message.domain.markets.MarketGroup
import com.zyke.message.domain.markets.MarketKind
import com.zyke.message.domain.markets.MarketRow
import com.zyke.message.domain.markets.MarketSymbols
import com.zyke.message.domain.markets.StockNames
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.FormSheet
import com.zyke.message.presentation.format.FormatCache
import com.zyke.message.presentation.home.Danger
import com.zyke.message.presentation.home.Good
import com.zyke.message.presentation.home.StatusPill
import com.zyke.message.presentation.home.Tone
import com.zyke.message.presentation.home.homeStacked
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.mutedColor
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.theme.Tonal
import com.zyke.message.presentation.theme.tonalFill
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val REFRESH_MS = 20_000L

internal fun Context.marketTicker(): MarketTicker = (applicationContext as ZykeMessagesApplication).container.markets

/** Whether the strip is switched on; Home shows nothing at all when it is not. */
@Composable
fun marketsEnabled(): Boolean {
    val ticker = LocalContext.current.marketTicker()
    val settings by ticker.settings.collectAsStateWithLifecycle()
    return settings.enabled
}

/** Keeps the prices fresh while the screen that shows them is in front, and not a moment longer. */
@Composable
fun MarketPolling() {
    val ticker = LocalContext.current.marketTicker()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val settings by ticker.settings.collectAsStateWithLifecycle()
    LaunchedEffect(settings) {
        ticker.reshow()
        if (!settings.enabled) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                ticker.refresh()
                delay(REFRESH_MS)
            }
        }
    }
}

internal fun priceText(row: MarketRow): String {
    val code = row.currency
    return when {
        // The dollar and gold rows are rupees worked out here; the gold one is a whole number.
        code == "INR" && row.kind == MarketKind.COMMODITY -> "\u20B9" + indian(row.price, 0)
        code == "INR" -> "\u20B9" + indian(row.price, 2)
        code.isEmpty() && row.kind == MarketKind.CURRENCY -> FormatCache.number(Locale.US, 4, 4).format(row.price)
        code.isEmpty() -> indian(row.price, 2)
        else -> {
            // Each quote in its own currency, as the service reported it (never assumed to be rupees).
            val digits = CurrencySymbols.digits(code, row.price)
            CurrencySymbols.prefix(code) + FormatCache.number(Locale.US, digits, digits).format(row.price) + CurrencySymbols.suffix(code)
        }
    }
}

private fun changeAmount(row: MarketRow, value: BigDecimal): String =
    if (row.currency.isEmpty() || row.currency == "INR") indian(value, 2)
    else CurrencySymbols.digits(row.currency, row.price).let { FormatCache.number(Locale.US, it, it).format(value) }

private fun indian(value: BigDecimal, digits: Int): String =
    FormatCache.number(INDIAN, digits, digits).format(value)

private val INDIAN: Locale = Locale.forLanguageTag("en-IN")

private fun spoken(row: MarketRow): String {
    val move = when {
        row.isUp -> "up ${row.changePercent?.abs()?.toPlainString()} percent"
        row.isDown -> "down ${row.changePercent?.abs()?.toPlainString()} percent"
        else -> "unchanged"
    }
    return "${row.label} ${priceText(row)}, $move"
}


@Composable
private fun moveColor(row: MarketRow): Color = when {
    row.isUp -> Good
    row.isDown -> Danger
    else -> mutedColor()
}

private const val TABULAR = "tnum"
private val ROW_HEIGHT = 56.dp
private val MINI_WIDTH = 168.dp
private val MINI_WIDTH_NARROW = 148.dp
private val MINI_BADGE = 28.dp
private const val MINI_MAX = 8

@Composable
private fun WatchDivider() = HorizontalDivider(thickness = Dp.Hairline, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))

/** "+416.15" with a real minus sign, or null when the service gave no previous close. */
private fun signedChange(row: MarketRow): String? =
    row.change?.let { (if (it.signum() >= 0) "+" else "−") + changeAmount(row, it.abs()) }

private fun signedPercent(row: MarketRow, brackets: Boolean = true): String? =
    row.changePercent?.let {
        val text = (if (it.signum() >= 0) "+" else "−") + it.abs().toPlainString() + "%"
        if (brackets) "($text)" else text
    }

/** "+2.70 (+1.04%)": the signs say it without the colour. Blank when nothing is known. */
private fun moveLine(row: MarketRow): String = listOfNotNull(signedChange(row), signedPercent(row)).joinToString(" ")

/** The small grey line under a name: its exchange, or for the dollar and gold what they measure. Nothing when unknown. */
private fun subLine(row: MarketRow): String =
    row.exchange.ifBlank { if (row.kind == MarketKind.STOCK || row.kind == MarketKind.INDEX) "" else row.detail }

private fun clock(pattern: String, millis: Long): String =
    FormatCache.pattern(pattern, Locale.getDefault()).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

/** The quiet state line: when the prices last arrived, and that they are the last ones when the service cannot be reached. */
private fun statusText(state: MarketState, pattern: String): String {
    val at = state.updatedAt?.let { clock(pattern, it) }
    return when {
        state.offline && at != null -> "Offline · updated $at"
        state.offline -> "Offline"
        at != null -> "Updated $at"
        state.loading -> "Updating…"
        else -> ""
    }
}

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
private fun IndexLine(indices: List<MarketRow>, onOpen: (MarketRow) -> Unit) {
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
private fun SearchAddBar(count: Int, onActivate: () -> Unit) {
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
private fun MarketCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(AppShapes.card).background(tonalFill(Tonal.Quiet)), content = content)
}

/** The rows of a card with a hairline between each (none above the first or below the last). */
@Composable
private fun CardRows(rows: List<MarketRow>, onOpen: (MarketRow) -> Unit, onEdit: () -> Unit) {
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
private fun MarketHeader(group: MarketGroup, now: Instant) {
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
private fun WatchSkeleton(count: Int = 3) {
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
private fun WatchEmpty(offline: Boolean, loading: Boolean, onRetry: () -> Unit) {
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
    val ticker = LocalContext.current.marketTicker()
    val state by ticker.state.collectAsStateWithLifecycle()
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

/**
 * The watchlist, like Zerodha Kite: the two indices on a fixed line (a tap opens that index's sheet), the "Search & add" bar with
 * its count, then dense 56 dp rows inside one card: name and exchange left, price and move right, a hairline between each. A row opens its sheet;
 * long press, or the bar, opens the editor.
 */
@Composable
fun MarketPage(onBack: () -> Unit) {
    val ticker = LocalContext.current.marketTicker()
    val state by ticker.state.collectAsStateWithLifecycle()
    val watch by ticker.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var editing by rememberSaveable { mutableStateOf(false) }
    // The ticker whose sheet is open. Rows are only tappable on this page, which is only reachable with the market watch on.
    var chartSymbol by rememberSaveable { mutableStateOf<String?>(null) }

    AppPage("Market watch", onBack) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            val indices = state.rows.filter { it.kind == MarketKind.INDEX }.take(2)
            if (indices.isNotEmpty()) {
                IndexLine(indices) { chartSymbol = it.symbol }
            }
            SearchAddBar(watch.symbols.size) { editing = true }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Caption(statusText(state, "h:mm:ss a"), Modifier.weight(1f).padding(end = Spacing.md), maxLines = 2)
                AppButton("Refresh", { scope.launch { ticker.refresh() } }, style = ButtonStyle.TONAL, size = ButtonSize.COMPACT, enabled = !state.loading)
            }
            if (state.offline && state.rows.isNotEmpty()) StatusPill("Offline · showing the last prices", Tone.WARN)

            // One dense list in the order the person set, in one card with a hairline between rows. With "Group by market" the
            // same rows sit in a card per market, its header on top (the chip shows only when the list spans more than one).
            val list = state.rows.filter { it !in indices }
            val offered = MarketGrouping.offered(state.rows)
            val grouped = MarketGrouping.shown(watch.groupByMarket, state.rows)
            if (offered) {
                FilterChip(
                    selected = grouped,
                    onClick = { ticker.setGroupByMarket(!grouped) },
                    label = { Text("Group by market", maxLines = 1) }
                )
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                if (state.rows.isEmpty()) {
                    if (state.offline || state.updatedAt != null) WatchEmpty(state.offline, state.loading) { scope.launch { ticker.refresh() } }
                    else MarketCard { WatchSkeleton(6) }
                }
                val open: (MarketRow) -> Unit = { chartSymbol = it.symbol }
                if (grouped) {
                    val now = remember(state.updatedAt) { Instant.now() }
                    MarketGrouping.group(list, indexSource = state.rows).forEach { group ->
                        MarketCard {
                            MarketHeader(group, now)
                            if (group.rows.isNotEmpty()) WatchDivider()
                            CardRows(group.rows, open) { editing = true }
                        }
                    }
                } else if (list.isNotEmpty()) {
                    MarketCard { CardRows(list, open) { editing = true } }
                }
            }
            Caption("Refreshes every 20 seconds while this is open. Prices can be delayed by up to 15 minutes.", maxLines = 3)
            Caption("Only the tickers you watch (and what you type into the add box) are sent to Yahoo Finance, nothing from your messages.", maxLines = 4)
            Spacer(Modifier.height(Spacing.lg))
        }
    }

    val chartRow = chartSymbol?.let { symbol -> state.rows.firstOrNull { it.symbol == symbol } }
    if (chartRow != null) StockSheet(chartRow, onDismiss = { chartSymbol = null })

    if (editing) {
        FormSheet(
            title = "Edit watch list",
            onDismiss = { editing = false },
            asPage = true,
            primaryLabel = "Done",
            primaryEnabled = true,
            onPrimary = { editing = false }
        ) { WatchlistEditor() }
    }
}
