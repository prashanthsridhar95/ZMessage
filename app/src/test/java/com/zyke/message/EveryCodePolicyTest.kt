package com.zyke.message

import com.zyke.message.testsupport.Sources
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every code to one person is turned on only through the warning and a typed "Agree", and is never stored without when. */
class EveryCodePolicyTest {
    @Test
    fun theWarningIsShownAndAgreeMustBeTyped() {
        val dialog = Sources.declaring("fun EveryCodeDialog").code
        assertTrue("the whole disclaimer is shown", "EveryCode.DISCLAIMER" in dialog)
        assertTrue("Turn on stays off until the word is typed", "EveryCode.agreed(typed)" in dialog && "enabled = agreed" in dialog)
    }

    @Test
    fun theSwitchOnlyOpensTheWarning() {
        val sheet = Sources.declaring("fun PersonSheet").code
        assertTrue("turning on opens the warning", "if (on) warning = true" in sheet)
        assertTrue("only agreeing sets it", "onAgree = { everyCodeAt =" in sheet)
        assertFalse("nothing else sets it on", Regex("""everyCodeAt = now\b(?!\.takeIf)""").containsMatchIn(sheet))
    }

    @Test
    fun aStoredFlagWithoutTheMomentOfAgreeingIsReadAsOff() {
        val repo = Sources.declaring("class CodeSharingRepositoryImpl").code
        assertTrue("o.optBoolean(\"everyCode\", false) && agreedAt > 0L" in repo)
    }
}
