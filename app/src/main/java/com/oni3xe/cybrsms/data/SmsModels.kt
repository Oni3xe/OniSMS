package com.oni3xe.cybrsms.data

import androidx.compose.runtime.Immutable

enum class MessageKind { SMS, MMS }

/**
 * One SMS or MMS row. Provider ids are not unique across the two tables; [stableKey] is.
 * [clientKey] is set for an optimistic send and kept when that send is reconciled to the
 * provider row, so the lazy list updates the same item instead of removing and inserting it.
 * A negative [id] or [partId] is a local send that is not in the provider yet.
 */
@Immutable
data class SmsMessage(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
    val type: Int,
    val read: Boolean,
    val kind: MessageKind = MessageKind.SMS,
    val partId: Long = 0L,
    val mime: String = "",
    val clientKey: String = "",
) {
    val providerKey: String get() = if (kind == MessageKind.MMS) "m:$id" else "s:$id"
    val stableKey: String get() = clientKey.ifEmpty { providerKey }

    /** 0 text SMS, 1 text MMS, 2 image. Stable for LazyColumn contentType. */
    val contentType: Int
        get() = when {
            hasImage() -> 2
            kind == MessageKind.MMS -> 1
            else -> 0
        }

    fun hasImage(): Boolean = partId != 0L && mime.startsWith("image/")
}

/** Provider type constants (android.provider.Telephony.Sms), duplicated so tests stay pure. */
const val TYPE_INBOX = 1
const val TYPE_SENT = 2
const val TYPE_DRAFT = 3
const val TYPE_OUTBOX = 4
const val TYPE_FAILED = 5
const val TYPE_QUEUED = 6

fun SmsMessage.isIncoming(): Boolean = type == TYPE_INBOX

fun SmsMessage.isOutgoing(): Boolean =
    type == TYPE_SENT || type == TYPE_OUTBOX || type == TYPE_FAILED || type == TYPE_QUEUED

@Immutable
data class Conversation(
    val threadId: Long,
    val address: String,
    val snippet: String,
    val date: Long,
    val unreadCount: Int,
    val messageCount: Int,
)
