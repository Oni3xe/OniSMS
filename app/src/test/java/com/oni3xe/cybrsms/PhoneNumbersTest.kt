package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.data.PhoneNumbers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumbersTest {
    @Test
    fun stripsSeparatorsAndKeepsLeadingPlus() {
        assertEquals("5551234567", PhoneNumbers.normalize("(555) 123-4567"))
        assertEquals("+15551234567", PhoneNumbers.normalize("+1 (555) 123-4567"))
        assertEquals("+44201234", PhoneNumbers.normalize("  +44-20-1234  "))
        assertEquals("12345", PhoneNumbers.normalize("12345"))
    }

    @Test
    fun alphanumericSenderIdsAreTrimmedOnly() {
        assertEquals("VERIFY", PhoneNumbers.normalize("  VERIFY  "))
        assertEquals("AB-Alerts", PhoneNumbers.normalize("AB-Alerts"))
    }

    @Test
    fun blankNormalizesToEmpty() {
        assertEquals("", PhoneNumbers.normalize("   "))
        assertEquals("", PhoneNumbers.normalize(""))
    }

    @Test
    fun sameAddressIgnoresFormatting() {
        assertTrue(PhoneNumbers.sameAddress("(555) 123-4567", "5551234567"))
        assertTrue(PhoneNumbers.sameAddress("+1 555 123 4567", "555-123-4567"))
        assertTrue(PhoneNumbers.sameAddress("+15551234567", "1 (555) 123-4567"))
        assertFalse(PhoneNumbers.sameAddress("5551234567", "5551230000"))
    }

    @Test
    fun alphanumericComparisonIsCaseInsensitive() {
        assertTrue(PhoneNumbers.sameAddress("Verify", "VERIFY"))
        assertFalse(PhoneNumbers.sameAddress("VERIFY", "ALERTS"))
        assertFalse(PhoneNumbers.sameAddress("VERIFY", "5551234567"))
    }

    @Test
    fun shortCodesDoNotFalseMatchOnTinyTails() {
        assertFalse(PhoneNumbers.sameAddress("12345", "99912345"))
        assertTrue(PhoneNumbers.sameAddress("8005551212", "+18005551212"))
    }

    @Test
    fun lastDigitsTakesTheNationalTail() {
        assertEquals("5551234567", PhoneNumbers.lastDigits("+1 (555) 123-4567"))
        assertEquals("1212", PhoneNumbers.lastDigits("1212"))
        assertEquals("", PhoneNumbers.lastDigits("VERIFY"))
    }
}
