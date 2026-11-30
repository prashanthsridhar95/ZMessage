package com.zyke.message.presentation.dialer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.dialer.CallingCodes
import com.zyke.message.domain.dialer.CallingCountry
import com.zyke.message.presentation.common.AppBottomSheet
import com.zyke.message.presentation.common.SearchField
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.mutedColor
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.Spacing

/**
 * A short, searchable list of country calling codes, as a sheet. Search matches the country's name, its two-letter code, or its
 * calling code (with or without a plus). Stateless apart from the text in the search box.
 */
@Composable
fun CountryPickerSheet(selectedIso: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query) { CallingCodes.search(query) }
    AppBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = Spacing.lg)) {
            Text("Country code", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            SearchField(query, { query = it }, Modifier.fillMaxWidth().padding(vertical = Spacing.sm), placeholder = "Search country or code", autoFocus = false)
            if (results.isEmpty()) {
                Caption("No country matches. A number typed with its own + and country code needs none.", Modifier.padding(vertical = Spacing.md), maxLines = 3)
            } else {
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 360.dp)) {
                    items(results, key = { it.iso }) { country -> CountryRow(country, country.iso == selectedIso) { onPick(country.iso) } }
                }
            }
        }
    }
}

@Composable
private fun CountryRow(country: CallingCountry, isSelected: Boolean, onClick: () -> Unit) {
    val tint = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(AppShapes.chip)
            .background(tint)
            .tappable(onClick, role = Role.RadioButton)
            .semantics { selected = isSelected }
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            country.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
        )
        Text(country.plusCode, Modifier.padding(start = Spacing.md), style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"), color = mutedColor(), maxLines = 1)
    }
}
