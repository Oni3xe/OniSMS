package com.oni3xe.cybrsms.notify

import com.oni3xe.cybrsms.data.PhoneNumbers

/** The conversation the user can see right now. Set by MainActivity; read by the receivers. */
data class ActiveView(val appVisible: Boolean, val threadId: Long, val address: String) {
    companion object {
        val NONE = ActiveView(appVisible = false, threadId = 0L, address = "")
    }
}

/** Process-local. A receiver runs in the app process, so it sees what the activity last published. */
object ActiveConversation {
    @Volatile
    private var view: ActiveView = ActiveView.NONE

    fun snapshot(): ActiveView = view

    fun set(next: ActiveView) {
        view = next
    }
}

/** Pure decisions for incoming-message notifications, kept apart from Android so they can be tested. */
internal object NotifyPolicy {
    const val PREVIEW_MAX = 120
    const val IMAGE_PREVIEW = "[ IMAGE ]"
    const val EMPTY_PREVIEW = "New message"
    const val UNKNOWN_SENDER = "Unknown sender"

    /** False only when the app is on screen and showing the conversation the message belongs to. */
    fun shouldNotify(active: ActiveView, threadId: Long, address: String): Boolean {
        if (!active.appVisible) return true
        val sameThread = threadId > 0L && active.threadId == threadId
        val sameAddress = address.isNotBlank() && active.address.isNotBlank() &&
            PhoneNumbers.sameAddress(active.address, address)
        return !(sameThread || sameAddress)
    }

    fun title(contactName: String?, address: String): String =
        contactName?.takeIf { it.isNotBlank() } ?: address.trim().ifEmpty { UNKNOWN_SENDER }

    fun preview(body: String, hasImage: Boolean): String {
        val flat = body.trim().replace(Regex("\\s+"), " ")
        if (flat.isEmpty()) return if (hasImage) IMAGE_PREVIEW else EMPTY_PREVIEW
        val text = if (flat.length > PREVIEW_MAX) flat.take(PREVIEW_MAX).trimEnd() + "\u2026" else flat
        return if (hasImage) "$IMAGE_PREVIEW $text" else text
    }

    const val REPLY_FAILED = "!! NOT SENT"
    const val REPLY_EMPTY = "Reply was empty"

    /** The line a quick reply adds to the notification: the text when sent, a failure mark (and the text) when not. */
    fun replyLine(reply: String, sent: Boolean): String = when {
        reply.isBlank() -> REPLY_EMPTY
        sent -> reply
        else -> "$REPLY_FAILED: $reply"
    }

    /** One notification per conversation: a new message in the same thread replaces the last. */
    fun notificationId(threadId: Long, address: String): Int =
        if (threadId > 0L) threadId.toInt() else PhoneNumbers.normalize(address).hashCode()

    /**
     * Ask for POST_NOTIFICATIONS once, on Android 13+, after OniSMS becomes the default SMS app
     * (the only time it receives messages). A denial is final; the app keeps working without alerts.
     */
    fun shouldPromptPermission(sdk: Int, granted: Boolean, askedBefore: Boolean, roleHeld: Boolean): Boolean =
        sdk >= 33 && !granted && !askedBefore && roleHeld
}
