package com.zyke.message.presentation.markets

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.markets.CurrencySymbols
import com.zyke.message.domain.markets.MarketKind
import com.zyke.message.domain.markets.MarketRow
import com.zyke.message.domain.markets.MarketState
import com.zyke.message.presentation.format.FormatCache
import com.zyke.message.presentation.home.Danger
import com.zyke.message.presentation.home.Good
import com.zyke.message.presentation.messages.components.mutedColor
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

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

internal fun spoken(row: MarketRow): String {
    val move = when {
        row.isUp -> "up ${row.changePercent?.abs()?.toPlainString()} percent"
        row.isDown -> "down ${row.changePercent?.abs()?.toPlainString()} percent"
        else -> "unchanged"
    }
    return "${row.label} ${priceText(row)}, $move"
}

@Composable
internal fun moveColor(row: MarketRow): Color = when {
    row.isUp -> Good
    row.isDown -> Danger
    else -> mutedColor()
}

internal const val TABULAR = "tnum"
internal val ROW_HEIGHT = 56.dp
internal val MINI_WIDTH = 168.dp
internal val MINI_WIDTH_NARROW = 148.dp
internal val MINI_BADGE = 28.dp
internal const val MINI_MAX = 8

/** "+416.15" with a real minus sign, or null when the service gave no previous close. */
private fun signedChange(row: MarketRow): String? =
    row.change?.let { (if (it.signum() >= 0) "+" else "−") + changeAmount(row, it.abs()) }

internal fun signedPercent(row: MarketRow, brackets: Boolean = true): String? =
    row.changePercent?.let {
        val text = (if (it.signum() >= 0) "+" else "−") + it.abs().toPlainString() + "%"
        if (brackets) "($text)" else text
    }

/** "+2.70 (+1.04%)": the signs say it without the colour. Blank when nothing is known. */
internal fun moveLine(row: MarketRow): String = listOfNotNull(signedChange(row), signedPercent(row)).joinToString(" ")

/** The small grey line under a name: its exchange, or for the dollar and gold what they measure. Nothing when unknown. */
internal fun subLine(row: MarketRow): String =
    row.exchange.ifBlank { if (row.kind == MarketKind.STOCK || row.kind == MarketKind.INDEX) "" else row.detail }

private fun clock(pattern: String, millis: Long): String =
    FormatCache.pattern(pattern, Locale.getDefault()).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

/** The quiet state line: when the prices last arrived, and that they are the last ones when the service cannot be reached. */
internal fun statusText(state: MarketState, pattern: String): String {
    val at = state.updatedAt?.let { clock(pattern, it) }
    return when {
        state.offline && at != null -> "Offline · updated $at"
        state.offline -> "Offline"
        at != null -> "Updated $at"
        state.loading -> "Updating…"
        else -> ""
    }
}
