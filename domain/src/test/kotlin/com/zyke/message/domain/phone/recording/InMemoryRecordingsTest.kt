package com.zyke.message.domain.phone.recording

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InMemoryRecordingsTest {
    @Test fun demoListIsNewestFirstAndLabelled() = runBlocking {
        val repo = InMemoryRecordings(DemoRecordings.sample(10_000_000_000L))
        val list = repo.observe().first()
        assertEquals(3, list.size)
        assertTrue(list.zipWithNext().all { (a, b) -> a.startedAt >= b.startedAt })
        assertTrue(list.all { it.note == RecordingCopy.DEMO_NOTE })
    }

    @Test fun renameNoteDeleteAndRetention() = runBlocking {
        val now = 10_000_000_000L
        val repo = InMemoryRecordings(DemoRecordings.sample(now))
        assertTrue(repo.rename("demo-rec-a", " Chat "))
        assertEquals("Chat", repo.observe().first().first { it.id == "demo-rec-a" }.displayTitle)
        assertFalse(repo.rename("missing", "x"))
        assertTrue(repo.setNote("demo-rec-b", "keep"))
        assertEquals(1, repo.applyRetention(RecordingRetention.DAYS_7, now))
        assertEquals(1, repo.delete(listOf("demo-rec-a", "nope")))
        assertEquals(listOf("demo-rec-b"), repo.observe().first().map { it.id })
        assertEquals(listOf("demo-rec-b"), repo.observeFor("+91 98765 00002").first().map { it.id })
    }

    @Test fun settingsStoreUpdates() {
        val store = InMemoryRecordingSettings()
        store.update { it.copy(autoMode = AutoRecordMode.EVERYONE) }
        assertEquals(AutoRecordMode.EVERYONE, store.settings.value.autoMode)
    }
}
