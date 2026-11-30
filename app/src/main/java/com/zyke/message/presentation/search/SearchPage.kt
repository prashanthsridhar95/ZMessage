package com.zyke.message.presentation.search

import com.zyke.message.domain.tour.TourAnchor
import com.zyke.message.presentation.tour.tourAnchor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zyke.message.R
import com.zyke.message.domain.markets.WatchlistRepository
import com.zyke.message.domain.search.SearchHit
import com.zyke.message.domain.search.SearchKind
import com.zyke.message.domain.search.SearchPages
import com.zyke.message.domain.search.SearchScope
import com.zyke.message.domain.search.SearchSources
import com.zyke.message.domain.search.SearchSuggestions
import com.zyke.message.presentation.common.AppPage
import com.zyke.message.presentation.common.EmptyState
import com.zyke.message.presentation.common.HIDDEN_AMOUNT
import com.zyke.message.presentation.common.LocalPrivacyMode
import com.zyke.message.presentation.common.PrivateAmount
import com.zyke.message.presentation.common.SearchField
import com.zyke.message.presentation.common.SearchRequest
import com.zyke.message.presentation.common.heading
import com.zyke.message.presentation.format.DateFormatters
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.home.HomeContract
import com.zyke.message.presentation.messages.components.MerchantChip
import com.zyke.message.presentation.messages.components.mutedColor
import com.zyke.message.presentation.theme.AppColors
import com.zyke.message.presentation.theme.IconSize
import com.zyke.message.presentation.theme.Radius
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.theme.TypeRole
import com.zyke.message.presentation.common.ErrorState
import com.zyke.message.presentation.common.LoadingState
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.motion.CrossfadeContent
import com.zyke.message.presentation.motion.itemMotion
import androidx.compose.foundation.layout.widthIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.StateFlow

private const val FOCUS_DELAY_MS = 300L

/**
 * Connects the search page to what the app already holds: the messages and plans the Home state carries, and the
 * stocks being watched. Nothing is read or loaded again for a search; [SearchViewModel] finds the results.
 */
@Composable
fun SearchRoute(
    home: StateFlow<HomeContract.State>,
    watchlist: WatchlistRepository,
    onOpen: (SearchHit) -> Unit,
    onDismiss: () -> Unit
) {
    val viewModel = LocalSearch.current
    val state by home.collectAsStateWithLifecycle()
    val watch by watchlist.watch.collectAsStateWithLifecycle()
    val developer by com.zyke.message.domain.diag.AppDeveloper.developerMode.collectAsStateWithLifecycle()
    val demo = com.zyke.message.domain.demo.AppDemo.active
    val sources = remember(state.messages, state.goalList, state.reminderList, state.events, state.accounts, watch, developer, demo) {
        SearchSources(
            messages = state.messages,
            goals = state.goalList,
            reminders = state.reminderList,
            events = state.events,
            accounts = state.accounts.accounts,
            watched = watch.symbols,
            developerMode = developer,
            demoMode = demo
        )
    }
    // The view model outlives the page, so each opening starts from an empty field; a rotation keeps what was typed.
    var fresh by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!fresh) {
            viewModel.onIntent(SearchContract.Intent.Opened)
            fresh = true
        }
    }
    LaunchedEffect(sources, state.cycle) { viewModel.onIntent(SearchContract.Intent.SourcesChanged(sources, state.cycle)) }
    // "Search messages for ..." from the Ask Zyke chat fills the field once.
    LaunchedEffect(SearchRequest.pending) {
        SearchRequest.pending?.let {
            viewModel.onIntent(SearchContract.Intent.QueryChanged(it))
            SearchRequest.pending = null
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SearchContract.Effect.Open -> onOpen(effect.hit)
            }
        }
    }
    val shown by viewModel.state.collectAsStateWithLifecycle()
    if (fresh) SearchPage(shown, viewModel::onIntent, onDismiss)
}

