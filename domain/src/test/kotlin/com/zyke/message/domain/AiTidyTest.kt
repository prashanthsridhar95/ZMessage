package com.zyke.message.domain

import com.zyke.message.domain.ai.AiTidyGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AiTidyTest {
    private val said = "um so I'll be there by like 7 maybe 7 30 can you uh keep some food"

    @Test
    fun keepsTheTidiedAndTheShorterVersionWithoutTheirLabels() {
        val reply = "Tidied: I'll be there by 7, maybe 7:30. Can you keep some food for me?\nShorter: There by 7 or 7:30, keep some food?"
        assertEquals(
            listOf("I'll be there by 7, maybe 7:30. Can you keep some food for me?", "There by 7 or 7:30, keep some food?"),
            AiTidyGuard.parse(reply, said)
        )
    }

    @Test
    fun refusesANumberTheSpeakerDidNotSayALinkOrALongRewrite() {
        assertNull(AiTidyGuard.accept("I'll be there by 8.", said))
        assertNull(AiTidyGuard.accept("See www.example.com", said))
        assertNull(AiTidyGuard.accept("x".repeat(said.length * 2), said))
    }

    @Test
    fun offersAtMostTwoAndNothingTheSameAsWhatWasSaid() {
        val spoken = "Running late"
        assertEquals(emptyList<String>(), AiTidyGuard.parse(spoken, spoken))
        assertEquals(2, AiTidyGuard.parse("Running late.\nLate.\nRunning a bit late.", spoken).size)
    }
}
