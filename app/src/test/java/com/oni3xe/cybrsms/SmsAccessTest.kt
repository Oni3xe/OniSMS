package com.oni3xe.cybrsms

import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.oni3xe.cybrsms.sms.SmsAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The READ_SMS prompt is decided from the runtime bit, the SMS role, and whether the
 * provider read succeeded. The dialog is only asked for permissions that are missing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SmsAccessTest {
    @Test
    fun grantedReadBitHidesThePromptOnResume() {
        assertFalse(SmsAccess.shouldPromptRead(readGranted = true, defaultRoleHeld = false, providerReadable = false))
        assertFalse(SmsAccess.shouldPromptRead(readGranted = true, defaultRoleHeld = false, providerReadable = null))
        assertTrue(SmsAccess.missingRuntime(readGranted = true, sendGranted = true).isEmpty())
    }

    @Test
    fun roleHolderIsNotPromptedBeforeTheProviderRead() {
        assertFalse(SmsAccess.shouldPromptRead(readGranted = false, defaultRoleHeld = true, providerReadable = null))
    }

    @Test
    fun roleHolderWithAReadableProviderIsNotPromptedWhenTheBitStaysDenied() {
        assertFalse(SmsAccess.shouldPromptRead(readGranted = false, defaultRoleHeld = true, providerReadable = true))
    }

    @Test
    fun missingReadPromptsOnlyForGrantablePermissions() {
        assertTrue(SmsAccess.shouldPromptRead(readGranted = false, defaultRoleHeld = false, providerReadable = null))
        assertTrue(SmsAccess.shouldPromptRead(readGranted = false, defaultRoleHeld = false, providerReadable = false))
        assertTrue(SmsAccess.shouldPromptRead(readGranted = false, defaultRoleHeld = true, providerReadable = false))
        val missing = SmsAccess.missingRuntime(readGranted = false, sendGranted = false)
        assertEquals(listOf(Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS), missing)
        assertFalse(missing.contains(Manifest.permission.RECEIVE_SMS))
        assertFalse(missing.contains(Manifest.permission.RECEIVE_MMS))
        assertFalse(missing.contains(Manifest.permission.RECEIVE_WAP_PUSH))
    }

    @Test
    fun alreadyGrantedPermissionsAreNotRequestedAgain() {
        assertEquals(listOf(Manifest.permission.SEND_SMS), SmsAccess.missingRuntime(readGranted = true, sendGranted = false))
        assertEquals(listOf(Manifest.permission.READ_SMS), SmsAccess.missingRuntime(readGranted = false, sendGranted = true))
    }

    @Test
    fun robolectricGrantFeedsTheDecision() {
        val app = RuntimeEnvironment.getApplication()
        val shadow = shadowOf(app)
        shadow.denyPermissions(Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS)
        assertFalse(granted(app, SmsAccess.READ))
        assertTrue(SmsAccess.shouldPromptRead(granted(app, SmsAccess.READ), defaultRoleHeld = false, providerReadable = null))

        shadow.grantPermissions(Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS)
        val read = granted(app, SmsAccess.READ)
        val send = granted(app, SmsAccess.SEND)
        assertTrue(read)
        assertTrue(send)
        assertTrue(SmsAccess.missingRuntime(read, send).isEmpty())
        assertFalse(SmsAccess.shouldPromptRead(read, defaultRoleHeld = false, providerReadable = false))
    }

    private fun granted(app: android.content.Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(app, permission) == PackageManager.PERMISSION_GRANTED
}
