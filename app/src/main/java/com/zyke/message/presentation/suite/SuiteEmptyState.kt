package com.zyke.message.presentation.suite

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.heading
import com.zyke.message.presentation.theme.Spacing

/** The drawing an empty state shows: simple vector shapes in the app's accent, one per kind of place. */
enum class SuiteArt { Dial, People, Calendar, Search, Calls }

private val ArtWidth = 168.dp
private val ArtHeight = 120.dp

/**
 * The empty page of the suite: an illustration made of a few vector shapes in the accent on a wash pebble, a one-line [title] in sentence
 * case without a full stop, a [body] saying why it is empty and, when there is something to do, one secondary button ([actionLabel] with
 * [onAction]). The drawing is decoration and is skipped by screen readers.
 */
@Composable
fun SuiteEmptyState(
    title: String,
    body: String,
    art: SuiteArt,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = SuiteTheme.colors
    Column(modifier.fillMaxWidth().padding(Spacing.xl), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(ArtWidth, ArtHeight).clearAndSetSemantics { }) {
            drawPath(pebblePath(size), colors.washStrong)
            when (art) {
                SuiteArt.Dial -> drawDial(colors.accent)
                SuiteArt.People -> drawPerson(colors.accent)
                SuiteArt.Calendar -> drawCalendar(colors.accent, colors.paper)
                SuiteArt.Search -> drawSearch(colors.accent)
                SuiteArt.Calls -> drawCalls(colors.accent)
            }
        }
        Text(
            title, Modifier.heading().padding(top = Spacing.lg), style = SuiteType.headline, textAlign = TextAlign.Center,
            fontWeight = FontWeight.Bold
        )
        Text(
            body, Modifier.padding(top = Spacing.xs), style = SuiteType.caption, color = colors.muted, textAlign = TextAlign.Center,
            maxLines = 4
        )
        if (actionLabel != null && onAction != null) {
            SuiteActionButton(actionLabel, onAction, Modifier.padding(top = Spacing.lg), style = SuiteActionStyle.Secondary)
        }
    }
}

private fun DrawScope.drawDial(ink: Color) {
    val gap = size.height / 7f
    val dot = gap * 0.36f
    for (row in 0 until 3) {
        for (col in 0 until 3) {
            drawCircle(ink, dot, Offset(size.width / 2f + (col - 1) * gap * 1.4f, size.height * 0.3f + row * gap * 1.2f))
        }
    }
    drawRoundRect(ink, Offset(size.width / 2f - gap * 1.6f, size.height * 0.78f), Size(gap * 3.2f, gap * 0.9f), CornerRadius(gap))
}

private fun DrawScope.drawPerson(ink: Color) {
    val unit = size.height / 6f
    drawCircle(ink, unit * 1.2f, Offset(size.width / 2f, size.height * 0.36f))
    drawRoundRect(
        ink, Offset(size.width / 2f - unit * 2.2f, size.height * 0.58f), Size(unit * 4.4f, unit * 2.2f), CornerRadius(unit * 1.6f)
    )
}

private fun DrawScope.drawCalendar(ink: Color, paper: Color) {
    val unit = size.height / 6f
    val left = size.width / 2f - unit * 2.4f
    val top = size.height * 0.26f
    drawRoundRect(ink, Offset(left, top), Size(unit * 4.8f, unit * 3.6f), CornerRadius(unit * 0.7f))
    drawRect(paper, Offset(left + unit * 0.4f, top + unit * 1.1f), Size(unit * 4f, unit * 2.1f))
    drawRoundRect(ink, Offset(left + unit * 2.8f, top + unit * 1.9f), Size(unit * 0.9f, unit * 0.9f), CornerRadius(unit * 0.3f))
    drawRect(ink, Offset(left + unit * 1.0f, top - unit * 0.4f), Size(unit * 0.4f, unit * 0.9f))
    drawRect(ink, Offset(left + unit * 3.4f, top - unit * 0.4f), Size(unit * 0.4f, unit * 0.9f))
}

private fun DrawScope.drawSearch(ink: Color) {
    val unit = size.height / 6f
    val center = Offset(size.width / 2f - unit * 0.4f, size.height * 0.45f)
    drawCircle(ink, unit * 1.5f, center, style = Stroke(unit * 0.5f))
    drawLine(ink, center + Offset(unit * 1.1f, unit * 1.1f), center + Offset(unit * 2.3f, unit * 2.3f), strokeWidth = unit * 0.6f)
}

private fun DrawScope.drawCalls(ink: Color) {
    val unit = size.height / 6f
    for (line in 0 until 3) {
        val top = size.height * 0.28f + line * unit * 1.3f
        drawCircle(ink, unit * 0.35f, Offset(size.width / 2f - unit * 2.2f, top + unit * 0.35f))
        drawRoundRect(
            ink, Offset(size.width / 2f - unit * 1.4f, top), Size(unit * (3.8f - line * 0.7f), unit * 0.7f), CornerRadius(unit * 0.35f)
        )
    }
}