@Composable
fun SearchPage(state: SearchContract.State, onIntent: (SearchContract.Intent) -> Unit, onDismiss: () -> Unit) {
    val items = remember(state.query, state.results, state.resultsFor, state.expanded, state.scope, state.recents) { state.items() }
    AppPage("Search", onDismiss, floating = {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            SearchScreen(
                query = state.query,
                onQuery = { onIntent(SearchContract.Intent.QueryChanged(it)) },
                scope = state.scope,
                onScope = { onIntent(SearchContract.Intent.ScopeChanged(it)) },
                parsed = state.parsed,
                words = state.words,
                items = items,
                stage = state.stage,
                onRetry = { onIntent(SearchContract.Intent.RetryTapped) },
                today = state.today,
                zone = state.zone,
                onSearch = { onIntent(SearchContract.Intent.Submitted(it)) },
                onBack = onDismiss,
                onRunQuery = { onIntent(SearchContract.Intent.QueryRun(it)) },
                onRemoveRecent = { onIntent(SearchContract.Intent.RecentRemoved(it)) },
                onClearRecents = { onIntent(SearchContract.Intent.RecentsCleared) },
                onToggle = { onIntent(SearchContract.Intent.KindToggled(it)) },
                onHit = { onIntent(SearchContract.Intent.HitTapped(it)) },
                onJump = { onIntent(SearchContract.Intent.JumpTapped(it)) },
                ask = { com.zyke.message.presentation.ai.AskEntry(state.query, state.sources.messages, state.cycle) { onIntent(SearchContract.Intent.AnswerOpened(it)) } }
            )
        }
    }) {}
}

