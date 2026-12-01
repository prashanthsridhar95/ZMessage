package com.zyke.message.presentation.home

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.insights.CancelGuides
import com.zyke.message.domain.insights.CancelledCharge
import com.zyke.message.domain.insights.CostShare
import com.zyke.message.domain.insights.SubscriptionLine
import com.zyke.message.domain.insights.SubscriptionOverview
import com.zyke.message.presentation.common.AdaptiveSheet
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.common.HIDDEN_AMOUNT
import com.zyke.message.presentation.common.LocalPrivacyMode
import com.zyke.message.presentation.common.PrivateAmount
import com.zyke.message.presentation.common.heading
import com.zyke.message.presentation.common.openExternally
import com.zyke.message.presentation.common.rememberGrowingState
import com.zyke.message.presentation.dashboard.components.ChartColors
import com.zyke.message.presentation.dashboard.components.MoneyLine
import com.zyke.message.presentation.dashboard.components.money
import com.zyke.message.presentation.dashboard.components.words
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.format.FormatCache
import com.zyke.message.presentation.messages.components.AmountText
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.RowTitle
import com.zyke.message.presentation.messages.components.mutedColor
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

private val DayMonth = FormatCache.pattern("d MMM", Locale.getDefault())

private fun plural(count: Int, one: String, many: String) = if (count == 1) "1 $one" else "$count $many"

