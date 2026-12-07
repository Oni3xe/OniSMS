package com.oni3xe.cybrsms

import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.registerRoborazziActivityToRobolectricIfNeeded
import java.io.File
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/** Registers the Roborazzi activity with Robolectric before each screenshot test. */
@OptIn(ExperimentalRoborazziApi::class)
internal class RegisterRoborazzi : TestRule {
    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            registerRoborazziActivityToRobolectricIfNeeded()
            base.evaluate()
        }
    }
}

/** `app/build/outputs/screenshots/<name>`, with its folder created. */
internal fun screenshotFile(name: String): File {
    val module = if (File("src/main").isDirectory) File(".").canonicalFile else File("app").canonicalFile
    val file = File(module, "build/outputs/screenshots/$name")
    file.parentFile?.mkdirs()
    return file
}
