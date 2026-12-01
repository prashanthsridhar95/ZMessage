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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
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
internal fun LazyListScope.contactSections(sections: ContactSections, onOpen: (ContactSummary) -> Unit) {
    sections.forEach { (letter, people) ->
        stickyHeader(key = "h$letter", contentType = "letter") { LetterHeader(letter) }
        itemsIndexed(people, key = { _, person -> person.id }, contentType = { _, _ -> "contact" }) { index, person ->
            ContactRow(person, { onOpen(person) }, shape = stackShape(index, people.size), divider = index > 0)
        }
        item(key = "gap$letter", contentType = "gap") { Spacer(Modifier.size(Spacing.sm)) }
    }
}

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
 * button. Inside a stack ([shape], [divider]) it is a row of a tray.
 */
@Composable
internal fun ContactRow(
    contact: ContactSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = contact.primaryNumber,
    shape: Shape = RectangleShape,
    divider: Boolean = false
) {
    val colors = SuiteTheme.colors
    Column(modifier.fillMaxWidth().clip(shape).background(colors.tray)) {
        if (divider) SuiteLedger(inset = DividerInset)
        Row(
            Modifier.fillMaxWidth().heightIn(min = RowMinHeight)
                .clickable(role = Role.Button, onClickLabel = "Open ${contact.displayName.ifEmpty { "contact" }}", onClick = onClick)
                .padding(horizontal = SuiteMetrics.gutter, vertical = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.CenterVertically
        ) {
            ContactAvatar(contact.displayName, contact.id, contact.hasPhoto, ListAvatar)
            Column(Modifier.weight(1f)) {
                Text(contact.displayName.ifEmpty { "No name" }, style = SuiteType.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(subtitle, style = SuiteType.caption, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (contact.starred) SuiteIcon(SuiteIcons.Star, tint = colors.accentInk, size = IconSize.sm)
        }
    }
}

/**
 * The fast scroller: the letters present, stacked on the end edge ([modifier] sets where it stands, clear of the title and the dock). Touching or
 * dragging jumps the list; hidden from screen readers, who have the sticky headers.
 */
@Composable
internal fun AlphabetIndex(letters: List<Char>, starts: List<Int>, state: LazyListState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    fun jump(y: Float, height: Int) {
        if (height <= 0) return
        val index = (y / height * letters.size).toInt().coerceIn(0, letters.lastIndex)
        scope.launch { state.scrollToItem(starts[index]) }
    }
    Column(
        modifier.width(RailWidth).clearAndSetSemantics { }
            .pointerInput(letters) { detectTapGestures { jump(it.y, size.height) } }
            .pointerInput(letters) { detectDragGestures { change, _ -> jump(change.position.y, size.height) } }
            .padding(end = Spacing.xs),
        verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.End
    ) {
        letters.forEach { Text(it.toString(), style = SuiteType.overline, color = SuiteTheme.colors.accentInk, maxLines = 1) }
    }
}
