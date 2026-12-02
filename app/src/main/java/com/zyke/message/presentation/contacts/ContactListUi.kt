package com.zyke.message.presentation.contacts

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import com.zyke.message.presentation.motion.EnterGate
import com.zyke.message.presentation.motion.rememberHaptics
import com.zyke.message.presentation.suite.suiteEnter
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.suite.PebbleShape
import com.zyke.message.presentation.suite.SuiteIcon
import com.zyke.message.presentation.suite.SuiteIcons
import com.zyke.message.presentation.suite.SuiteLedger
import com.zyke.message.presentation.suite.SuiteMetrics
import com.zyke.message.presentation.suite.SuiteTheme
import com.zyke.message.presentation.suite.SuiteType
import com.zyke.message.presentation.theme.IconSize
import com.zyke.message.presentation.theme.Radius
import com.zyke.message.presentation.theme.Spacing
import kotlinx.coroutines.launch

/** A list grouped under its letters, `#` last: what `ContactPresentation.sections` gives. */
internal typealias ContactSections = List<Pair<Char, List<ContactSummary>>>

private val RailWidth = 28.dp
private val BubbleSize = 56.dp
private val BubbleGap = 12.dp
private val BadgeSize = 32.dp
private val ListAvatar = 44.dp
private val RowMinHeight = 64.dp
private val DividerInset = SuiteMetrics.gutter + ListAvatar + Spacing.lg

