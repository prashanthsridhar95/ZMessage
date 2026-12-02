package com.zyke.message.domain.calendar

/** What a month cell draws: [shown] chips, then "+[more]" when some did not fit. */
data class CellChips(val shown: Int, val more: Int)

/** How many event chips a month day cell has room for, so the grid can use its whole height. Pure. */
object MonthCellPlan {
    /** The chips that fit in a cell [cellDp] tall under a date row of [headerDp], each [chipDp] tall with [gapDp] between. */
    fun capacity(cellDp: Float, headerDp: Float, chipDp: Float, gapDp: Float): Int {
        val room = cellDp - headerDp
        if (room < chipDp || chipDp <= 0f) return 0
        return ((room + gapDp) / (chipDp + gapDp)).toInt()
    }

    /** [total] items in a cell with room for [capacity] lines; when they do not all fit the last line becomes "+N more". */
    fun plan(total: Int, capacity: Int): CellChips = when {
        total <= capacity -> CellChips(total, 0)
        capacity <= 1 -> CellChips(0, total)
        else -> CellChips(capacity - 1, total - (capacity - 1))
    }

    /** The week number to print for a row, or null when the person turned week numbers off. */
    fun weekLabel(weekNumber: Int, show: Boolean): String? = if (show) weekNumber.toString() else null
}
