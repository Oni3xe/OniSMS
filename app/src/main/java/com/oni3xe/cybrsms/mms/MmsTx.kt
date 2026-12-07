package com.oni3xe.cybrsms.mms

import android.content.Context
import java.io.File

/** Remembers notification transaction ids so a redelivered WAP push is not downloaded twice. */
internal object MmsTx {
    private const val MAX = 300

    fun token(transactionId: String, pdu: ByteArray): String {
        if (transactionId.isNotBlank()) return transactionId.take(120)
        var hash = 2166136261u
        for (b in pdu) {
            hash = hash xor (b.toInt() and 255).toUInt()
            hash *= 16777619u
        }
        return "h" + hash.toString(16)
    }

    fun seen(context: Context, token: String): Boolean {
        val file = file(context)
        if (!file.exists()) return false
        return runCatching { file.readLines().any { it == token } }.getOrDefault(false)
    }

    fun mark(context: Context, token: String) {
        val file = file(context)
        file.parentFile?.mkdirs()
        val lines = runCatching { if (file.exists()) file.readLines() else emptyList() }.getOrDefault(emptyList())
        val next = (lines.filter { it.isNotBlank() && it != token } + token).takeLast(MAX)
        runCatching { file.writeText(next.joinToString("\n")) }
    }

    private fun file(context: Context) = File(context.filesDir, "mms/seen.txt")
}
