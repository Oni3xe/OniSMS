package com.oni3xe.cybrsms

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ManifestHooksTest {
    @Test
    fun defaultSmsHooksAreDeclared() {
        val text = File("src/main/AndroidManifest.xml").readText()
        assertTrue(text.contains("sms.SmsDeliverReceiver"))
        assertTrue(text.contains("""android:permission="android.permission.BROADCAST_SMS""""))
        assertTrue(text.contains("android.provider.Telephony.SMS_DELIVER"))
        assertTrue(text.contains("sms.MmsWapPushReceiver"))
        assertTrue(text.contains("""android:permission="android.permission.BROADCAST_WAP_PUSH""""))
        assertTrue(text.contains("android.provider.Telephony.WAP_PUSH_DELIVER"))
        assertTrue(text.contains("application/vnd.wap.mms-message"))
        assertTrue(text.contains("sms.HeadlessSmsSendService"))
        assertTrue(text.contains("""android:permission="android.permission.SEND_RESPOND_VIA_MESSAGE""""))
        assertTrue(text.contains("android.intent.action.RESPOND_VIA_MESSAGE"))
        assertTrue(text.contains("android.intent.action.SEND"))
        assertTrue(text.contains("android.intent.action.SENDTO"))
        assertTrue(text.contains("android.intent.category.DEFAULT"))
        assertTrue(text.contains("android.intent.category.BROWSABLE"))
        for (scheme in listOf("sms", "smsto", "mms", "mmsto")) {
            assertTrue(text.contains("""android:scheme="$scheme""""))
        }
    }
}
