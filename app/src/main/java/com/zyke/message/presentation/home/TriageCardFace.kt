package com.zyke.message.presentation.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.zyke.message.R
import com.zyke.message.domain.model.ClassifiedMessage
import com.zyke.message.domain.model.MessageContent
import com.zyke.message.domain.conversation.SenderLabel
import com.zyke.message.domain.triage.TriageCard
import com.zyke.message.domain.triage.TriageGestures
import com.zyke.message.domain.triage.TriageMove
import com.zyke.message.domain.triage.TriageTone
import com.zyke.message.presentation.common.CapFontScale
import com.zyke.message.presentation.common.SenderTitle
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.common.categoryText
import com.zyke.message.presentation.common.privateSpeech
import com.zyke.message.presentation.common.scaledLines
import com.zyke.message.presentation.common.tappable
import com.zyke.message.presentation.format.DisplayFormatters
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.messages.components.MerchantChip
import com.zyke.message.presentation.theme.AppColors
import com.zyke.message.presentation.theme.AppShapes
import com.zyke.message.presentation.theme.LocalTrueBlack
import com.zyke.message.presentation.theme.Spacing
import com.zyke.message.presentation.theme.Tonal
import com.zyke.message.presentation.theme.TypeRole
import com.zyke.message.presentation.theme.tonalFill

/** How firm the swipe tint gets at the line (the tints themselves are already quiet, so it can reach full). */
private const val HINT_ALPHA = 1f

