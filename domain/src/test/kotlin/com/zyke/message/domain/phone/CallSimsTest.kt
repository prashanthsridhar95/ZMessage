package com.zyke.message.domain.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Two SIMs: a Call button each, and the SIM chosen for calls only while it is still in the phone. */
class CallSimsTest {
    private val jio = CallSim("a/1", "Jio", 0)
    private val airtel = CallSim("a/2", "Airtel", 1)

    @Test fun twoSimsGetAButtonEach() {
        assertTrue(CallSims.several(listOf(jio, airtel)))
        assertFalse(CallSims.several(listOf(jio)))
        assertFalse(CallSims.several(emptyList()))
    }

    @Test fun theChosenSimCountsOnlyWhileItIsThere() {
        assertEquals(airtel, CallSims.chosen(listOf(jio, airtel), "a/2"))
        assertNull("taken out: the phone chooses again", CallSims.chosen(listOf(jio), "a/2"))
        assertNull(CallSims.chosen(listOf(jio, airtel), null))
    }

    @Test fun aSimIsNamedBySlotAndCarrier() {
        assertEquals("SIM 2 · Airtel", CallSims.name(airtel))
        assertEquals("SIM 1", CallSims.name(CallSim("x", "", 0)))
        assertEquals("SIM 1", CallSims.name(CallSim("x", "sim 1", 0)))
        assertEquals("Jio", CallSims.short(jio))
        assertEquals("SIM 2", CallSims.short(CallSim("x", " ", 1)))
    }

    @Test fun theMemoryBlockerKeepsWhatWasBlocked() {
        val blocker = InMemoryNumberBlocker()
        assertEquals(BlockResult.DONE, blocker.block("+919876543210"))
        assertTrue(blocker.isBlocked("+919876543210"))
        assertEquals(BlockResult.DONE, blocker.unblock("+919876543210"))
        assertFalse(blocker.isBlocked("+919876543210"))
        assertEquals(BlockResult.NOT_AVAILABLE, InMemoryNumberBlocker(allowed = false).block("1"))
    }
}
