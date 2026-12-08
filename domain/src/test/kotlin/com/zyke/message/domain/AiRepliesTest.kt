package com.zyke.message.domain

import com.zyke.message.domain.ai.AiAvailability
import com.zyke.message.domain.ai.AiGateway
import com.zyke.message.domain.ai.AiReplier
import com.zyke.message.domain.ai.AiReplyGuard
import com.zyke.message.domain.ai.AiResult
import com.zyke.message.domain.ai.InMemoryAiCache
import com.zyke.message.domain.ai.ModelReport
import com.zyke.message.domain.ai.OnDeviceAi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiRepliesTest {
    private class Engine(var answer: String) : OnDeviceAi {
        var asked = 0
        override val availability: StateFlow<AiAvailability> = MutableStateFlow(AiAvailability.Ready)
        override val report: StateFlow<ModelReport> = MutableStateFlow(ModelReport())
        override suspend fun refresh() = Unit
        override suspend fun download() = Unit
        override suspend fun generate(prompt: String, maxTokens: Int): AiResult { asked++; return AiResult.Text(answer, 5) }
        override fun close() = Unit
    }

    @Test fun theGuardKeepsShortCleanLinesAndDropsTheRest() {
        val reply = listOf(
            "1. Yes, see you at 7!", "- Running late, sorry", "\"Sure thing\"", "Call me at 9876543210",
            "Here is the link: http://x.y", "Send me the OTP", "sure thing", "Okay"
        ).joinToString("\n")
        assertEquals(listOf("Yes, see you at 7!", "Running late, sorry", "Sure thing"), AiReplyGuard.parse(reply, "Dinner at 7?"))
        assertNull("a number the text does not have", AiReplyGuard.accept("Meet at 8", "Dinner at 7?"))
        assertNull(AiReplyGuard.accept("x".repeat(AiReplyGuard.MAX_CHARS + 1), "hi"))
    }

    @Test fun onlyATextFromAPersonThatIsNotACodeGetsIdeas() {
        val replier = AiReplier(AiGateway(Engine("Okay")), InMemoryAiCache())
        assertTrue(replier.eligible("+91 98765 43210", "Are you free?"))
        assertFalse("a sender id cannot be answered", replier.eligible("AX-HDFCBK", "Are you free?"))
        assertFalse("a short code", replier.eligible("56767", "Are you free?"))
        assertFalse("a one-time code", replier.eligible("+919876543210", "Your OTP is 1234"))
    }

    @Test fun ideasAreAskedOnceThenReadFromTheStore() = runBlocking {
        val engine = Engine("Yes!\nNo, sorry.\nMaybe later")
        val replier = AiReplier(AiGateway(engine), InMemoryAiCache())
        assertNull(replier.known("+919876543210", "Coming?"))
        val ideas = listOf("Yes!", "No, sorry.", "Maybe later")
        assertEquals(ideas, replier.suggest("+919876543210", "Coming?"))
        assertEquals(ideas, replier.known("+919876543210", "Coming?"))
        replier.suggest("+919876543210", "Coming?")
        assertEquals(1, engine.asked)
        assertEquals(emptyList<String>(), replier.suggest("BANK", "Coming?"))
        assertEquals(1, engine.asked)
    }
}
