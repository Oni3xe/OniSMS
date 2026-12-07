package com.oni3xe.cybrsms.sms

import android.content.BroadcastReceiver
import java.util.concurrent.Executor
import java.util.concurrent.Executors

internal object MmsWork {
    val executor: Executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "mms").apply { isDaemon = true }
    }

    fun go(pending: BroadcastReceiver.PendingResult, block: () -> Unit) {
        executor.execute {
            try {
                block()
            } catch (_: Throwable) {
            } finally {
                pending.finish()
            }
        }
    }
}
