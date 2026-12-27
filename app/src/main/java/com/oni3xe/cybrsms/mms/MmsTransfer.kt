package com.oni3xe.cybrsms.mms

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.CarrierConfigManager
import android.telephony.SmsManager
import com.oni3xe.cybrsms.data.ConversationMetas
import com.oni3xe.cybrsms.data.MmsBitmap
import com.oni3xe.cybrsms.data.MmsImageBudget
import com.oni3xe.cybrsms.data.MmsPdu
import com.oni3xe.cybrsms.data.MmsRepository
import com.oni3xe.cybrsms.data.SmsInboxEvents
import com.oni3xe.cybrsms.notify.IncomingNotifier
import com.oni3xe.cybrsms.sms.MmsStatusReceiver
import com.oni3xe.cybrsms.sms.holdsDefaultSmsRole
import java.io.File

/** WAP-push download and 1:1 send through SmsManager. The platform uses the carrier MMSC. */
internal object MmsTransfer {
    const val ACTION_SENT = "com.oni3xe.cybrsms.action.MMS_SENT"
    const val ACTION_DOWNLOADED = "com.oni3xe.cybrsms.action.MMS_DOWNLOADED"
    const val EXTRA_ID = "mms_id"
    const val EXTRA_PATH = "path"
    const val EXTRA_FROM = "from_addr"
    const val EXTRA_URI = "pdu_uri"
    const val EXTRA_TX = "tx_token"

    fun handlePush(context: Context, intent: Intent) {
        if (Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION != intent.action) return
        val raw = intent.getByteArrayExtra("data") ?: return
        val message = MmsPdu.parse(raw) ?: return
        if (message.isRetrieve) {
            storeRetrieved(context, message, "")
            return
        }
        if (!message.isNotification || message.contentLocation.isBlank()) return
        val nowSeconds = System.currentTimeMillis() / 1000L
        if (message.expiryAbsolute > 0L && message.expiryAbsolute < nowSeconds) return
        val token = MmsTx.token(message.transactionId, raw)
        // Stored already, or a download for this transaction is still running: skip the duplicate push.
        if (MmsTx.seen(context, token) || !MmsTx.begin(token)) return
        val file = MmsRepository.pduFile(context, "dl-${System.currentTimeMillis()}.mms")
        if (!file.exists()) file.writeBytes(ByteArray(0))
        val uri = MmsFiles.uri(context, file)
        MmsFiles.grant(context, uri)
        val pending = pending(context, ACTION_DOWNLOADED, file.name.hashCode()) {
            putExtra(EXTRA_PATH, file.absolutePath)
            putExtra(EXTRA_FROM, message.from)
            putExtra(EXTRA_URI, uri.toString())
            putExtra(EXTRA_TX, token)
        }
        try {
            context.systemSmsManager().downloadMultimediaMessage(
                context,
                message.contentLocation,
                uri,
                null,
                pending,
            )
            // Marked as seen only once onDownloaded stores it.
        } catch (_: Throwable) {
            MmsTx.end(token)
            MmsFiles.revoke(context, uri)
            file.delete()
        }
    }

    fun onDownloaded(context: Context, intent: Intent, code: Int) {
        val path = intent.getStringExtra(EXTRA_PATH)
        val token = intent.getStringExtra(EXTRA_TX)
        var stored = false
        try {
            if (path == null) return
            val from = intent.getStringExtra(EXTRA_FROM).orEmpty()
            if (code != Activity.RESULT_OK) return
            // Read the downloaded PDU before release() deletes the file.
            val bytes = runCatching { File(path).readBytes() }.getOrNull() ?: return
            if (bytes.isEmpty()) return
            val message = MmsPdu.parse(bytes) ?: return
            stored = storeRetrieved(context, message, from)
        } finally {
            release(context, intent)
            if (!token.isNullOrBlank()) {
                // Only a stored message blocks later redeliveries; a failed download stays retryable.
                if (stored) MmsTx.mark(context, token)
                MmsTx.end(token)
            }
        }
    }

    fun send(context: Context, address: String, text: String, image: ByteArray, sentAt: Long = System.currentTimeMillis()): Result<Long> {
        val dest = address.trim()
        if (dest.isEmpty() || dest.indexOf(',') >= 0 || dest.indexOf(';') >= 0) {
            return Result.failure(IllegalArgumentException("1:1 ONLY"))
        }
        if (!isDefault(context)) {
            return Result.failure(IllegalStateException("SET DEFAULT SMS APP TO SEND MMS"))
        }
        val jpeg = fit(context, text, image) ?: return Result.failure(IllegalArgumentException("COULD NOT READ IMAGE"))
        val repo = MmsRepository(context)
        val id = repo.insertOutgoing(dest, text, jpeg, sentAt)
        if (id <= 0L) return Result.failure(IllegalStateException("MMS SEND FAILED"))
        val thread = MmsRepository.threadId(context, dest)
        return try {
            dispatch(context, id, dest, text, jpeg)
            Result.success(thread)
        } catch (_: Throwable) {
            repo.updateBox(id, Telephony.Mms.MESSAGE_BOX_FAILED)
            SmsInboxEvents.notifyChanged()
            Result.success(thread)
        }
    }

    fun retry(context: Context, id: Long): Result<Unit> {
        if (!isDefault(context)) {
            return Result.failure(IllegalStateException("SET DEFAULT SMS APP TO SEND MMS"))
        }
        val outgoing = MmsRepository(context).loadOutgoing(id)
            ?: return Result.failure(IllegalStateException("MMS SEND FAILED"))
        val repo = MmsRepository(context)
        repo.updateBox(id, Telephony.Mms.MESSAGE_BOX_OUTBOX)
        SmsInboxEvents.notifyChanged()
        return try {
            dispatch(context, id, outgoing.address, outgoing.text, outgoing.image)
            Result.success(Unit)
        } catch (_: Throwable) {
            repo.updateBox(id, Telephony.Mms.MESSAGE_BOX_FAILED)
            SmsInboxEvents.notifyChanged()
            Result.failure(IllegalStateException("MMS SEND FAILED"))
        }
    }

