package com.oni3xe.cybrsms

import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class PrivacySourceTest {
    @Test
    fun manifestRemovesNetworkAndDisablesBackup() {
        val text = File("src/main/AndroidManifest.xml").readText()
        assertTrue(text.contains("""android:allowBackup="false""""))
        assertTrue(text.contains("""android:fullBackupContent="false""""))
        assertTrue(text.contains("@xml/data_extraction_rules"))
        val removed = Regex("""<uses-permission\b[^>]*tools:node="remove"[^>]*/?>""")
            .findAll(text).map { it.value }.toList()
        assertTrue(removed.any { it.contains("android.permission.INTERNET") })
        assertTrue(removed.any { it.contains("android.permission.ACCESS_NETWORK_STATE") })
        assertTrue(text.contains("android.permission.READ_SMS"))
        assertTrue(text.contains("android.permission.SEND_SMS"))
        assertTrue(text.contains("android.permission.RECEIVE_SMS"))
    }

    @Test
    fun extractionRulesExcludeEveryDomain() {
        val rules = File("src/main/res/xml/data_extraction_rules.xml").readText()
        assertTrue(rules.contains("<cloud-backup>"))
        assertTrue(rules.contains("<device-transfer>"))
        for (domain in listOf("root", "file", "database", "sharedpref", "external")) {
            assertTrue(rules.contains("""domain="$domain" path="." """))
        }
    }

    @Test
    fun themeSyncIsEarlyAndBarsAreTransparent() {
        val text = File("src/main/java/com/oni3xe/cybrsms/MainActivity.kt").readText()
        val getAt = text.indexOf("ChromekitThemeState.get")
        val contentAt = text.indexOf("setContent {")
        assertTrue(getAt >= 0 && contentAt > getAt)
        assertTrue(text.contains("allowDebug = BuildConfig.DEBUG"))
        assertTrue(text.contains("SystemBarStyle.dark"))
        assertTrue(text.contains("android.graphics.Color.TRANSPARENT"))
        assertFalse(text.contains("getExternalFilesDir"))
        assertFalse(text.contains("getExternalStorage"))
    }

    @Test
    fun sourcesDoNotLogMessageContentOrPhoneHome() {
        val root = File("src/main")
        assertTrue(root.isDirectory)
        val banned = listOf(
            "android.util.Log",
            "Log.d",
            "Log.e",
            "Log.i",
            "Log.v",
            "Log.w",
            "Log.wtf",
            "println(",
            "Timber",
            "Firebase",
            "Crashlytics",
            "Sentry",
            "http://",
            "https://",
        )
        val hits = root.walkTopDown()
            .filter { it.isFile && it.extension in setOf("kt", "xml") }
            .flatMap { file ->
                val needles = if (file.extension == "xml") banned.filterNot { it.startsWith("http") } else banned
                file.readLines().mapIndexedNotNull { index, line ->
                    val code = line.substringBefore("//")
                    val hit = needles.firstOrNull { needle -> code.contains(needle) } ?: return@mapIndexedNotNull null
                    "${file.path}:${index + 1}: $hit"
                }
            }
            .toList()
        assertEquals(emptyList<String>(), hits)
    }
}
