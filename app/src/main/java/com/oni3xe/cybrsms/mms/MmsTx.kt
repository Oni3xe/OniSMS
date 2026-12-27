package com.oni3xe.cybrsms.mms

import android.content.Context
import java.io.File

/** Remembers transaction ids of MMS that were stored, so a redelivered WAP push is not stored twice. */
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

    /**
     * Claims [token] for a download that is starting. False when a download for the same
     * transaction is already in flight, so a redelivered push is not downloaded twice.
     * In memory only: after a process restart an unfinished download can be retried.
     */
    fun begin(token: String): Boolean = synchronized(inFlight) { inFlight.add(token) }

    /** Releases the in-flight claim made by [begin], whether the download succeeded or failed. */
    fun end(token: String) {
        synchronized(inFlight) { inFlight.remove(token) }
    }

    fun mark(context: Context, token: String) {
        val file = file(context)
        file.parentFile?.mkdirs()
        val lines = runCatching { if (file.exists()) file.readLines() else emptyList() }.getOrDefault(emptyList())
        val next = (lines.filter { it.isNotBlank() && it != token } + token).takeLast(MAX)
        runCatching { file.writeText(next.joinToString("\n")) }
    }

    private val inFlight = HashSet<String>()

    // done.txt, not the legacy seen.txt: older builds wrote seen.txt when a download was only
    // requested, and those downloads were then dropped, so those ids must stay retryable.
    private fun file(context: Context) = File(context.filesDir, "mms/done.txt")
}
