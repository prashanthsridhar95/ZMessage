package com.zyke.message.domain

import com.zyke.message.domain.ai.AiAvailability
import com.zyke.message.domain.ai.AiFailure
import com.zyke.message.domain.ai.AiFeature
import com.zyke.message.domain.ai.AiResult
import com.zyke.message.domain.ai.AiService
import com.zyke.message.domain.ai.AskOutcome
import com.zyke.message.domain.ai.MonthFacts
import com.zyke.message.domain.ai.NoAiService
import com.zyke.message.domain.ai.Phrased
import com.zyke.message.domain.ai.Understanding
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The AI that a process without one sees: off, unsupported, and every request refused, so a screen needs no null check. */
class AiServiceTest {
    private val ai: AiService = NoAiService

    @Test fun everythingIsOffAndNoSurfaceIsShown() {
        assertFalse(ai.demo)
        assertFalse(ai.settings.value.master)
        assertTrue(ai.availability.value is AiAvailability.Unsupported)
        AiFeature.entries.forEach {
            assertFalse(it.name, ai.allowed(it))
            assertFalse(it.name, ai.visible(it))
        }
        assertEquals(0, ai.kept.value)
        assertFalse(ai.batchProgress.value.running)
    }

    @Test fun theChargingFlagIsCarriedIntoTheContext() {
        assertTrue(ai.aiContext(charging = true).charging)
        assertFalse(ai.aiContext().charging)
    }

    @Test fun everyRequestIsRefusedAsUnavailable() = runBlocking {
        assertEquals(Understanding.Failed(AiFailure.UNAVAILABLE), ai.understand("HDFCBK", "Rs 10 spent"))
        assertEquals(AskOutcome.Failed(AiFailure.UNAVAILABLE), ai.ask("how much on food", emptyList(), LocalDate.of(2025, 1, 1)))
        assertEquals(Phrased.Failed(AiFailure.UNAVAILABLE), ai.suggestName("SWIGGY*ORDER"))
        assertEquals(Phrased.Failed(AiFailure.UNAVAILABLE), ai.explain("HDFCBK", "Rs 10 spent"))
        assertEquals(AiResult.Failure(AiFailure.UNAVAILABLE), ai.tryIt("hello"))
        assertNull(ai.monthSentence(MonthFacts(java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO, null, null, null, null, null)))
        assertNull(ai.categoryIdea("Swiggy"))
    }

    @Test fun nothingIsKnownWithoutAskingTheModel() {
        assertNull(ai.knownUnderstanding("HDFCBK", "Rs 10 spent"))
        assertNull(ai.knownName("SWIGGY*ORDER"))
        assertNull(ai.knownExplanation("HDFCBK", "Rs 10 spent"))
        assertTrue(ai.customNames().isEmpty())
    }
}