@Composable
private fun SearchScreen(
    query: String,
    onQuery: (String) -> Unit,
    scope: SearchScope,
    onScope: (SearchScope) -> Unit,
    parsed: com.zyke.message.domain.search.ParsedSearch,
    words: List<String>,
    items: List<SearchContract.Item>,
    stage: SearchContract.Stage,
    onRetry: () -> Unit,
    today: LocalDate,
    zone: ZoneId,
    onSearch: (String) -> Unit,
    onBack: () -> Unit,
    onRunQuery: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecents: () -> Unit,
    onToggle: (SearchKind) -> Unit,
    onHit: (SearchHit) -> Unit,
    onJump: (String) -> Unit,
    /** Room for the "Ask your money" row, which shows only when the on-device AI is on. */
    ask: @Composable () -> Unit = {}
) {
    val highlight = SpanStyle(
        fontWeight = FontWeight.Bold,
        background = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    )
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).statusBarsPadding().imePadding()
    ) {
        Row(Modifier.fillMaxWidth().padding(end = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clickable(role = Role.Button, onClickLabel = "Back", onClick = onBack), contentAlignment = Alignment.Center) {
                Image(
                    painterResource(R.drawable.baseline_arrow_back_24), contentDescription = "Back",
                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary)
                )
            }
            SearchField(
                query, onQuery, Modifier.weight(1f).tourAnchor(TourAnchor.SEARCH_FIELD),
                placeholder = "Search payments, accounts, bills", onSearch = onSearch, focusDelayMs = FOCUS_DELAY_MS
            )
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            SearchScope.entries.forEach { s -> QuickChip(s.label, selected = s == scope, onClick = { onScope(s) }) }
        }
        if (parsed.hasFilters) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.lg),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                parsed.chips.forEach { chip ->
                    QuickChip(chip.label, selected = false, removable = true, onClick = { onQuery(parsed.without(chip)) })
                }
            }
        }
        ask()
        CrossfadeContent(stage, Modifier.weight(1f).fillMaxWidth(), label = "search-stage") { shown ->
            when (shown) {
                SearchContract.Stage.LOADING -> LoadingState(Modifier.padding(top = Spacing.md), "Searching")
                SearchContract.Stage.ERROR -> ErrorState(
                    title = "Search did not finish", hint = "Nothing was lost. Try again.", onRetry = onRetry,
                    icon = R.drawable.ic_search_24
                )
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.lg, top = Spacing.xs, bottom = Spacing.xxl)
                ) {
                    items(items.distinctBy { it.key }, key = { it.key }, contentType = { it.type }) { item ->
                        Box(itemMotion()) {
                            when (item) {
                                is SearchContract.Item.Title -> SectionTitle(item, onClearRecents)
                                is SearchContract.Item.Recents -> RecentChips(item.queries, onRunQuery, onRemoveRecent)
                                SearchContract.Item.Suggestions -> FlowChips(
                                    SearchSuggestions.all.map { it.label to it.query }, onRunQuery
                                )
                                SearchContract.Item.Jump -> JumpTiles(onJump)
                                is SearchContract.Item.Hit -> HitRow(item.hit, words, highlight, today, zone) { onHit(item.hit) }
                                is SearchContract.Item.More -> MoreRow(item, onToggle)
                                is SearchContract.Item.Empty -> EmptyState(
                                    "No matches for \u201C${item.query}\u201D", "Try fewer words, or another spelling.",
                                    Modifier.padding(top = Spacing.lg, bottom = Spacing.sm), icon = R.drawable.ic_search_24
                                )
                                is SearchContract.Item.Tip -> TipRow(item.text) { onRunQuery(item.text) }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun SectionTitle(item: SearchContract.Item.Title, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
        Text(
            item.text.uppercase(),
            Modifier.heading(),
            style = TypeRole.section,
            color = mutedColor()
        )
        if (item.count != null) {
            Spacer(Modifier.width(Spacing.sm))
            Text(item.count.toString(), style = TypeRole.section, color = mutedColor())
        }
        Spacer(Modifier.weight(1f))
        if (item.action != null) {
            Box(
                Modifier.heightIn(min = 48.dp).tappable(onClick = onAction, onClickLabel = item.action).padding(horizontal = Spacing.sm),
                contentAlignment = Alignment.Center
            ) {
                Text(item.action, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** A pill to choose or remove. The outer box is 48dp tall so it is easy to hit; the pill inside is slimmer. */
@Composable
private fun QuickChip(label: String, selected: Boolean, onClick: () -> Unit, removable: Boolean = false) {
    val fill = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val ink = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
    Box(
        Modifier.heightIn(min = 48.dp)
            .semantics { if (removable) contentDescription = "$label filter, remove" }
            .tappable(onClick = onClick, role = if (removable) Role.Button else Role.Tab, onClickLabel = if (removable) "Remove filter" else null, tick = !removable),
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier.background(fill, RoundedCornerShape(Radius.control)).padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, color = ink, maxLines = 1)
            if (removable) {
                Spacer(Modifier.width(Spacing.xs))
                Image(
                    painterResource(R.drawable.baseline_close_24), contentDescription = null, modifier = Modifier.size(IconSize.sm),
                    colorFilter = ColorFilter.tint(ink)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowChips(options: List<Pair<String, String>>, onPick: (String) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        options.forEach { (label, query) -> QuickChip(label, selected = false, onClick = { onPick(query) }) }
    }
}

/**
 * The recent searches as chips that wrap: a tap searches again, the small cross takes one away. Every chip is one line and
 * 48 dp tall, so a row of them is level; "Clear all" sits in the header above.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecentChips(queries: List<String>, onRun: (String) -> Unit, onRemove: (String) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        queries.forEach { q ->
            Row(
                Modifier.heightIn(min = 48.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f), RoundedCornerShape(Radius.control)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.heightIn(min = 48.dp).widthIn(max = 220.dp)
                        .tappable(onClick = { onRun(q) }, onClickLabel = "Search again for $q")
                        .padding(start = Spacing.lg, end = Spacing.xs),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(q, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    Modifier.size(width = 40.dp, height = 48.dp)
                        .tappable(onClick = { onRemove(q) }, onClickLabel = "Remove $q from recent searches"),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painterResource(R.drawable.baseline_close_24), contentDescription = "Remove $q", modifier = Modifier.size(IconSize.sm),
                        colorFilter = ColorFilter.tint(mutedColor())
                    )
                }
            }
        }
    }
}

@Composable
private fun JumpTiles(onJump: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SearchPages.shortcuts.chunked(3).forEach { rowTiles ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                rowTiles.forEach { page ->
                    Column(
                        Modifier.weight(1f).heightIn(min = 76.dp)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f), RoundedCornerShape(Radius.control))
                            .tappable(onClick = { onJump(page.key) }, onClickLabel = "Open ${page.title}")
                            .padding(vertical = Spacing.md),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Image(
                            painterResource(pageIcon(page.key)), contentDescription = null, modifier = Modifier.size(IconSize.lg),
                            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary)
                        )
                        Text(
                            page.title, Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary, maxLines = 1
                        )
                    }
                }
                // A short last row keeps its tiles the same size as the others.
                repeat(3 - rowTiles.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun TipRow(text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).tappable(onClick = onClick, onClickLabel = "Try this search"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Try", style = MaterialTheme.typography.bodySmall, color = mutedColor())
        Spacer(Modifier.width(Spacing.md))
        Text(
            text, Modifier.border(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f), RoundedCornerShape(Radius.chip / 2)).padding(horizontal = Spacing.sm, vertical = Spacing.xs / 2),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun MoreRow(item: SearchContract.Item.More, onToggle: (SearchKind) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .tappable(onClick = { onToggle(item.kind) }, onClickLabel = if (item.expanded) "Show fewer" else "Show all ${item.total}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (item.expanded) "Show less" else "See all ${item.total}",
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun HitRow(hit: SearchHit, words: List<String>, highlight: SpanStyle, today: LocalDate, zone: ZoneId, onClick: () -> Unit) {
    val payment = hit.kind == SearchKind.MESSAGE || hit.kind == SearchKind.HAND_MADE
    // Stocks have nowhere to open to.
    val open = hit.kind != SearchKind.STOCK
    val title = remember(hit.title, words, highlight) { highlighted(hit.title, words, highlight) }
    val hidden = LocalPrivacyMode.current.hidden
    val dateText = remember(hit.date, today) {
        hit.date?.let { DateFormatters.dayHeader(LocalDate.ofInstant(Instant.ofEpochMilli(it), zone), today) }
    }
    val amountText = remember(hit.amount, hit.credit) {
        hit.amount?.let { (if (hit.credit) "+" else "−") + DisplayFormatters.rupees(it.replace(",", "")) }
    }
    val spoken = remember(hit, hidden, dateText, amountText) {
        listOfNotNull(
            hit.title, dateText, hit.category.takeIf { payment },
            if (payment) amountText?.let { if (hidden) "amount hidden" else if (hit.credit) "received $it" else "paid $it" } else null,
            hit.subtitle.takeIf { !payment && it.isNotBlank() }?.let { if (hidden) maskMoney(it) else it }
        ).joinToString(", ")
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .then(if (open) Modifier.tappable(onClick = onClick) else Modifier)
            .padding(vertical = Spacing.md)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(Modifier.weight(1f).clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically) {
            if (payment) {
                MerchantChip(hit.logo ?: com.zyke.message.domain.model.MerchantLogo.PERSON, size = 48.dp, imageKey = hit.imageKey, name = hit.title)
            } else {
                KindTile(hit)
            }
            Spacer(Modifier.width(Spacing.lg))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (payment) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (dateText != null) Text(dateText, style = MaterialTheme.typography.bodySmall, color = mutedColor(), maxLines = 1)
                        val category = hit.category
                        if (!category.isNullOrBlank()) {
                            Spacer(Modifier.width(Spacing.sm))
                            Text(
                                category,
                                Modifier.border(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f), RoundedCornerShape(Radius.chip / 2))
                                    .padding(horizontal = Spacing.xs),
                                style = MaterialTheme.typography.labelSmall, color = mutedColor(), maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else if (hit.subtitle.isNotBlank()) {
                    Text(
                        if (hidden) maskMoney(hit.subtitle) else hit.subtitle,
                        style = MaterialTheme.typography.bodySmall, color = mutedColor(), maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (payment && amountText != null) {
                Spacer(Modifier.width(Spacing.md))
                PrivateAmount(
                    amountText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (hit.credit) AppColors.success else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            } else if (open && !payment) {
                Image(
                    painterResource(R.drawable.baseline_chevron_right_24), contentDescription = null, modifier = Modifier.size(IconSize.md),
                    colorFilter = ColorFilter.tint(mutedColor())
                )
            }
        }
    }
}

@Composable
private fun KindTile(hit: SearchHit) {
    Box(
        Modifier.size(48.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f), RoundedCornerShape(Radius.chip)),
        contentAlignment = Alignment.Center
    ) {
        val icon = when (hit.kind) {
            SearchKind.ACCOUNT -> R.drawable.ic_accounts_24
            SearchKind.REMINDER -> R.drawable.baseline_receipt_24
            SearchKind.GOAL -> R.drawable.ic_goal_24
            SearchKind.EVENT -> R.drawable.baseline_event_24
            SearchKind.STOCK -> R.drawable.ic_trending_24
            SearchKind.SETTING -> R.drawable.baseline_settings_24
            SearchKind.PAGE -> pageIcon(hit.id)
            else -> null
        }
        if (icon != null) {
            Image(painterResource(icon), contentDescription = null, modifier = Modifier.size(IconSize.md), colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary))
        } else {
            Text("#", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
    }
}

private fun pageIcon(key: String): Int = when (key) {
    SearchPages.ACCOUNTS -> R.drawable.ic_accounts_24
    SearchPages.BILLS, SearchPages.REMINDERS, SearchPages.SUBSCRIPTIONS -> R.drawable.baseline_receipt_24
    SearchPages.INSIGHTS -> R.drawable.ic_insights_24
    SearchPages.MESSAGES -> R.drawable.baseline_message_24
    SearchPages.SETTINGS -> R.drawable.baseline_settings_24
    SearchPages.CALENDAR -> R.drawable.baseline_event_24
    SearchPages.GOALS -> R.drawable.ic_goal_24
    else -> R.drawable.ic_search_24
}

/** Hides every rupee figure in a line of text, for privacy mode. */
private fun maskMoney(text: String): String =
    text.split(' ').joinToString(" ") { if (it.startsWith("₹")) HIDDEN_AMOUNT else it }
