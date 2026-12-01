package com.zyke.message.presentation.suite

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.zyke.message.R
import com.zyke.message.domain.suite.SuiteApps
import com.zyke.message.presentation.common.EmptyState
import com.zyke.message.presentation.theme.Spacing

/**
 * What a suite app shows until its feature is built: a calm "coming soon" card. Nothing can reach it while the app is not ready (its
 * launcher icon is disabled and no link is routed to it); a feature replaces it by overriding [SuiteAppActivity.Content].
 */
@Composable
fun SuitePlaceholder(app: SuiteApps, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().systemBarsPadding().padding(Spacing.lg), contentAlignment = Alignment.Center) {
            EmptyState(
                title = "${app.label} is coming soon",
                body = "This app is being built. Everything in it will stay on this phone.",
                icon = R.drawable.ic_info_24
            )
        }
    }
}
