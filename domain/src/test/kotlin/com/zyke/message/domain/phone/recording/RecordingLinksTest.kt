package com.zyke.message.domain.phone.recording

import com.zyke.message.domain.phone.CallLogEntry
import com.zyke.message.domain.phone.CallType
import com.zyke.message.domain.phone.RecentGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingLinksTest {
    private val start = 1_700_000_000_000L

    private fun call(id: Long, number: String, at: Long, seconds: Long = 120L) =
        CallLogEntry(id, number, null, CallType.INCOMING, at, seconds)

    private fun recording(id: String, number: String, at: Long) =
        CallRecording(id, number, null, at, 60_000L, 1_000L, RecordingSource.YOUR_SIDE)

    @Test
    fun aRecordingMadeDuringTheCallBelongsToIt() {
        val made = recording("a", "+91 98765 43210", start + 3_000L)
        assertEquals(made, RecordingLinks.of(call(1, "9876543210", start), listOf(made)))
    }

    @Test
    fun anotherNumberOrAnotherTimeDoesNot() {
        val call = call(1, "9876543210", start, seconds = 60L)
        assertNull(RecordingLinks.of(call, listOf(recording("a", "9123456789", start + 1_000L))))
        assertNull("before the call", RecordingLinks.of(call, listOf(recording("b", "9876543210", start - RecordingLinks.EARLY_MS - 1))))
        val late = start + 60_000L + RecordingLinks.LATE_MS + 1
        assertNull("long after it ended", RecordingLinks.of(call, listOf(recording("c", "9876543210", late))))
    }

    @Test
    fun aRowOfSeveralCallsShowsTheNewestRecording() {
        val older = call(1, "9876543210", start)
        val newer = call(2, "9876543210", start + 3_600_000L)
        val first = recording("a", "9876543210", start + 1_000L)
        val second = recording("b", "9876543210", start + 3_601_000L)
        val group = RecentGroup("9876543210", null, listOf(newer, older))
        assertEquals(second, RecordingLinks.of(group, listOf(first, second)))
        assertEquals(first, RecordingLinks.of(RecentGroup("9876543210", null, listOf(newer, older)), listOf(first)))
        assertNull(RecordingLinks.of(group, emptyList()))
    }

    @Test
    fun theDemoTranscriberWritesWordsAndStops() {
        val demo = DemoRecordingTranscriber()
        demo.start("a", "")
        val done = demo.transcript.value
        assertEquals(FileTranscribeStatus.DONE, done.status)
        assertTrue(done.lines.isNotEmpty() && done.text.isNotBlank())
    }
}
