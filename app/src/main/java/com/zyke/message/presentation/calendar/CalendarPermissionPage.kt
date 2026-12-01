package com.zyke.message.presentation.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import com.zyke.message.presentation.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.zyke.message.R
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuitePermissionCopy
import com.zyke.message.presentation.calendar.CalendarContract.Intent
import com.zyke.message.presentation.common.OnboardingHero
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.theme.TypeRole

/**
 * What Zyke Calendar says before the system asks for the calendar: what it will read, that it stays on the phone, and one button.
 * Once the person said "don't ask again" the button opens the app's page in the phone's settings instead, because the system will not ask twice.
 */
@Composable
internal fun CalendarPermissionPage(permission: PermissionState, onIntent: (Intent) -> Unit, modifier: Modifier = Modifier) {
    val copy = SuitePermissionCopy.forApp(SuiteApps.CALENDAR) ?: return
    val blocked = permission == PermissionState.PERMANENTLY_DENIED
    OnboardingHero(
        icon = R.drawable.baseline_event_24,
        headline = copy.title,
        promise = if (blocked) BLOCKED_PROMISE else copy.body,
        primaryLabel = if (blocked) SuitePermissionCopy.SETTINGS_LABEL else SuitePermissionCopy.GRANT_LABEL,
        onPrimary = { onIntent(if (blocked) Intent.AppSettingsTapped else Intent.ReadAllowed) },
        modifier = modifier.statusBarsPadding(),
        footnote = copy.privacy,
        extra = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                copy.bullets.forEach { bullet ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top) {
                        Text("\u2713", Modifier.clearAndSetSemantics { }, style = TypeRole.body, color = MaterialTheme.colorScheme.primary)
                        Text(bullet, style = TypeRole.body, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }
    )
}

private const val BLOCKED_PROMISE = "Calendar access is turned off for Zyke. Allow it in the phone's settings to see your events."
