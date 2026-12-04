package com.zyke.message.notifications

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.zyke.message.R
import com.zyke.message.domain.format.DisplayFormatters
import com.zyke.message.domain.insights.DigestKind
import com.zyke.message.domain.insights.DigestNotificationText
import com.zyke.message.domain.insights.DigestSummary
import com.zyke.message.domain.markets.CloseDirection
import com.zyke.message.domain.markets.CloseRow
import com.zyke.message.domain.markets.CloseSummaryText

/**
 * The expanded, coloured views of the market close and the morning digest: tiles for the headline numbers, green and red for what rose
 * and fell, a dot in each digest line's colour. Every colour is a resource with a night value, so the shade's own light or dark theme picks
 * it (the app's own theme setting never leaks into the system's shade). Plain RemoteViews (LinearLayout, TextView, ImageView, ProgressBar)
 * so every launcher and Android 8 to 16 draws them; the collapsed notification keeps the standard title and text.
 */
internal object RichNotificationViews {
    /** Rows that fit under the tiles within Android's expanded custom view height. */
    const val MAX_MARKET_ROWS = 5
    const val MAX_DIGEST_ROWS = 5
    private const val MAX_TILES = 3

    fun market(context: Context, summary: CloseSummaryText): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.notif_market_big)
        views.removeAllViews(R.id.tiles)
        summary.indices.take(MAX_TILES).forEach { row ->
            val tile = RemoteViews(context.packageName, R.layout.notif_market_tile)
            tile.setTextViewText(R.id.name, row.name)
            tile.setTextViewText(R.id.level, row.price)
            showMove(tile, row)
            views.addView(R.id.tiles, tile)
        }
        views.setViewVisibility(R.id.tiles, if (summary.indices.isEmpty()) View.GONE else View.VISIBLE)
        val moved = summary.up + summary.down
        if (summary.stocks.isEmpty()) {
            views.setViewVisibility(R.id.breadth, View.GONE)
        } else {
            views.setViewVisibility(R.id.breadth, View.VISIBLE)
            views.setTextViewText(R.id.breadth_label, breadthLabel(summary))
            // Green for the share that rose, red for the share that fell; nothing moved is an even, quiet bar.
            views.setProgressBar(R.id.breadth_bar, moved.coerceAtLeast(2), if (moved == 0) 1 else summary.up, false)
            views.setContentDescription(R.id.breadth_bar, breadthLabel(summary))
        }
        views.removeAllViews(R.id.rows)
        summary.stocks.take(MAX_MARKET_ROWS).forEach { row ->
            val line = RemoteViews(context.packageName, R.layout.notif_market_row)
            line.setTextViewText(R.id.name, row.name)
            line.setTextViewText(R.id.level, row.price)
            showMove(line, row)
            views.addView(R.id.rows, line)
        }
        val more = summary.watched - summary.stocks.size.coerceAtMost(MAX_MARKET_ROWS)
        if (more > 0) {
            views.setViewVisibility(R.id.more, View.VISIBLE)
            views.setTextViewText(R.id.more, "+$more more in Markets")
        }
        return views
    }

    /** "Your stocks · 5 up · 2 down · 1 flat". */
    fun breadthLabel(summary: CloseSummaryText): String =
        (listOf("Your stocks") + listOfNotNull(
            "${summary.up} up".takeIf { summary.up > 0 },
            "${summary.down} down".takeIf { summary.down > 0 },
            "${summary.flat} flat".takeIf { summary.flat > 0 }
        )).joinToString(" · ")

    /** Shows the one move view that matches the direction, in its colour; none without a previous close. */
    private fun showMove(views: RemoteViews, row: CloseRow) {
        val shown = when (row.direction) {
            CloseDirection.UP -> R.id.move_up
            CloseDirection.DOWN -> R.id.move_down
            CloseDirection.FLAT -> R.id.move_flat
            CloseDirection.NONE -> null
        }
        listOf(R.id.move_up, R.id.move_down, R.id.move_flat).forEach { id ->
            views.setViewVisibility(id, if (id == shown) View.VISIBLE else View.GONE)
        }
        if (shown == null) return
        val glyph = when (row.direction) {
            CloseDirection.UP -> "▲ "
            CloseDirection.DOWN -> "▼ "
            else -> ""
        }
        views.setTextViewText(shown, glyph + row.move)
        val way = when (row.direction) {
            CloseDirection.UP -> "up"
            CloseDirection.DOWN -> "down"
            else -> "unchanged at"
        }
        views.setContentDescription(shown, "$way ${row.move}")
    }

    /** One headline number of the digest. */
    data class Tile(val value: String, val label: String, val urgent: Boolean = false)

    /** The digest's headline numbers: what is due (red when something is due today), what went yesterday, and how many things are on today. */
    fun digestTiles(digest: DigestSummary, hide: Boolean): List<Tile> = buildList {
        if (digest.dueCount > 0) {
            val urgent = digest.items.any { it.urgent && (it.kind == DigestKind.BILL || it.kind == DigestKind.DEBIT) }
            val label = if (digest.dueCount == 1) "1 payment due" else "${digest.dueCount} payments due"
            add(Tile(money(digest.dueTotal, hide), label, urgent))
        }
        digest.spentYesterday?.takeIf { it.signum() > 0 }?.let { add(Tile(money(it, hide), "spent yesterday")) }
        val on = digest.items.count { it.kind == DigestKind.EVENT || it.kind == DigestKind.REMINDER }
        if (on > 0) add(Tile(on.toString(), if (on == 1) "thing on today" else "things on today"))
    }

    /** [opening] is already masked by the caller; every amount here is masked while Hide amounts is on (NotificationPrivacy). */
    fun digest(context: Context, digest: DigestSummary, opening: String?, footer: String?): RemoteViews {
        val hide = NotificationPrivacy.hidden(context)
        val views = RemoteViews(context.packageName, R.layout.notif_digest_big)
        if (opening != null) {
            views.setViewVisibility(R.id.opening, View.VISIBLE)
            views.setTextViewText(R.id.opening, opening)
        }
        val tiles = digestTiles(digest, hide)
        views.removeAllViews(R.id.tiles)
        tiles.take(MAX_TILES).forEach { t ->
            val tile = RemoteViews(context.packageName, R.layout.notif_digest_tile)
            tile.setViewVisibility(R.id.value, if (t.urgent) View.GONE else View.VISIBLE)
            tile.setViewVisibility(R.id.value_urgent, if (t.urgent) View.VISIBLE else View.GONE)
            tile.setTextViewText(if (t.urgent) R.id.value_urgent else R.id.value, t.value)
            tile.setTextViewText(R.id.label, t.label)
            views.addView(R.id.tiles, tile)
        }
        views.setViewVisibility(R.id.tiles, if (tiles.isEmpty()) View.GONE else View.VISIBLE)
        views.removeAllViews(R.id.rows)
        if (digest.items.isEmpty()) {
            views.addView(R.id.rows, row(context, null, DigestNotificationText.EMPTY_LINE, "", "", false))
        }
        digest.items.take(MAX_DIGEST_ROWS).forEach { item ->
            val amount = item.amount?.let { money(it, hide) }.orEmpty()
            views.addView(R.id.rows, row(context, item.kind, item.title, item.detail, amount, item.urgent))
        }
        val rest = digest.items.size - MAX_DIGEST_ROWS
        val lines = listOfNotNull("+$rest more in Zyke".takeIf { rest > 0 }, footer)
        if (lines.isNotEmpty()) {
            views.setViewVisibility(R.id.footer, View.VISIBLE)
            views.setTextViewText(R.id.footer, lines.joinToString(" · "))
        }
        return views
    }

    private fun row(context: Context, kind: DigestKind?, title: String, detail: String, amount: String, urgent: Boolean): RemoteViews {
        val row = RemoteViews(context.packageName, R.layout.notif_digest_row)
        if (kind == null) row.setViewVisibility(R.id.dot, View.INVISIBLE) else row.setImageViewResource(R.id.dot, dotOf(kind))
        row.setTextViewText(R.id.title, title)
        row.setViewVisibility(R.id.detail, if (urgent || detail.isBlank()) View.GONE else View.VISIBLE)
        row.setViewVisibility(R.id.detail_urgent, if (urgent && detail.isNotBlank()) View.VISIBLE else View.GONE)
        row.setTextViewText(if (urgent) R.id.detail_urgent else R.id.detail, detail)
        row.setViewVisibility(R.id.amount, if (amount.isEmpty()) View.GONE else View.VISIBLE)
        row.setTextViewText(R.id.amount, amount)
        return row
    }

    fun dotOf(kind: DigestKind): Int = when (kind) {
        DigestKind.BILL -> R.drawable.notif_dot_bill
        DigestKind.DEBIT -> R.drawable.notif_dot_debit
        DigestKind.REMINDER -> R.drawable.notif_dot_reminder
        DigestKind.EVENT -> R.drawable.notif_dot_event
        DigestKind.ORDER -> R.drawable.notif_dot_order
        DigestKind.SPENT -> R.drawable.notif_dot_spent
    }

    /** Rupees, or the dots of Hide amounts. */
    private fun money(amount: java.math.BigDecimal, hide: Boolean): String =
        DigestNotificationText.mask(DisplayFormatters.rupees(amount), hide)
}
