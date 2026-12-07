package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.sms.defaultSmsHeld
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultSmsTest {
    @Test
    fun api29UsesTheSmsRole() {
        assertTrue(defaultSmsHeld(sdk = 29, roleHeld = true, legacyPackageMatch = false))
        assertFalse(defaultSmsHeld(sdk = 33, roleHeld = false, legacyPackageMatch = true))
    }

    @Test
    fun belowApi29UsesTheDefaultPackage() {
        assertTrue(defaultSmsHeld(sdk = 26, roleHeld = false, legacyPackageMatch = true))
        assertFalse(defaultSmsHeld(sdk = 28, roleHeld = true, legacyPackageMatch = false))
    }
}
