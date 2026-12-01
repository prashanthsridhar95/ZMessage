package com.zyke.message.presentation.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.zyke.message.R
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuitePermissionCopy
import com.zyke.message.presentation.common.OnboardingHero
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.theme.TypeRole

/**
 * The explanation shown before the system's contacts dialog (and, once the person has refused for good, the way to the app's settings).
 * The words are `SuitePermissionCopy`; this only lays them out in the app's one onboarding page. Nothing is asked until "Continue" is tapped.
 */
@Composable
fun ContactsGate(permission: PermissionState, onContinue: () -> Unit, onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    val copy = SuitePermissionCopy.forApp(SuiteApps.CONTACTS) ?: return
    val blocked = permission == PermissionState.PERMANENTLY_DENIED
    OnboardingHero(
        icon = R.drawable.baseline_group_24,
        headline = if (blocked) "Contacts are switched off" else copy.title,
        promise = if (blocked) "Allow contacts for Zyke in your phone's settings to see the people on this phone." else copy.body,
        primaryLabel = if (blocked) SuitePermissionCopy.SETTINGS_LABEL else SuitePermissionCopy.GRANT_LABEL,
        onPrimary = if (blocked) onOpenSettings else onContinue,
        modifier = modifier,
        footnote = copy.privacy,
        extra = if (blocked) null else ({ Bullets(copy.bullets) })
    )
}

@Composable
private fun Bullets(items: List<String>) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        items.forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top) {
                ContactIcon(R.drawable.baseline_check_24)
                Text(line, style = TypeRole.body, color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}