    fun onSent(context: Context, intent: Intent, code: Int) {
        val id = intent.getLongExtra(EXTRA_ID, 0L)
        release(context, intent)
        MmsRepository(context).updateBox(id, sentBox(code))
        SmsInboxEvents.notifyChanged()
    }

    /**
     * Final box for an outgoing MMS. Only the platform's sent result decides it: RESULT_OK is
     * sent, every SmsManager.MMS_ERROR_* code is failed.
     */
    fun sentBox(code: Int): Int = if (code == Activity.RESULT_OK) {
        Telephony.Mms.MESSAGE_BOX_SENT
    } else {
        Telephony.Mms.MESSAGE_BOX_FAILED
    }

    /** Stores a retrieved MMS; true when it was inserted into the inbox. */
    private fun storeRetrieved(context: Context, message: MmsPdu.Message, fromHint: String): Boolean {
        val address = MmsRepository.senderOf(message.from, fromHint)
        var thread = 0L
        if (address.isNotBlank()) {
            thread = MmsRepository.threadId(context, address)
            if (thread > 0L) ConversationMetas.get(context).unarchiveBlocking(thread)
        }
        val id = MmsRepository(context).insertRetrieved(message, fromHint)
        if (id > 0L) {
            SmsInboxEvents.notifyChanged()
            val text = message.text.ifBlank { message.subject }
            runCatching {
                IncomingNotifier.post(context, address, text, hasImage = message.image != null, threadId = thread, date = System.currentTimeMillis())
            }
        }
        return id > 0L
    }

    fun prepare(context: Context, uri: Uri): ByteArray? {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { com.oni3xe.cybrsms.data.readCapped(it, 20 * 1024 * 1024) }
        }.getOrNull() ?: return null
        return fit(context, "", bytes)
    }

    private fun fit(context: Context, text: String, image: ByteArray): ByteArray? {
        val reported = carrierMax(context)
        val limit = MmsImageBudget.carrierLimit(reported)
        var jpeg = MmsBitmap.compress(image, MmsImageBudget.imageBudget(reported, text.toByteArray(Charsets.UTF_8).size))
        if (jpeg.isEmpty()) return null
        var guard = 0
        while (guard < 4) {
            val probe = MmsPdu.composeSend(text = text, image = jpeg, to = "0", transactionId = "t", dateSeconds = 0L)
            if (probe.size <= limit) return jpeg
            jpeg = MmsBitmap.compress(jpeg, (jpeg.size * 7) / 10)
            if (jpeg.isEmpty()) return null
            guard++
        }
        return null
    }

    private fun dispatch(context: Context, id: Long, address: String, text: String, jpeg: ByteArray) {
        val pdu = MmsPdu.composeSend(
            to = address,
            transactionId = "t$id" + (System.currentTimeMillis() % 100000L),
            dateSeconds = System.currentTimeMillis() / 1000L,
            text = text,
            image = jpeg,
        )
        val file = MmsRepository.pduFile(context, "out-$id.mms")
        file.writeBytes(pdu)
        val uri = MmsFiles.uri(context, file)
        MmsFiles.grant(context, uri)
        val pending = pending(context, ACTION_SENT, id.toInt()) {
            putExtra(EXTRA_ID, id)
            putExtra(EXTRA_PATH, file.absolutePath)
            putExtra(EXTRA_URI, uri.toString())
        }
        context.systemSmsManager().sendMultimediaMessage(context, uri, null, null, pending)
    }

    private fun release(context: Context, intent: Intent) {
        val uri = intent.getStringExtra(EXTRA_URI)?.let { runCatching { Uri.parse(it) }.getOrNull() }
        if (uri != null) MmsFiles.revoke(context, uri)
        val path = intent.getStringExtra(EXTRA_PATH)
        if (!path.isNullOrBlank()) runCatching { File(path).delete() }
    }

    private fun pending(context: Context, action: String, request: Int, fill: Intent.() -> Unit): PendingIntent {
        val intent = Intent(context, MmsStatusReceiver::class.java).setAction(action).apply(fill)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, request, intent, flags)
    }

    private fun isDefault(context: Context): Boolean = context.holdsDefaultSmsRole()

    /**
     * Carrier MMS cap when the platform allows the read. [READ_PHONE_STATE] is not requested;
     * a rejection falls through to the 300KB budget in [MmsImageBudget].
     */
    @SuppressLint("MissingPermission")
    private fun carrierMax(context: Context): Int = runCatching {
        val manager = context.getSystemService(CarrierConfigManager::class.java) ?: return 0
        val key = CarrierConfigManager.KEY_MMS_MAX_MESSAGE_SIZE_INT
        val bundle = if (Build.VERSION.SDK_INT >= 34) {
            manager.getConfig(key)
        } else {
            @Suppress("DEPRECATION")
            manager.config
        }
        bundle?.getInt(key, 0) ?: 0
    }.getOrDefault(0)
}

internal fun Context.systemSmsManager(): SmsManager {
    return if (Build.VERSION.SDK_INT >= 31) {
        getSystemService(SmsManager::class.java) ?: @Suppress("DEPRECATION") SmsManager.getDefault()
    } else {
        @Suppress("DEPRECATION")
        SmsManager.getDefault()
    }
}