/** The shape of row [index] of [count] in a stack that reads as one tray: the corners are rounded on the first and the last row. */
internal fun stackShape(index: Int, count: Int): Shape {
    val top = if (index == 0) Radius.card else 0.dp
    val bottom = if (index == count - 1) Radius.card else 0.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

/**
 * The A-Z part of a list: per letter a sticky header (a small pebble with the letter) and its people as a stack of rows that reads as one tray but
 * stays lazy, so a very large address book composes only what is on screen. Rows have stable keys (the contact id); a small gap ends each letter.
 */
@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.contactSections(
    sections: ContactSections,
    onOpen: (ContactSummary) -> Unit,
    gate: EnterGate? = null,
    onCall: ((ContactSummary) -> Unit)? = null,
    onMessage: ((ContactSummary) -> Unit)? = null
) {
    sections.forEachIndexed { sectionIndex, (letter, people) ->
        stickyHeader(key = "h$letter", contentType = "letter") { LetterHeader(letter) }
        itemsIndexed(people, key = { _, person -> person.id }, contentType = { _, _ -> "contact" }) { index, person ->
            val enter = if (gate != null && sectionIndex == 0) Modifier.suiteEnter(gate, index + ENTRANCE_HEAD) else Modifier
            ContactRow(
                person, { onOpen(person) }, enter, shape = stackShape(index, people.size), divider = index > 0,
                onCall = onCall?.let { call -> { call(person) } }, onMessage = onMessage?.let { message -> { message(person) } }
            )
        }
        item(key = "gap$letter", contentType = "gap") { Spacer(Modifier.size(Spacing.sm)) }
    }
}

/** How many items (search, accounts, favourites) enter before the first person, so the stagger continues down the page. */
private const val ENTRANCE_HEAD = 3

/** For each section the position of its header in the lazy list: [offset] items before, then a header, its people and the gap. */
internal fun sectionStarts(sections: ContactSections, offset: Int = 0): List<Int> {
    var next = offset
    return sections.map { (_, people) -> next.also { next += 2 + people.size } }
}

/** The letter of a section: a small wash pebble on the paper, which also covers the rows that scroll under it. */
@Composable
private fun LetterHeader(letter: Char) {
    val colors = SuiteTheme.colors
    Row(
        Modifier.fillMaxWidth().background(colors.paper).padding(vertical = Spacing.sm).semantics { heading() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(BadgeSize).clip(PebbleShape).background(colors.washStrong), contentAlignment = Alignment.Center) {
            Text(letter.toString(), style = SuiteType.label, color = colors.accentInk, maxLines = 1)
        }
    }
}

/**
 * One person: avatar, name (up to two lines) and the number (or what else identifies them); a star when a favourite. The whole row is one
 * button. Inside a stack ([shape], [divider]) it is a row of a tray. [highlight] marks what a search matched in the name and the number.
 * With [onCall] and [onMessage] the row swipes: right calls, left messages (it springs back; the action opens the dialer or the composer).
 */
@Composable
internal fun ContactRow(
    contact: ContactSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = contact.primaryNumber,
    shape: Shape = RectangleShape,
    divider: Boolean = false,
    highlight: String = "",
    onCall: (() -> Unit)? = null,
    onMessage: (() -> Unit)? = null
) {
    val colors = SuiteTheme.colors
    Column(modifier.fillMaxWidth().clip(shape).background(colors.tray)) {
        if (divider) SuiteLedger(inset = DividerInset)
        ContactSwipeActions(onCall != null && onMessage != null && contact.primaryNumber != null, onCall, onMessage) {
            Row(
                Modifier.fillMaxWidth().background(colors.tray).heightIn(min = RowMinHeight)
                    .clickable(role = Role.Button, onClickLabel = "Open ${contact.displayName.ifEmpty { "contact" }}", onClick = onClick)
                    .padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.CenterVertically
            ) {
                ContactAvatar(contact.displayName, contact.id, contact.hasPhoto, ListAvatar)
                Column(Modifier.weight(1f)) {
                    Text(
                        marked(contact.displayName.ifEmpty { "No name" }, highlight), style = SuiteType.title, maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle != null) {
                        Text(
                            marked(subtitle, highlight), style = SuiteType.caption, color = colors.muted, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (contact.starred) SuiteIcon(SuiteIcons.Star, tint = colors.accentInk, size = IconSize.sm)
            }
        }
    }
}

/** [text] with the first place [query] occurs (case ignored) in bold accent ink on the strong wash; the text itself when it does not. */
@Composable
private fun marked(text: String, query: String): AnnotatedString {
    val colors = SuiteTheme.colors
    return remember(text, query, colors) {
        val needle = query.trim()
        val at = if (needle.isEmpty()) -1 else text.indexOf(needle, ignoreCase = true)
        if (at < 0) {
            AnnotatedString(text)
        } else {
            buildAnnotatedString {
                append(text.substring(0, at))
                withStyle(SpanStyle(color = colors.accentInk, fontWeight = FontWeight.Bold, background = colors.washStrong)) {
                    append(text.substring(at, at + needle.length))
                }
                append(text.substring(at + needle.length))
            }
        }
    }
}

/** Swipe right to call, left to message: the row follows the finger over a coloured bar with the word, ticks when it fires and springs back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContactSwipeActions(enabled: Boolean, onCall: (() -> Unit)?, onMessage: (() -> Unit)?, content: @Composable () -> Unit) {
    if (!enabled) {
        content()
        return
    }
    val haptics = rememberHaptics()
    val call by rememberUpdatedState(onCall)
    val message by rememberUpdatedState(onMessage)
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        when (value) {
            SwipeToDismissBoxValue.StartToEnd -> call?.let { haptics.confirm(); it() }
            SwipeToDismissBoxValue.EndToStart -> message?.let { haptics.confirm(); it() }
            SwipeToDismissBoxValue.Settled -> Unit
        }
        false
    })
    val actions = listOf(
        CustomAccessibilityAction("Call") { call?.invoke(); call != null },
        CustomAccessibilityAction("Message") { message?.invoke(); message != null }
    )
    SwipeToDismissBox(
        state, backgroundContent = { ContactSwipeBar(state.dismissDirection) },
        content = { Box(Modifier.semantics { customActions = actions }) { content() } }
    )
}

@Composable
private fun ContactSwipeBar(direction: SwipeToDismissBoxValue) {
    val colors = SuiteTheme.colors
    val calling = direction == SwipeToDismissBoxValue.StartToEnd
    if (direction == SwipeToDismissBoxValue.Settled) {
        Box(Modifier.fillMaxSize())
        return
    }
    Row(
        Modifier.fillMaxSize().background(if (calling) colors.accent else colors.washStrong).padding(horizontal = SuiteMetrics.gutter),
        horizontalArrangement = if (calling) Arrangement.Start else Arrangement.End, verticalAlignment = Alignment.CenterVertically
    ) {
        val ink = if (calling) colors.onAccent else colors.accentInk
        SuiteIcon(if (calling) SuiteIcons.Call else SuiteIcons.Sms, tint = ink)
        Text(if (calling) "Call" else "Message", Modifier.padding(start = Spacing.sm), style = SuiteType.label, color = ink, maxLines = 1)
    }
}

/**
 * The fast scroller: the letters present, stacked on the end edge ([modifier] sets where it stands, clear of the title and the bar). Touching or
 * dragging jumps the list, and a big letter bubble floats beside the finger while it is down, with a tick for each new letter. Hidden from
 * screen readers, who have the sticky headers.
 */
@Composable
internal fun AlphabetIndex(letters: List<Char>, starts: List<Int>, state: LazyListState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val colors = SuiteTheme.colors
    var active by remember { mutableIntStateOf(NONE) }
    var fingerY by remember { mutableFloatStateOf(0f) }
    fun jump(y: Float, height: Int) {
        if (height <= 0) return
        val index = (y / height * letters.size).toInt().coerceIn(0, letters.lastIndex)
        if (index != active) {
            active = index
            haptics.tick()
            scope.launch { state.scrollToItem(starts[index]) }
        }
        fingerY = y.coerceIn(0f, height.toFloat())
    }
    Box(modifier.width(RailWidth)) {
        Column(
            Modifier.fillMaxSize().clearAndSetSemantics { }
                .pointerInput(letters) { detectTapGestures(onPress = { at -> jump(at.y, size.height); tryAwaitRelease(); active = NONE }) }
                .pointerInput(letters) {
                    detectDragGestures(
                        onDragStart = { at -> jump(at.y, size.height) },
                        onDragEnd = { active = NONE }, onDragCancel = { active = NONE },
                        onDrag = { change, _ -> jump(change.position.y, size.height) }
                    )
                }
                .padding(end = Spacing.xs),
            verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.End
        ) {
            letters.forEachIndexed { index, letter ->
                val on = index == active
                Text(
                    letter.toString(), style = SuiteType.overline, color = if (on) colors.accent else colors.accentInk, maxLines = 1,
                    fontWeight = if (on) FontWeight.ExtraBold else null
                )
            }
        }
        if (active != NONE) {
            Box(
                Modifier.requiredSize(BubbleSize)
                    .offset { IntOffset(-(BubbleSize + BubbleGap).roundToPx(), fingerY.toInt() - BubbleSize.roundToPx() / 2) }
                    .clip(PebbleShape).background(colors.accent),
                contentAlignment = Alignment.Center
            ) {
                Text(letters[active].toString(), style = SuiteType.display, color = colors.onAccent, maxLines = 1)
            }
        }
    }
}

private const val NONE = -1
