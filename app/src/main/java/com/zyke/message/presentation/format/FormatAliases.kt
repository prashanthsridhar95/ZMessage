package com.zyke.message.presentation.format

/**
 * The text formatters moved to `:domain` (`domain.format`) so that the notification builders, which must not import presentation,
 * format an amount, a count or a due date the same way a screen does. The screens keep their imports.
 */
typealias DisplayFormatters = com.zyke.message.domain.format.DisplayFormatters

typealias FormatCache = com.zyke.message.domain.format.FormatCache