/** A charge that came after the person said they had cancelled: the one thing here that may need action today. */
@Composable
internal fun ChargedAfterCancelling(
    charges: List<CancelledCharge>,
    onOpen: (CancelledCharge) -> Unit,
    onStillUsing: (CancelledCharge) -> Unit
) {
    val zone = remember { ZoneId.systemDefault() }
    FintechCard {
        Text(
            "Charged after you cancelled", Modifier.heading(),
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error
        )
        Caption("Worth a look before anything else. Was this expected?", Modifier.padding(top = 2.dp), maxLines = 2)
        charges.forEachIndexed { index, charge ->
            key(charge.reviewKey) {
                if (index > 0) HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                val on = DayMonth.format(Instant.ofEpochMilli(charge.message.message.date).atZone(zone).toLocalDate())
                val cancelledOn = DayMonth.format(charge.cancelledOn)
                val amount = DisplayFormatters.rupees(charge.amount)
                val spoken = if (LocalPrivacyMode.current.hidden) "${charge.name} charged on $on after you cancelled it on $cancelledOn, amount hidden"
                else "${charge.name} charged $amount on $on after you cancelled it on $cancelledOn"
                Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp).semantics(mergeDescendants = true) { contentDescription = spoken },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        RowTitle(charge.name)
                        Caption("Charged $on \u00b7 you marked it cancelled on $cancelledOn", maxLines = 3)
                    }
                    Spacer(Modifier.width(8.dp))
                    AmountText(amount, MaterialTheme.colorScheme.error)
                }
                ActionButtons(
                    listOf(
                        RowAction("Open message", ButtonStyle.TONAL, "Open the ${charge.name} charge") { onOpen(charge) },
                        RowAction("Still using it", ButtonStyle.OUTLINE, "I still use ${charge.name}, bring it back") { onStillUsing(charge) }
                    ),
                    Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubscriptionsHero(overview: SubscriptionOverview) {
    val count = overview.activeCount
    val yearly = DisplayFormatters.rupees(overview.yearlyTotal)
    val monthly = DisplayFormatters.rupees(overview.monthlyTotal)
    val worthALook = overview.lines.count { it.counts && it.hints.isNotEmpty() }
    val shares = remember(overview) { overview.costShares(5) }
    FintechCard {
        if (count == 0) {
            Caption("NOTHING ACTIVE")
            Text(
                "No active subscriptions", Modifier.padding(top = 4.dp).heading(),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary
            )
        } else {
            Caption("YOU PAY ABOUT")
            val hidden = LocalPrivacyMode.current.hidden
            val spoken = if (hidden) "About a year on ${plural(count, "subscription", "subscriptions")}, amounts hidden"
            else "About $yearly a year on ${plural(count, "subscription", "subscriptions")}, about $monthly a month"
            Column(Modifier.semantics(mergeDescendants = true) { contentDescription = spoken }) {
                FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.Bottom) {
                    Text("\u2248", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    PrivateAmount(
                        yearly, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary, maxLines = 1,
                        fit = true
                    )
                    Text("a year", Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.bodyMedium, color = mutedColor())
                }
                MoneyLine(
                    listOf(words("${plural(count, "subscription", "subscriptions")} \u00b7 about"), money(monthly), words("a month")),
                    Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, color = mutedColor(), moneyColor = mutedColor()
                )
            }
            if (shares.size > 1) CostBar(shares, Modifier.padding(top = 14.dp))
            if (worthALook > 0) {
                Caption(
                    "${if (worthALook == 1) "1 is" else "$worthALook are"} worth a second look",
                    Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/** The biggest few as one stacked bar, so the weight of each shows at a glance; a legend names them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CostBar(shares: List<CostShare>, modifier: Modifier = Modifier) {
    val grown by rememberGrowingState(1f)
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    val colors = shares.mapIndexed { i, s -> if (s.line == null) ChartColors.other else ChartColors.forRank(i) }
    val total = remember(shares) { shares.fold(java.math.BigDecimal.ZERO) { sum, s -> sum + s.yearly }.toFloat().coerceAtLeast(1f) }
    val spoken = "Share of the yearly cost: " + shares.joinToString(", ") { "${it.line?.label ?: "Others"} ${it.percent} percent" }
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = spoken }) {
        Canvas(Modifier.fillMaxWidth().height(12.dp).clearAndSetSemantics { }) {
            val gap = 2.dp.toPx()
            val usable = size.width - gap * (shares.size - 1)
            val radius = CornerRadius(size.height / 2f)
            drawRoundRect(track, Offset.Zero, size, radius)
            var x = 0f
            shares.forEachIndexed { i, s ->
                val w = (usable * (s.yearly.toFloat() / total) * grown).coerceAtLeast(0f)
                if (w > 0f) drawRoundRect(colors[i], Offset(x, 0f), Size(w, size.height), CornerRadius(minOf(radius.x, w / 2f)))
                x += w + gap
            }
        }
        FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            shares.forEachIndexed { i, s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(8.dp).height(8.dp).background(colors[i], RoundedCornerShape(4.dp)))
                    Spacer(Modifier.width(6.dp))
                    Caption("${s.line?.label ?: "Others"} ${s.percent}%")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FilterRow(filters: List<SubFilter>, selected: SubFilter, overview: SubscriptionOverview, onSelect: (SubFilter) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        filters.forEach { f ->
            val n = if (f.state == null) overview.lines.size else overview.count(f.state)
            FilterChip(
                selected = f == selected,
                onClick = { onSelect(f) },
                label = { Text("${f.label} $n", maxLines = 1) },
                modifier = Modifier.semantics { contentDescription = "${f.label}, ${plural(n, "subscription", "subscriptions")}" }
            )
        }
    }
}

/**
 * How to stop it: steps for the way it is paid, the details to quote, one-tap links that need no permission, and
 * "I've cancelled it", which marks the subscription cancelled (with Undo) and watches for a charge that comes after.
 */
@Composable
internal fun CancelSheet(line: SubscriptionLine, onDismiss: () -> Unit, onCancelled: () -> Unit) {
    val guide = remember(line.key, line.channel) { CancelGuides.guide(line.channel, line.name) }
    val reference = remember(line) { CancelGuides.reference(line) }
    val hidden = LocalPrivacyMode.current.hidden
    val context = LocalContext.current
    AdaptiveSheet(
        title = "Cancel ${line.label}",
        onDismiss = onDismiss,
        subtitle = "Looks like it is paid by ${line.channel.label}",
        contentSpacing = 12.dp,
        footer = {
            AppButton("I've cancelled it", onCancelled, Modifier.fillMaxWidth())
            Caption("Zyke Message cannot cancel for you. Mark it once you have, and it will tell you if a charge still comes.", maxLines = 3)
        }
    ) {
        Text(guide.title, Modifier.heading(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        guide.steps.forEachIndexed { index, step -> GuideStep(index + 1, step) }
        Caption(guide.tip, maxLines = 4)

        if (guide.offersPlayLink) {
            // Handed to the phone's browser or Play Store: this app makes no request of its own.
            AppButton(
                "Open Google Play subscriptions",
                { openExternally(context, CancelGuides.PLAY_SUBSCRIPTIONS_URL) },
                Modifier.fillMaxWidth().semantics { contentDescription = "Open the Google Play subscriptions page" },
                style = ButtonStyle.TONAL, size = ButtonSize.COMPACT
            )
        }

        Text("Details to quote", Modifier.heading(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        FintechCard {
            Text(
                if (hidden) reference.replace(Regex("₹[\\d,.]+"), HIDDEN_AMOUNT) else reference,
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface
            )
        }
        Caption("These come from the payments, never from the text of your messages.", maxLines = 2)
        AppButton(
            "Copy details",
            {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Subscription details", reference))
                Toast.makeText(context, "Details copied", Toast.LENGTH_SHORT).show()
            },
            Modifier.fillMaxWidth().semantics { contentDescription = "Copy the details of ${line.label} to the clipboard" },
            style = ButtonStyle.OUTLINE, size = ButtonSize.COMPACT
        )
    }
}

@Composable
private fun GuideStep(number: Int, text: String) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }) {
        Text(
            "$number.", Modifier.width(24.dp).clearAndSetSemantics { },
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary
        )
        Text(
            text,
            Modifier.weight(1f).semantics { contentDescription = "Step $number: $text" },
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface
        )
    }
}
