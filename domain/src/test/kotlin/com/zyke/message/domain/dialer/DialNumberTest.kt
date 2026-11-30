package com.zyke.message.domain.dialer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DialNumberTest {

    private fun intl(typed: String, code: String = "91") = DialNumber.international(typed, code)

    @Test fun aNationalNumberGetsTheChosenCountryCode() {
        assertEquals("919876543210", intl("9876543210"))
        assertEquals("919876543210", intl("98765 43210"))
        assertEquals("919876543210", intl("98765-43210"))
        assertEquals("14155552671", intl("4155552671", "1"))
        assertEquals("447911123456", intl("7911123456", "44"))
    }

    @Test fun leadingZerosAreTheTrunkPrefixAndGoAway() {
        assertEquals("919876543210", intl("09876543210"))
        assertEquals("447911123456", intl("07911 123456", "44"))
        assertEquals("447911123456", intl("07911123456", "44"))
    }

    @Test fun anItalianLeadingZeroBelongsToTheNumber() {
        assertEquals("390612345678", intl("0612345678", "39"))
        assertEquals("390612345678", intl("+39 06 1234 5678", "91"))
    }

    @Test fun aPlusKeepsTheNumbersOwnCountryWhateverTheChipSays() {
        assertEquals("919876543210", intl("+919876543210", "1"))
        assertEquals("14155552671", intl("+1 415 555 2671", "91"))
        assertEquals("447911123456", intl("+44 7911 123456"))
    }

    @Test fun doubleZeroIsAnInternationalPrefix() {
        // 00 then digits is an international number, so the chosen country is not added: 98 is Iran's code, not India's 91 plus a zero.
        assertEquals("9876543210", intl("009876543210"))
        assertEquals("447911123456", intl("00447911123456"))
        assertEquals("919876543210", intl("0091 98765 43210", "44"))
    }

    @Test fun aWholeInternationalNumberTypedWithoutAPlusIsNotPrefixedTwice() {
        assertEquals("919876543210", intl("919876543210"))
        assertEquals("14155552671", intl("14155552671", "1"))
        // A ten-digit Indian number that merely begins with 91 is national, not international.
        assertEquals("919198765432", intl("9198765432"))
    }

    @Test fun anOptionalBracketedTrunkZeroAfterTheCodeIsDropped() {
        assertEquals("447911123456", intl("+44 (0) 7911 123456"))
        assertEquals("447911123456", intl("+4407911123456"))
    }

    @Test fun anExtensionAfterAStarOrHashIsIgnored() {
        assertEquals("919876543210", intl("9876543210#123"))
        assertEquals("919876543210", intl("9876543210*1"))
        assertEquals("14155552671", intl("+14155552671#99"))
    }

    @Test fun tooShortOrTooLongIsNotPlausible() {
        assertNull(intl(""))
        assertNull(intl("+"))
        assertNull(intl("12"))
        assertNull(intl("12345")) // 9112345 is seven digits, but only five of them are the subscriber's
        assertNull(intl("+91 123"))
        assertNull(intl("+1234567890123456")) // 16 digits
        assertNull(intl("0000000"))
        assertNull(intl("+0123456789"))
    }

    @Test fun theFloorAndCeilingAreSevenAndFifteenDigits() {
        assertTrue(DialNumber.isPlausible("1234567"))
        assertFalse(DialNumber.isPlausible("123456"))
        assertTrue(DialNumber.isPlausible("123456789012345"))
        assertFalse(DialNumber.isPlausible("1234567890123456"))
        assertFalse(DialNumber.isPlausible("0123456789"))
        assertFalse(DialNumber.isPlausible("12ab5678"))
        // After a known country code there must be at least six digits.
        assertFalse(DialNumber.isPlausible("9112345"))
        assertTrue(DialNumber.isPlausible("91123456"))
    }

    @Test fun aPasteKeepsDigitsAndOneLeadingPlus() {
        assertEquals("+919876543210", DialNumber.fromPaste("  +91 98765-43210 "))
        assertEquals("+919876543210", DialNumber.fromPaste("(+91) 98765 43210"))
        assertEquals("9876543210", DialNumber.fromPaste("Call me on 98765 43210 tomorrow"))
        assertEquals("", DialNumber.fromPaste("no number here"))
        // A plus after the first digit is not a country prefix.
        assertEquals("9198765", DialNumber.fromPaste("91+98765"))
    }

    @Test fun aPasteDropsExtensionsAndPauses() {
        assertEquals("+14155552671", DialNumber.fromPaste("+1 (415) 555-2671 x123"))
        assertEquals("+14155552671", DialNumber.fromPaste("+1 (415) 555-2671 ext. 12"))
        assertEquals("+14155552671", DialNumber.fromPaste("+1 415 555 2671 extension 4"))
        assertEquals("+14155552671", DialNumber.fromPaste("+14155552671;ext=1"))
        assertEquals("+14155552671", DialNumber.fromPaste("+14155552671,,1234"))
    }

    @Test fun aPasteReadsDigitsOfOtherScripts() {
        assertEquals("9876543210", DialNumber.fromPaste("٩٨٧٦٥٤٣٢١٠"))
    }

    @Test fun aPasteIsBoundedInLength() {
        assertEquals(DialNumber.MAX_TYPED, DialNumber.fromPaste("1".repeat(500)).length)
    }

    @Test fun theChatLinkIsTheWaDotMeLinkOfTheDigits() {
        assertEquals("https://wa.me/919876543210", DialNumber.chatUri("919876543210"))
    }

    @Test fun theDisplayGroupsDigitsForReading() {
        assertEquals("", DialNumber.display("", "91"))
        assertEquals("98765", DialNumber.display("98765", "91"))
        assertEquals("98765 43210", DialNumber.display("9876543210", "91"))
        assertEquals("415 555 2671", DialNumber.display("4155552671", "1"))
        assertEquals("+91 98765 43210", DialNumber.display("+919876543210", "1"))
        assertEquals("+44 791 112 3456", DialNumber.display("+447911123456", "91"))
        assertEquals("+", DialNumber.display("+", "91"))
        assertEquals("+91", DialNumber.display("+91", "91"))
        assertEquals("98765 43210#12", DialNumber.display("9876543210#12", "91"))
    }

    @Test fun theDisplayKeepsAnOddLastDigitWithItsGroup() {
        // Seven digits: 3 + 3 + 1 would leave a lonely digit, so it joins the last group.
        assertEquals("123 4567", DialNumber.display("1234567", "44"))
        assertEquals("123 456 7890", DialNumber.display("1234567890", "44"))
    }

    @Test fun theSpokenFormReadsEachDigitAndNamesTheSymbols() {
        assertEquals("No number yet", DialNumber.spoken(""))
        assertEquals("plus, 9, 1, 9, 8", DialNumber.spoken("+91 98"))
        assertEquals("1, star, 2, hash", DialNumber.spoken("1*2#"))
    }

    @Test fun theSameTypedNumberAlwaysGivesTheSameLink() {
        val a = intl("98765 43210")
        val b = intl("09876543210")
        val c = intl("+91 98765 43210", "44")
        assertEquals(a, b)
        assertEquals(a, c)
    }
}
