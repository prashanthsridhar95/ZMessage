package com.zyke.message.domain.demo

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoModeStateTest {
    private class Fake(override var active: Boolean) : DemoModeState {
        val calls = mutableListOf<String>()
        override fun isSaved(): Boolean = active
        override fun enter() { calls += "enter" }
        override fun exit() { calls += "exit" }
    }

    @After fun reset() = AppDemo.install(NoDemoModeState)

    @Test fun theRealAppUntilInstalled() {
        assertFalse(AppDemo.active)
        assertFalse(AppDemo.isSaved())
        AppDemo.enter()
        AppDemo.exit()
        assertFalse("the null object cannot switch", NoDemoModeState.active)
    }

    @Test fun followsTheInstalledState() {
        val fake = Fake(active = true)
        AppDemo.install(fake)
        assertTrue(AppDemo.active)
        assertTrue(AppDemo.isSaved())
        AppDemo.exit()
        AppDemo.enter()
        assertEquals(listOf("exit", "enter"), fake.calls)
        fake.active = false
        assertFalse("the flag is read live, not copied", AppDemo.active)
    }
}
