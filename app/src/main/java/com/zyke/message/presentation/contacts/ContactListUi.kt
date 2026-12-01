package com.zyke.message.presentation.contacts

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zyke.message.domain.contacts.ContactSummary
import com.zyke.message.presentation.common.Text
import com.zyke.message.presentation.messages.components.Caption
import com.zyke.message.presentation.theme.Spacing
import kotlinx.coroutines.launch

/**
 * The A-Z list: sticky letter headers, rows of avatar and name, and (when [footer] is given) a last item. A fast scroller sits at the
 * right edge: touch a letter or drag along it. [sections] must already be in order, `#` last.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SectionedContactList(
    sections: List<Pair<Char, List<ContactSummary>>>,
    onOpen: (ContactSummary) -> Unit,
    modifier: Modifier = Modifier,
    footer: (@Composable () -> Unit)? = null
) {
    val state = rememberLazyListState()
    val starts = remember(sections) { sectionStarts(sections) }
    Box(modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(end = FAST_SCROLLER_WIDTH, bottom = Spacing.xxl)) {
            sections.forEach { (letter, people) ->
                stickyHeader(key = "h$letter") { LetterHeader(letter) }
                items(people.size, key = { people[it].id }) { index -> ContactRow(people[index], onClick = { onOpen(people[index]) }) }
            }
            if (footer != null) item(key = "footer") { footer() }
        }
        if (sections.size > 1) AlphabetIndex(sections.map { it.first }, starts, state, Modifier.align(Alignment.CenterEnd))
    }
}

/** Search results: one flat list, no letters. */
@Composable
fun FlatContactList(people: List<ContactSummary>, onOpen: (ContactSummary) -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.xxl)) {
        items(people.size, key = { people[it].id }) { index -> ContactRow(people[index], onClick = { onOpen(people[index]) }) }
    }
}

/** For each section the position of its header in the lazy list (a header is one item, then one item per contact). */
internal fun sectionStarts(sections: List<Pair<Char, List<ContactSummary>>>): List<Int> {
    var next = 0
    return sections.map { (_, people) -> next.also { next += 1 + people.size } }
}

@Composable
private fun LetterHeader(letter: Char) {
    Text(
        letter.toString(),
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = Spacing.lg,
            vertical = Spacing.xs).semantics { heading() },
        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary
    )
}

/** One person: avatar, name, and the number (or what else identifies them). The whole row is one button. */
@Composable
fun ContactRow(contact: ContactSummary, onClick: () -> Unit, modifier: Modifier = Modifier, subtitle: String? = contact.primaryNumber) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClickLabel = "Open ${contact.displayName}",
            onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.CenterVertically
    ) {
        ContactAvatar(contact.displayName, contact.id, contact.hasPhoto, 44.dp)
        Column(Modifier.weight(1f)) {
            Text(
                contact.displayName.ifEmpty { "No name" }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            if (subtitle != null) Caption(subtitle)
        }
        if (contact.starred) ContactIcon(com.zyke.message.R.drawable.ic_contacts_star_24, size = 18.dp)
    }
}

/** The fast scroller: the letters present, stacked on the right edge. Touching or dragging jumps the list; hidden from screen readers. */
@Composable
private fun AlphabetIndex(letters: List<Char>, starts: List<Int>, state: LazyListState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    fun jump(y: Float, height: Int) {
        if (height <= 0) return
        val index = (y / height * letters.size).toInt().coerceIn(0, letters.lastIndex)
        scope.launch { state.scrollToItem(starts[index]) }
    }
    Column(
        modifier.fillMaxHeight().width(FAST_SCROLLER_WIDTH).clearAndSetSemantics { }
            .pointerInput(letters) { detectTapGestures { jump(it.y, size.height) } }
            .pointerInput(letters) { detectDragGestures { change, _ -> jump(change.position.y, size.height) } }
            .padding(vertical = Spacing.sm),
        verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        letters.forEach { Text(it.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
    }
}

private val FAST_SCROLLER_WIDTH = 24.dp
