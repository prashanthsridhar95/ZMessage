package com.zyke.message.domain.launch

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class LaunchActionsTest {
    @Test
    fun theWordsAreTheOnesPostedIntentsAlreadyCarry() {
        assertEquals("com.zyke.message.action.OPEN_FLIGHT", LaunchActions.OPEN_FLIGHT)
        assertEquals("com.zyke.message.extra.FLIGHT_KEY", LaunchActions.EXTRA_FLIGHT_KEY)
        assertEquals("com.zyke.message.action.OPEN_TRAIN", LaunchActions.OPEN_TRAIN)
        assertEquals("com.zyke.message.extra.TRAIN_KEY", LaunchActions.EXTRA_TRAIN_KEY)
        assertEquals("com.zyke.message.action.OPEN_MARKET_WATCH", LaunchActions.OPEN_MARKET_WATCH)
        assertEquals("com.zyke.message.action.OPEN_INVESTMENTS", LaunchActions.OPEN_INVESTMENTS)
        assertEquals("com.zyke.message.extra.HOLDING", LaunchActions.EXTRA_HOLDING)
        assertEquals("com.zyke.message.action.ADD_ENTRY", LaunchActions.ADD_ENTRY)
        assertEquals("com.zyke.message.extra.KIND", LaunchActions.EXTRA_KIND)
    }

    @Test
    fun aKeyIsOnlyAcceptedWithAPlausibleLength() {
        assertNull(LaunchActions.keyOrNull(null))
        assertNull(LaunchActions.keyOrNull("ab"))
        assertEquals("abc", LaunchActions.keyOrNull("abc"))
        assertEquals("x".repeat(40), LaunchActions.keyOrNull("x".repeat(40)))
        assertNull(LaunchActions.keyOrNull("x".repeat(41)))
    }
}
