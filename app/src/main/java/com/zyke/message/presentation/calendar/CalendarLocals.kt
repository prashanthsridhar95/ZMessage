package com.zyke.message.presentation.calendar

import androidx.compose.runtime.staticCompositionLocalOf

/** Whether times are written on a 24-hour clock: the person's choice in Calendar settings, else the phone's own. Provided by the route. */
internal val LocalH24 = staticCompositionLocalOf { false }
