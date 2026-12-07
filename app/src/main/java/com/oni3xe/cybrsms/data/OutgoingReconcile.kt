package com.oni3xe.cybrsms.data

/**
 * One optimistic send that is not yet the provider row the thread should keep.
 * [localId] is negative so it cannot collide with a Telephony id.
 */
internal data class PendingSend(
    val localId: Long,
    val clientKey: String,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
    val kind: MessageKind,
    val type: Int,
    val partId: Long = 0L,
    val mime: String = "",
)

internal fun PendingSend.toMessage(): SmsMessage = SmsMessage(
    id = localId,
    threadId = threadId,
    address = address,
    body = body,
    date = date,
    type = type,
    read = true,
    kind = kind,
    partId = partId,
    mime = mime,
    clientKey = clientKey,
)

internal data class ReconcileResult(
    val provider: List<SmsMessage>,
    val pending: List<PendingSend>,
    val aliases: Map<String, String>,
)

/**
 * Replaces a pending bubble with the provider row of the same send, keeping [SmsMessage.clientKey]
 * so the lazy list does not drop and reinsert the item.
 */
internal object OutgoingReconcile {
    /** Provider clocks can truncate to whole seconds, so a match may sit slightly before the tap. */
    const val MATCH_BEFORE_MS: Long = 2_000L

    /** How long after the tap the inserted row is still this send. */
    const val MATCH_AFTER_MS: Long = 180_000L

    fun merge(
        provider: List<SmsMessage>,
        pending: List<PendingSend>,
        aliases: Map<String, String>,
    ): ReconcileResult {
        val claimed = HashSet<String>()
        val nextAliases = HashMap<String, String>()
        val live = HashSet<String>(provider.size)
        for (row in provider) live += row.providerKey
        for ((key, client) in aliases) {
            if (key in live) nextAliases[key] = client
        }
        val kept = ArrayList<PendingSend>(pending.size)
        for (item in pending) {
            val match = matchProvider(provider, item, claimed)
            if (match == null) {
                kept += item
            } else {
                claimed += match.providerKey
                nextAliases[match.providerKey] = item.clientKey
            }
        }
        val stamped = provider.map { row ->
            val client = nextAliases[row.providerKey]
            if (client.isNullOrEmpty() || row.clientKey == client) row else row.copy(clientKey = client)
        }
        return ReconcileResult(stamped, kept, nextAliases)
    }

    fun threadSorted(
        provider: List<SmsMessage>,
        pending: List<PendingSend>,
        threadId: Long,
        address: String,
    ): List<SmsMessage> {
        val rows = ArrayList<SmsMessage>(provider.size)
        if (threadId > 0L) {
            for (row in provider) if (row.threadId == threadId) rows += row
        } else if (address.isNotBlank()) {
            for (row in provider) if (PhoneNumbers.sameAddress(row.address, address)) rows += row
        }
        for (item in pending) if (belongs(item, threadId, address)) rows += item.toMessage()
        return Conversations.sortThread(rows)
    }

    fun belongs(item: PendingSend, threadId: Long, address: String): Boolean {
        if (threadId > 0L && item.threadId == threadId) return true
        if (item.threadId > 0L && threadId > 0L && item.threadId != threadId) return false
        return address.isNotBlank() && PhoneNumbers.sameAddress(item.address, address)
    }

    private fun matchProvider(
        provider: List<SmsMessage>,
        item: PendingSend,
        claimed: Set<String>,
    ): SmsMessage? {
        var best: SmsMessage? = null
        var bestDelta = Long.MAX_VALUE
        for (row in provider) {
            if (row.providerKey in claimed) continue
            if (!candidate(row, item)) continue
            val delta = row.date - item.date
            if (delta < -MATCH_BEFORE_MS || delta > MATCH_AFTER_MS) continue
            val distance = if (delta < 0L) -delta else delta
            if (distance < bestDelta) {
                best = row
                bestDelta = distance
            }
        }
        return best
    }

    private fun candidate(row: SmsMessage, item: PendingSend): Boolean {
        if (row.kind != item.kind || !row.isOutgoing()) return false
        if (!PhoneNumbers.sameAddress(row.address, item.address)) return false
        if (row.body.trimEnd() != item.body.trimEnd()) return false
        if (item.threadId > 0L && row.threadId > 0L && item.threadId != row.threadId) return false
        return true
    }
}

/** Newest page of an ascending thread. Older pages stay out of the lazy list until asked for. */
internal object ThreadWindow {
    const val PAGE: Int = 40

    fun slice(ascending: List<SmsMessage>, limit: Int): List<SmsMessage> {
        if (ascending.isEmpty()) return ascending
        val cap = if (limit < 1) 1 else limit
        if (ascending.size <= cap) return ascending
        return ascending.takeLast(cap)
    }
}
