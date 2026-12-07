package com.oni3xe.cybrsms.data

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.oni3xe.cybrsms.mms.MmsGallery
import com.oni3xe.cybrsms.mms.MmsTransfer
import com.oni3xe.cybrsms.sms.holdsDefaultSmsRole

class SmsRepository(private val context: Context) {
    private var observer: ContentObserver? = null

    fun hasReadPermission(): Boolean = granted(Manifest.permission.READ_SMS)

    fun hasSendPermission(): Boolean = granted(Manifest.permission.SEND_SMS)

    fun hasContactsPermission(): Boolean = granted(Manifest.permission.READ_CONTACTS)

    fun isDefaultSmsApp(): Boolean = context.holdsDefaultSmsRole()

    fun observe(onChange: () -> Unit) {
        if (observer != null) return
        val next = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                onChange()
            }

            override fun onChange(selfChange: Boolean, uri: Uri?) {
                onChange()
            }
        }
        context.contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, next)
        context.contentResolver.registerContentObserver(Telephony.Mms.CONTENT_URI, true, next)
        observer = next
    }

    fun stopObserving() {
        val current = observer ?: return
        context.contentResolver.unregisterContentObserver(current)
        observer = null
    }

    /**
     * [readable] is false when this process could not read the provider. An empty inbox
     * with the permission (or the SMS role) is still readable.
     */
    fun loadMessages(): LoadedMessages {
        val read = hasReadPermission()
        val role = isDefaultSmsApp()
        if (!read && !role) return LoadedMessages(emptyList(), readable = false)
        // The MMS read is the slow one; run it beside the SMS read instead of after it.
        var mms: List<SmsMessage> = emptyList()
        val mmsThread = kotlin.concurrent.thread(name = "oni-sms-mms-load") {
            mms = runCatching { MmsRepository(context).load() }.getOrDefault(emptyList())
        }
        return try {
            val sms = loadSms(read)
            mmsThread.join()
            LoadedMessages(sms + mms, readable = true)
        } catch (_: SecurityException) {
            mmsThread.join()
            LoadedMessages(emptyList(), readable = false)
        }
    }

    fun threadIdFor(address: String): Long = MmsRepository.threadId(context, address)

    fun prepareAttachment(uri: Uri): ByteArray? = MmsTransfer.prepare(context, uri)

    fun sendMms(address: String, text: String, image: ByteArray, sentAt: Long = System.currentTimeMillis()): Result<Long> =
        MmsTransfer.send(context, address, text, image, sentAt)

    fun retryMms(id: Long): Result<Unit> = MmsTransfer.retry(context, id)

    fun loadPart(partId: Long): ByteArray? = MmsRepository(context).loadPart(partId)

    /** Writes the provider bytes unchanged. Display tint and scanlines are not baked in. */
    fun savePart(partId: Long, mime: String): Boolean {
        val bytes = loadPart(partId) ?: return false
        val ext = if (mime.contains("png")) "png" else "jpg"
        val type = mime.ifBlank { "image/jpeg" }
        return MmsGallery.save(context, bytes, "cybr-mms-$partId.$ext", type)
    }

    fun deleteMessage(message: SmsMessage): Boolean {
        if (!isDefaultSmsApp()) return false
        if (message.kind == MessageKind.MMS) {
            MmsRepository(context).deleteMessage(message.id)
        } else {
            runCatching {
                context.contentResolver.delete(
                    ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, message.id),
                    null,
                    null,
                )
            }
        }
        return true
    }

    fun deleteThread(threadId: Long): Boolean {
        if (!isDefaultSmsApp() || threadId <= 0L) return false
        val args = arrayOf(threadId.toString())
        runCatching {
            context.contentResolver.delete(Telephony.Sms.CONTENT_URI, "${Telephony.Sms.THREAD_ID}=?", args)
        }
        MmsRepository(context).deleteThread(threadId)
        runCatching {
            context.contentResolver.delete(
                ContentUris.withAppendedId(Telephony.Threads.CONTENT_URI, threadId),
                null,
                null,
            )
        }
        return true
    }

    private fun loadSms(readGranted: Boolean): List<SmsMessage> {
        val out = ArrayList<SmsMessage>()
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
            Telephony.Sms.READ,
        )
        val cursor = context.contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            projection,
            null,
            null,
            "${Telephony.Sms.DATE} DESC, ${Telephony.Sms._ID} DESC",
        )
        // A null cursor with no READ_SMS grant is a denial, not an empty inbox. Role holders
        // still attempt the query; a denial there must surface so the prompt can return.
        if (cursor == null) {
            if (readGranted) return emptyList()
            throw SecurityException("READ_SMS")
        }
        cursor.use {
            val id = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
            val thread = cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
            val address = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val body = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val date = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
            val type = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)
            val read = cursor.getColumnIndexOrThrow(Telephony.Sms.READ)
            while (cursor.moveToNext()) {
                out += SmsMessage(
                    id = cursor.getLong(id),
                    threadId = cursor.getLong(thread),
                    address = cursor.getString(address).orEmpty(),
                    body = cursor.getString(body).orEmpty(),
                    date = cursor.getLong(date),
                    type = cursor.getInt(type),
                    read = cursor.getInt(read) != 0,
                )
            }
        }
        return out
    }

    fun resolveDisplayNames(addresses: Collection<String>): Map<String, String> {
        if (!hasContactsPermission() || addresses.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (address in addresses) {
            if (address.isBlank()) continue
            val name = lookupDisplayName(address)
            if (!name.isNullOrBlank()) {
                out[address] = name
                out[PhoneNumbers.normalize(address)] = name
            }
        }
        return out
    }

    fun markThreadRead(threadId: Long) {
        if (!isDefaultSmsApp() || threadId <= 0L) return
        val values = ContentValues().apply { put(Telephony.Sms.READ, 1) }
        runCatching {
            context.contentResolver.update(
                Telephony.Sms.CONTENT_URI,
                values,
                "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.READ} = 0",
                arrayOf(threadId.toString()),
            )
        }
        MmsRepository(context).markThreadRead(threadId)
    }

    fun send(address: String, body: String, sentAt: Long = System.currentTimeMillis()): Result<Unit> {
        val dest = address.trim()
        val text = body.trimEnd()
        if (dest.isEmpty() || text.isBlank()) {
            return Result.failure(IllegalArgumentException("Recipient and message are required"))
        }
        if (!hasSendPermission()) {
            return Result.failure(SecurityException("SEND_SMS is not granted"))
        }
        return runCatching {
            val manager = smsManager()
            val parts = SmsSegments.split(text) { manager.divideMessage(it) }
            if (parts.size <= 1) {
                manager.sendTextMessage(dest, null, text, null, null)
            } else {
                manager.sendMultipartTextMessage(dest, null, ArrayList(parts), null, null)
            }
            if (isDefaultSmsApp()) {
                insertSent(dest, text, sentAt)
            }
            SmsInboxEvents.notifyChanged()
        }
    }

    fun insertInbox(address: String, body: String, date: Long, dateSent: Long): Uri? {
        if (!isDefaultSmsApp()) return null
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, date)
            put(Telephony.Sms.DATE_SENT, dateSent)
            put(Telephony.Sms.READ, 0)
            put(Telephony.Sms.SEEN, 0)
            put(Telephony.Sms.PROTOCOL, 0)
            put(Telephony.Sms.REPLY_PATH_PRESENT, 0)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
            val thread = runCatching { Telephony.Threads.getOrCreateThreadId(context, address) }.getOrDefault(0L)
            if (thread > 0L) put(Telephony.Sms.THREAD_ID, thread)
        }
        return context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
    }

    private fun insertSent(address: String, body: String, sentAt: Long) {
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, sentAt)
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
            val thread = runCatching { Telephony.Threads.getOrCreateThreadId(context, address) }.getOrDefault(0L)
            if (thread > 0L) put(Telephony.Sms.THREAD_ID, thread)
        }
        context.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, values)
    }

    private fun lookupDisplayName(address: String): String? {
        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(address),
        )
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    private fun smsManager(): SmsManager {
        return if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(SmsManager::class.java) ?: SmsManager.getDefault()
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
    }

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

data class LoadedMessages(val messages: List<SmsMessage>, val readable: Boolean)
