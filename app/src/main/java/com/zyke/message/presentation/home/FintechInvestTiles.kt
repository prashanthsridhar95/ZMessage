package com.zyke.message.presentation.home

import com.zyke.message.presentation.format.FormatCache
import com.zyke.message.presentation.common.FintechCard
import com.zyke.message.presentation.theme.Spacing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import com.zyke.message.presentation.common.CardHeader
import com.zyke.message.presentation.common.PrivateAmount
import com.zyke.message.presentation.motion.AnimatedAmount
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.zyke.message.domain.accounts.AccountSummary
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.messages.components.Caption
import java.util.Locale

private val PF_CHECK_REQUEST = com.zyke.message.domain.balance.BalanceEnquiry.PF_REQUEST_KEY

/** An account marked as a provident fund: a calmer tile that leads with what has been put in, not spending. */
@Composable
internal fun FundTile(
    fund: AccountSummary,
    pf: com.zyke.message.domain.pf.ProvidentFund?,
    onCheck: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit
) {
    val dayFormat = FormatCache.pattern("d MMM", Locale.getDefault())
    val asOf = fund.balanceAsOf
    val balance = fund.balance
    FintechCard(modifier, onClick = onOpen) {
        CardHeader("Provident fund  \u2022\u2022  ${fund.last4}")
        if (balance != null) {
            AnimatedAmount(balance, Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1, fit = true)
        } else {
            PrivateAmount("\u2014", Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1, fit = true)
        }
        Caption(if (asOf != null) "balance as of ${dayFormat.format(asOf)}" else "balance not stated", maxLines = 2)
        HorizontalDivider(Modifier.padding(vertical = Spacing.md), color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (fund.fromPassbook && pf != null) {
                Stat("Last added", pf.latest.added?.let { DisplayFormatters.rupees(it) } ?: "\u2014")
                Stat("Updated", FormatCache.pattern("d MMM yyyy", Locale.getDefault()).format(pf.latest.date))
                Stat("Updates", pf.updates.size.toString())
            } else {
                Stat("Added this cycle", DisplayFormatters.rupees(fund.received))
                Stat("Taken out", DisplayFormatters.rupees(fund.spent))
                Stat("Entries", fund.activityCount.toString())
            }
        }
        // The provident fund always shows its sheet first (the UAN is typed there); the slot still shows the progress.
        if (onCheck != null) {
            val (state, progress) = rememberCheckState(PF_CHECK_REQUEST, maxOf(pf?.balanceAt ?: 0L, fund.balanceAt))
            CheckBalanceRow("Check PF balance", state, progress, onCheck, Modifier.padding(top = Spacing.sm))
        }
    }
}

/** The provident fund: its balance when a passbook message states one, else what the latest update added. */
@Composable
internal fun PfTile(pf: com.zyke.message.domain.pf.ProvidentFund, onCheck: () -> Unit, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val dayFormat = FormatCache.pattern("d MMM yyyy", Locale.getDefault())
    val latest = pf.latest
    val asOf = pf.balanceAsOf
    val shown = pf.balance ?: latest.added
    FintechCard(modifier, onClick = onOpen) {
        CardHeader("Provident fund (EPF)")
        if (shown != null) {
            AnimatedAmount(shown, Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1, fit = true)
        } else {
            PrivateAmount("\u2014", Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1, fit = true)
        }
        Caption(
            if (pf.balance != null && asOf != null) "balance as of ${dayFormat.format(asOf)}"
            else "latest passbook update, ${dayFormat.format(latest.date)}. No balance stated yet.",
            maxLines = 2
        )
        HorizontalDivider(Modifier.padding(vertical = Spacing.md), color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("Last added", latest.added?.let { DisplayFormatters.rupees(it) } ?: "\u2014")
            Stat("Updated", dayFormat.format(latest.date))
            Stat("Updates", pf.updates.size.toString())
        }
        val (state, progress) = rememberCheckState(PF_CHECK_REQUEST, pf.balanceAt)
        CheckBalanceRow("Check PF balance", state, progress, onCheck, Modifier.padding(top = Spacing.sm))
    }
}
