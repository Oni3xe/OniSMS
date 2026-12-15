package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.ui.Monogram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Avatar monograms: initials from names, # for bare numbers, a stable colour slot. */
class MonogramTest {
    @Test fun initialsFromFirstAndLastWord() {
        assertEquals("DR", Monogram.of("Dana Reyes", "+15553330000"))
        assertEquals("JS", Monogram.of("jean-luc  van smith", "+1"))
        assertEquals("M", Monogram.of("Mom", "+15555550000"))
        assertEquals("A", Monogram.of("Amazon", "Amazon"))
    }

    @Test fun bareNumbersGetHash() {
        assertEquals("#", Monogram.of("+15551110000", "+15551110000"))
        assertEquals("#", Monogram.of("", "+15551110000"))
        assertEquals("#", Monogram.of("555-0100", "5550100"))
    }

    @Test fun slotIsStableAndInRange() {
        val a = Monogram.slot("+1 (555) 333-0000", 4)
        assertEquals(a, Monogram.slot("+1 (555) 333-0000", 4))
        for (n in listOf("+15551110000", "+15552220000", "12345", "")) assertTrue(Monogram.slot(n, 4) in 0..3)
    }
}
