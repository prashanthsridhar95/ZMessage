package com.zyke.message.presentation.dashboard.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.geometry.CornerRadius
import com.zyke.message.presentation.theme.Spacing
import androidx.compose.ui.draw.drawBehind
import com.zyke.message.presentation.common.fullWidthClickable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.zyke.message.presentation.common.AppButton
import com.zyke.message.presentation.common.ButtonSize
import com.zyke.message.presentation.common.ButtonStyle
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.dashboard.CategoryTotal
import com.zyke.message.domain.dashboard.FlowDirection
import com.zyke.message.domain.dashboard.SourceTotal
import com.zyke.message.domain.dashboard.VendorSummary
import com.zyke.message.presentation.format.DateFormatters
import com.zyke.message.presentation.common.rememberGrowingState
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.format.displayName
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.MerchantChip
import com.zyke.message.presentation.messages.components.RowTitle
import com.zyke.message.presentation.messages.components.mutedColor
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

@Composable
internal fun CategoryRow(
    item: CategoryTotal,
    total: BigDecimal,
    color: Color,
    selected: Boolean,
    canSetBudget: Boolean,
    direction: FlowDirection,
    onClick: () -> Unit,
    onEditBudget: () -> Unit,
    modifier: Modifier = Modifier,
    /** The share of the whole, in whole percent, worked out with the others so they add up to 100; null works it out here. */
    percent: Int? = null
) {
    val budget = item.budget
    Column(
        modifier
            .fillMaxWidth()
            .fullWidthClickable(onClickLabel = "Show ${item.category.displayString} payments", onClick = onClick)
            .padding(vertical = Spacing.sm)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(color, CircleShape))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RowTitle(
                        item.category.displayString,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                    )
                    if (selected) {
                        Image(
                            modifier = Modifier.padding(start = 6.dp).size(16.dp),
                            painter = painterResource(R.drawable.baseline_check_24),
                            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
                            contentDescription = "Filtering by this category"
                        )
                    }
                }
                Caption(
                    if (item.count == 0) "Nothing yet"
                    else "${direction.countLabel(item.count)} · ${percent ?: (item.total.fractionOf(total) * 100).roundToInt()}%"
                )
            }
            Spacer(Modifier.width(12.dp))
            MoneyText(item.total, MaterialTheme.typography.bodyLarge, MaterialTheme.colorScheme.primary)
        }

        if (budget != null) {
            BudgetMeter(item, budget, onEditBudget, canSetBudget)
        } else {
            ShareBar(item.total.fractionOf(total), color = color)
            if (canSetBudget) {
                AppButton("Set monthly budget", onEditBudget, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
            }
        }
    }
}

/** Progress against a monthly limit: amber from 80%, red once over. */
@Composable
private fun BudgetMeter(item: CategoryTotal, budget: BigDecimal, onEdit: () -> Unit, editable: Boolean) {
    val used = item.usedFraction ?: 0.0
    val over = used > 1.0
    val color = when {
        over -> MaterialTheme.colorScheme.error
        used >= 0.8 -> ChartColors.warning
        else -> MaterialTheme.colorScheme.primary
    }
    val remaining = item.remaining ?: BigDecimal.ZERO

    ShareBar(used.toFloat(), color = color)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Caption(
            text = if (over) "${DisplayFormatters.rupees(remaining.negate())} over ${DisplayFormatters.rupees(budget)} budget"
            else "${DisplayFormatters.rupees(remaining)} left of ${DisplayFormatters.rupees(budget)}",
            modifier = Modifier.weight(1f).padding(top = 4.dp),
            color = if (over) MaterialTheme.colorScheme.error else mutedColor(),
            maxLines = 2
        )
        if (editable) {
            AppButton("Edit", onEdit, style = ButtonStyle.TEXT, size = ButtonSize.COMPACT)
        }
    }
}

@Composable
internal fun ShareBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    // Held as State and read only while drawing: a frame repaints the bar, it does not recompose it.
    val shown = rememberGrowingState(fraction.coerceIn(0.01f, 1f))
    Box(
        modifier
            .padding(top = 6.dp)
            .fillMaxWidth()
            .height(4.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), RoundedCornerShape(2.dp))
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRoundRect(
                        color,
                        size = androidx.compose.ui.geometry.Size(size.width * shown.value.coerceAtLeast(0.01f), size.height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
                    )
                }
        )
    }
}

/** A vendor with its total; tap to see the latest payments to it. */
@Composable
internal fun VendorRow(
    vendor: VendorSummary,
    total: BigDecimal,
    expanded: Boolean,
    direction: FlowDirection,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val last = Instant.ofEpochMilli(vendor.lastEpochMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    val motion = com.zyke.message.presentation.motion.rememberMotion()
    Column(
        modifier
            .fillMaxWidth()
            .animateContentSize(motion.gentle())
            .fullWidthClickable(onClickLabel = if (expanded) "Hide payments" else "Show payments", onClick = onClick)
            .padding(vertical = Spacing.sm)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MerchantChip(vendor.merchant.logo, imageKey = vendor.merchant.imageKey, name = vendor.merchant.name, originalName = vendor.merchant.originalName, description = vendor.merchant.name, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                RowTitle(vendor.merchant.displayName)
                Caption("${vendor.merchant.category.displayString} · ${direction.countLabel(vendor.count)}")
                Caption("Last ${DateFormatters.dayHeader(last).substringBefore(",")}")
            }
            Spacer(Modifier.width(12.dp))
            MoneyText(vendor.total, MaterialTheme.typography.bodyLarge, MaterialTheme.colorScheme.primary)
        }
        ShareBar(vendor.total.fractionOf(total), Modifier.padding(start = 56.dp))

        if (expanded) {
            Column(Modifier.padding(start = 56.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                vendor.recent.forEach { payment ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Caption(DateFormatters.detailTimestamp(payment.epochMillis), color = MaterialTheme.colorScheme.secondary)
                            Caption(payment.source)
                        }
                        Spacer(Modifier.width(12.dp))
                        MoneyText(payment.amount, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.secondary)
                    }
                }
                if (vendor.count > vendor.recent.size) {
                    Caption("+ ${vendor.count - vendor.recent.size} older")
                }
            }
        }
    }
}

@Composable
internal fun SourceRow(item: SourceTotal, total: BigDecimal, direction: FlowDirection, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                RowTitle(item.label, color = MaterialTheme.colorScheme.secondary)
                Caption(direction.countLabel(item.count))
            }
            Spacer(Modifier.width(12.dp))
            MoneyText(item.total, MaterialTheme.typography.bodyLarge, MaterialTheme.colorScheme.primary)
        }
        ShareBar(item.total.fractionOf(total))
    }
}