/** The card: who and when, the category, the bold headline, the short summary, tags, and the footer. Its content is one spoken sentence with the four actions. */
@Composable
internal fun CardFace(
    card: TriageCard,
    message: ClassifiedMessage?,
    index: Int,
    count: Int,
    hint: TriageDeckState?,
    modifier: Modifier,
    onMove: (TriageMove) -> Unit,
    onCategory: () -> Unit,
    onOpen: () -> Unit,
    /** Home's inline deck: no category chip, a two-line headline and summary, no tags. */
    compact: Boolean = false
) {
    // On Home the card lies on the deck's container: a tonal step up, the smaller corner, no outline (a hairline only on true black).
    val shape = if (compact) AppShapes.control else AppShapes.card
    val face = if (compact) MaterialTheme.colorScheme.surfaceContainerHigh else lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.onSurface, 0.03f)
    val outlined = !compact || LocalTrueBlack.current
    val ink = MaterialTheme.colorScheme.onSurface
    val primary = MaterialTheme.colorScheme.primary
    // What letting go does: archiving is calm and neutral (never an alarm red), keeping takes the accent. Opaque mixes over the card's own face.
    val sweepTint = lerp(face, ink, 0.14f)
    val keepTint = lerp(face, primary, 0.2f)
    val spokenTags = card.tags.joinToString(", ") { it.text }
    val spoken = privateSpeech(
        buildString {
            append("Card ${index + 1} of $count. ").append(card.title)
            if (card.verified) append(", verified sender")
            append(". ").append(card.headline).append(". ").append(card.summary.replace('\n', '.').replace("..", "."))
            if (spokenTags.isNotEmpty()) append(". ").append(spokenTags)
        }
    )
    CapFontScale(1.3f) {
        Box(modifier.clip(shape).background(face).then(if (outlined) Modifier.border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), shape) else Modifier).clipToBounds()) {
            Column(Modifier.fillMaxSize().padding(Spacing.lg)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clearAndSetSemantics { }) {
                        if (message != null) {
                            MerchantChip(
                                message.merchant.logo, imageKey = message.merchant.imageKey, name = message.merchant.name,
                                originalName = message.merchant.originalName, size = 44.dp
                            )
                        } else Spacer(Modifier.size(44.dp))
                    }
                    Column(Modifier.weight(1f).padding(horizontal = Spacing.md).clearAndSetSemantics { }) {
                        SenderTitle(SenderLabel(card.title, card.verified), style = MaterialTheme.typography.titleSmall)
                        Caption(DisplayFormatters.listStamp(card.dateMillis))
                    }
                    if (!compact && message != null && message.content !is MessageContent.Otp) {
                        Box(
                            Modifier.heightIn(min = 48.dp).widthIn(max = 132.dp).tappable(onClick = onCategory, onClickLabel = "Change category"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                categoryText(message) + " ▾",
                                Modifier.background(tonalFill(Tonal.Raised), AppShapes.chip).padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().padding(top = Spacing.lg)
                        .semantics(mergeDescendants = true) {
                            contentDescription = spoken
                            customActions = listOf(
                                CustomAccessibilityAction("Sweep it") { onMove(TriageMove.SWEEP); true },
                                CustomAccessibilityAction("Got it") { onMove(TriageMove.KEEP); true },
                                CustomAccessibilityAction("Previous card") { onMove(TriageMove.PREVIOUS); true },
                                CustomAccessibilityAction("Next card") { onMove(TriageMove.NEXT); true }
                            )
                        }
                ) {
                    Text(
                        card.headline, style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                        color = if (compact) ink else MaterialTheme.colorScheme.primary, maxLines = if (compact) 2 else scaledLines(4), overflow = TextOverflow.Ellipsis
                    )
                    if (card.summary.isNotEmpty()) {
                        Text(
                            card.summary, Modifier.padding(top = Spacing.md), style = TypeRole.body, color = ink.copy(alpha = 0.86f),
                            maxLines = if (compact) 2 else scaledLines(6), overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!compact) TagRow(card, Modifier.padding(top = Spacing.md))
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(ink.copy(alpha = 0.08f)))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Caption("Summary by Zyke · on this phone", Modifier.weight(1f), maxLines = 2)
                    Box(Modifier.heightIn(min = 48.dp).tappable(onClick = onOpen, onClickLabel = "Open the message"), contentAlignment = Alignment.CenterEnd) {
                        Text(
                            "Open message ↗", Modifier.padding(start = Spacing.sm), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary, maxLines = 1
                        )
                    }
                }
            }
            if (hint != null) {
                // What letting go does, said by a tint, an icon and a word that firm up as the card nears the line: left sweeps, right keeps.
                Box(
                    Modifier.matchParentSize().graphicsLayer { alpha = (-hint.dragX / (hint.widthPx * TriageGestures.COMMIT_FRACTION)).coerceIn(0f, 1f) * HINT_ALPHA }
                        .background(sweepTint).clearAndSetSemantics { }
                ) {
                    Row(Modifier.padding(Spacing.lg), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Image(painter = painterResource(R.drawable.baseline_archive_24), contentDescription = null, modifier = Modifier.size(22.dp), colorFilter = ColorFilter.tint(ink))
                        Text("Sweep it", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ink)
                    }
                }
                Box(
                    Modifier.matchParentSize().graphicsLayer { alpha = (hint.dragX / (hint.widthPx * TriageGestures.COMMIT_FRACTION)).coerceIn(0f, 1f) * HINT_ALPHA }
                        .background(keepTint).clearAndSetSemantics { },
                    contentAlignment = Alignment.TopEnd
                ) {
                    Row(Modifier.padding(Spacing.lg), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Text("Got it", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ink)
                        Image(painter = painterResource(R.drawable.baseline_check_24), contentDescription = null, modifier = Modifier.size(22.dp), colorFilter = ColorFilter.tint(primary))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagRow(card: TriageCard, modifier: Modifier) {
    if (card.tags.isEmpty()) return
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        card.tags.forEach { tag ->
            val color = when (tag.tone) {
                TriageTone.GOOD -> AppColors.success
                TriageTone.WARNING -> AppColors.warning
                TriageTone.DANGER -> AppColors.danger
                TriageTone.NEUTRAL -> MaterialTheme.colorScheme.onSurface
            }
            Text(
                tag.text, Modifier.background(tonalFill(Tonal.Quiet), AppShapes.chip).padding(horizontal = Spacing.md, vertical = Spacing.xs),
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}
