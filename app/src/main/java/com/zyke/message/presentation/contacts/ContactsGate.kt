package com.zyke.message.presentation.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.zyke.message.R
import com.zyke.message.domain.suite.PermissionState
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.domain.suite.SuitePermissionCopy
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.suite.SuiteActionButton
import com.zyke.message.presentation.suite.SuiteArt
import com.zyke.message.presentation.suite.SuiteEmptyState
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTray
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.Spacing

/**
 * The explanation shown before the system's contacts dialog (and, once the person has refused for good, the way to the app's settings), in the suite's
 * language: the people illustration, the one line of why, a tray of what the app reads and writes, one bold button and the privacy promise. The words are
 * `SuitePermissionCopy`. Nothing is asked until "Continue" is tapped. It is centred when it fits and scrolls when it does not (320 dp, large text).
 */
@Composable
fun ContactsGate(permission: PermissionState, onContinue: () -> Unit, onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    val copy = SuitePermissionCopy.forApp(SuiteApps.CONTACTS) ?: return
    val blocked = permission == PermissionState.PERMANENTLY_DENIED
    BoxWithConstraints(modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = maxHeight).verticalScroll(rememberScrollState()).padding(vertical = Spacing.xl),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SuiteEmptyState(
                if (blocked) "Contacts are switched off" else copy.title, if (blocked) BLOCKED_BODY else copy.body, SuiteArt.People
            )
            if (!blocked) {
                SuiteTray(Modifier.padding(horizontal = SuiteMetrics.gutter), title = "What it uses") {
                    copy.bullets.forEach { Bullet(it) }
                }
            }
            SuiteActionButton(
                if (blocked) SuitePermissionCopy.SETTINGS_LABEL else SuitePermissionCopy.GRANT_LABEL,
                if (blocked) onOpenSettings else onContinue,
                Modifier.fillMaxWidth().padding(horizontal = SuiteMetrics.gutter).padding(top = SuiteMetrics.blockGap)
            )
            Text(
                copy.privacy, Modifier.padding(horizontal = SuiteMetrics.gutter).padding(top = Spacing.md), style = SuiteType.caption,
                color = SuiteTheme.colors.muted, textAlign = TextAlign.Center, maxLines = 3
            )
        }
    }
}

@Composable
private fun Bullet(line: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.Top
    ) {
        SuiteIcon(R.drawable.baseline_check_24, tint = SuiteTheme.colors.accentInk)
        Text(line, style = SuiteType.body, maxLines = 4)
    }
}

private const val BLOCKED_BODY = "Allow contacts for Zyke in your phone's settings to see the people on this phone."
