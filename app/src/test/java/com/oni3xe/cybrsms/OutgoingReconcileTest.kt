package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.data.MessageKind
import com.oni3xe.cybrsms.data.OutgoingReconcile
import com.oni3xe.cybrsms.data.PendingSend
import com.oni3xe.cybrsms.data.SmsMessage
import com.oni3xe.cybrsms.data.TYPE_FAILED
import com.oni3xe.cybrsms.data.TYPE_INBOX
import com.oni3xe.cybrsms.data.TYPE_OUTBOX
import com.oni3xe.cybrsms.data.TYPE_SENT
import com.oni3xe.cybrsms.data.ThreadWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OutgoingReconcileTest {
    @Test
    fun smsPendingMatchesTheProviderRowWithoutADuplicate() {
        val pending = pending(kind = MessageKind.SMS, type = TYPE_OUTBOX, date = 1_000_000L)
        val row = message(id = 9, kind = MessageKind.SMS, type = TYPE_SENT, date = pending.date + 40)
        val merged = OutgoingReconcile.merge(listOf(row), listOf(pending), emptyMap())
        assertTrue(merged.pending.isEmpty())
        assertEquals(1, merged.provider.size)
        assertEquals(pending.clientKey, merged.provider[0].clientKey)
        assertEquals(pending.clientKey, merged.provider[0].stableKey)
        assertEquals(TYPE_SENT, merged.provider[0].type)
        val shown = OutgoingReconcile.threadSorted(merged.provider, merged.pending, row.threadId, row.address)
        assertEquals(listOf(pending.clientKey), shown.map { it.stableKey })
    }

    @Test
    fun aliasKeepsTheSameKeyAfterThePendingItemIsGone() {
        val pending = pending(kind = MessageKind.SMS, type = TYPE_OUTBOX, date = 5_000L)
        val row = message(id = 3, kind = MessageKind.SMS, type = TYPE_SENT, date = pending.date)
        val first = OutgoingReconcile.merge(listOf(row), listOf(pending), emptyMap())
        val again = OutgoingReconcile.merge(listOf(row), emptyList(), first.aliases)
        assertEquals(pending.clientKey, again.provider.single().stableKey)
        assertTrue(again.pending.isEmpty())
    }

    @Test
    fun failedSmsStaysUntilRetryLandsInTheProvider() {
        val failed = pending(kind = MessageKind.SMS, type = TYPE_FAILED, date = 8_000L)
        val kept = OutgoingReconcile.merge(emptyList(), listOf(failed), emptyMap())
        assertEquals(TYPE_FAILED, kept.pending.single().type)
        val retrying = kept.pending.map { it.copy(type = TYPE_OUTBOX) }
        val shownWhileSending = OutgoingReconcile.threadSorted(kept.provider, retrying, failed.threadId, failed.address)
        assertEquals(listOf(TYPE_OUTBOX), shownWhileSending.map { it.type })
        val sent = message(id = 4, kind = MessageKind.SMS, type = TYPE_SENT, date = failed.date)
        val done = OutgoingReconcile.merge(listOf(sent), retrying, kept.aliases)
        assertTrue(done.pending.isEmpty())
        assertEquals(TYPE_SENT, done.provider.single().type)
        assertEquals(failed.clientKey, done.provider.single().stableKey)
    }

    @Test
    fun olderIdenticalMessageIsNotConsumed() {
        val pending = pending(kind = MessageKind.SMS, type = TYPE_OUTBOX, date = 20_000L)
        val older = message(id = 1, kind = MessageKind.SMS, type = TYPE_SENT, date = 5_000L)
        val merged = OutgoingReconcile.merge(listOf(older), listOf(pending), emptyMap())
        assertEquals(1, merged.pending.size)
        val shown = OutgoingReconcile.threadSorted(merged.provider, merged.pending, pending.threadId, pending.address)
        assertEquals(2, shown.size)
        assertEquals(older.providerKey, shown[0].stableKey)
        assertEquals(pending.clientKey, shown[1].stableKey)
    }

    @Test
    fun incomingRowIsNotAMatch() {
        val pending = pending(kind = MessageKind.SMS, type = TYPE_OUTBOX, date = 1_000L)
        val incoming = message(id = 2, kind = MessageKind.SMS, type = TYPE_INBOX, date = pending.date)
        val merged = OutgoingReconcile.merge(listOf(incoming), listOf(pending), emptyMap())
        assertEquals(1, merged.pending.size)
        assertEquals(incoming.providerKey, merged.provider.single().stableKey)
    }

    @Test
    fun twoSendsClaimTwoProviderRows() {
        val first = pending(clientKey = "p:-1", kind = MessageKind.SMS, type = TYPE_OUTBOX, date = 1_000L)
        val second = pending(clientKey = "p:-2", kind = MessageKind.SMS, type = TYPE_OUTBOX, date = 5_000L)
        val rows = listOf(
            message(id = 1, kind = MessageKind.SMS, type = TYPE_SENT, date = 1_100L),
            message(id = 2, kind = MessageKind.SMS, type = TYPE_SENT, date = 5_100L),
        )
        val merged = OutgoingReconcile.merge(rows, listOf(first, second), emptyMap())
        assertTrue(merged.pending.isEmpty())
        assertEquals(setOf("p:-1", "p:-2"), merged.provider.map { it.clientKey }.toSet())
    }

    @Test
    fun mmsPendingFollowsOutboxThenFailedWithoutASecondBubble() {
        val pending = pending(kind = MessageKind.MMS, type = TYPE_OUTBOX, date = 50_000L)
        val outbox = message(id = 7, kind = MessageKind.MMS, type = TYPE_OUTBOX, date = pending.date + 800)
        val sending = OutgoingReconcile.merge(listOf(outbox), listOf(pending), emptyMap())
        assertTrue(sending.pending.isEmpty())
        assertEquals(TYPE_OUTBOX, sending.provider.single().type)
        assertEquals(pending.clientKey, sending.provider.single().stableKey)
        val failed = outbox.copy(type = TYPE_FAILED)
        val after = OutgoingReconcile.merge(listOf(failed), emptyList(), sending.aliases)
        assertTrue(after.pending.isEmpty())
        assertEquals(1, after.provider.size)
        assertEquals(TYPE_FAILED, after.provider.single().type)
        assertEquals(pending.clientKey, after.provider.single().stableKey)
        val shown = OutgoingReconcile.threadSorted(after.provider, after.pending, failed.threadId, failed.address)
        assertEquals(1, shown.size)
    }

    @Test
    fun windowKeepsTheNewestPage() {
        val ascending = (1L..100L).map { id ->
            message(id = id, kind = MessageKind.SMS, type = TYPE_INBOX, date = id * 1_000L)
        }
        val page = ThreadWindow.slice(ascending, ThreadWindow.PAGE)
        assertEquals(ThreadWindow.PAGE, page.size)
        assertEquals(61L, page.first().id)
        assertEquals(100L, page.last().id)
        assertEquals(ascending, ThreadWindow.slice(ascending, 100))
    }

    private fun pending(kind: MessageKind, type: Int, date: Long, clientKey: String = "p:-1") = PendingSend(
        localId = -1L,
        clientKey = clientKey,
        threadId = 4L,
        address = "+15551212",
        body = "hello",
        date = date,
        kind = kind,
        type = type,
        mime = if (kind == MessageKind.MMS) "image/jpeg" else "",
        partId = if (kind == MessageKind.MMS) 3L else 0L,
    )

    private fun message(id: Long, kind: MessageKind, type: Int, date: Long) = SmsMessage(
        id = id,
        threadId = 4L,
        address = "+1 555-1212",
        body = "hello",
        date = date,
        type = type,
        read = true,
        kind = kind,
        partId = if (kind == MessageKind.MMS) 3L else 0L,
        mime = if (kind == MessageKind.MMS) "image/jpeg" else "",
    )
}
