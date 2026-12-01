package com.zyke.message.presentation.home

import androidx.compose.foundation.background
import com.zyke.message.presentation.motion.SkeletonBlock
import com.zyke.message.presentation.motion.fadeInOnce
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.Radius
import com.zyke.message.presentation.theme.Spacing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.zyke.message.presentation.common.headerContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp

private val HEADER_DECK_SKELETON = 150.dp
private val BODY_SKELETON_CARD = 140.dp
private val SKELETON_CIRCLE = 48.dp

/** The header while the first read is going: still blocks in the region's own ink, where the label, the figure and the deck will be. */
@Composable
internal fun HeaderSkeleton() {
    val ink = headerContentColor().copy(alpha = 0.14f)
    Column(
        Modifier.fillMaxWidth().fadeInOnce().clearAndSetSemantics { contentDescription = "Loading your accounts" },
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        Spacer(Modifier.fillMaxWidth(0.3f).height(Spacing.md).background(ink, AppShapes.chip))
        Spacer(Modifier.fillMaxWidth(0.6f).height(Spacing.xxxl).background(ink, AppShapes.chip))
        Spacer(Modifier.fillMaxWidth().height(HEADER_DECK_SKELETON).background(ink, AppShapes.card))
    }
}

/** The body while the first read is going: the action circles and two cards, still. */
@Composable
internal fun BodySkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().fadeInOnce().clearAndSetSemantics { contentDescription = "Loading" },
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            repeat(3) { SkeletonBlock(Modifier.size(SKELETON_CIRCLE), corner = SKELETON_CIRCLE / 2) }
        }
        SkeletonBlock(Modifier.fillMaxWidth().height(BODY_SKELETON_CARD), corner = Radius.card)
        SkeletonBlock(Modifier.fillMaxWidth().height(BODY_SKELETON_CARD), corner = Radius.card)
    }
}
