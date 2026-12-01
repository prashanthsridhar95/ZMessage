package com.zyke.message.presentation.contacts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteTopBar
import com.zyke.message.presentation.suite.rememberSuiteCollapse
import com.zyke.message.presentation.suite.suiteTopInset
import com.zyke.message.presentation.theme.Spacing

/**
 * A page pushed above the home (duplicates, settings) in the suite's language: the large collapsing title with a Back, and one lazy column of trays under it
 * on the paper, with the suite's gutter and the system bar cleared (there is no dock on these pages). Call it inside an `AppFullPage` and pass its `leave`
 * as [onBack], so the way back keeps its motion.
 */
@Composable
internal fun SuiteSubPage(title: String, subtitle: String?, onBack: () -> Unit, content: LazyListScope.() -> Unit) {
    val list = rememberLazyListState()
    val hasSubtitle = subtitle != null
    Box(Modifier.fillMaxSize().background(SuiteTheme.colors.paper)) {
        LazyColumn(
            Modifier.fillMaxSize(), list,
            contentPadding = PaddingValues(
                top = suiteTopInset(hasSubtitle), start = SuiteMetrics.gutter, end = SuiteMetrics.gutter,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + Spacing.xxl
            ),
            verticalArrangement = Arrangement.spacedBy(SuiteMetrics.blockGap), content = content
        )
        SuiteTopBar(
            title, rememberSuiteCollapse(list, hasSubtitle), Modifier.align(Alignment.TopCenter), subtitle = subtitle, onBack = onBack
        )
    }
}
