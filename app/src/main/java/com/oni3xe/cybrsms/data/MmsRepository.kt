package com.oni3xe.cybrsms.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony
import java.io.File

/** Telephony MMS provider. 1:1 only: one address, one image part. */
class MmsRepository(private val context: Context) {
    /**
     * All MMS rows, or just [onlyId]. Parts and addresses are read with one query each for the
     * whole list; a message the batch did not cover falls back to its own per-message query.
     * The old path ran two provider queries per MMS, which dominated the cold start.
     */
    fun load(onlyId: Long = 0L): List<SmsMessage> {
        val out = ArrayList<SmsMessage>()
        val allParts = if (onlyId > 0L) emptyMap() else loadAllPartMeta()
        val allAddrs = if (onlyId > 0L) emptyMap() else loadAllAddresses()
        runCatching {
            context.contentResolver.query(
                Telephony.Mms.CONTENT_URI,
                arrayOf(
                    Telephony.Mms._ID,
                    Telephony.Mms.THREAD_ID,
                    Telephony.Mms.DATE,
                    Telephony.Mms.MESSAGE_BOX,
                    Telephony.Mms.READ,
                    Telephony.Mms.SUBJECT,
                ),
                if (onlyId > 0L) "${Telephony.Mms._ID}=?" else null,
                if (onlyId > 0L) arrayOf(onlyId.toString()) else null,
                "${Telephony.Mms.DATE} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(Telephony.Mms._ID)
                val threadCol = cursor.getColumnIndexOrThrow(Telephony.Mms.THREAD_ID)
                val dateCol = cursor.getColumnIndexOrThrow(Telephony.Mms.DATE)
                val boxCol = cursor.getColumnIndexOrThrow(Telephony.Mms.MESSAGE_BOX)
                val readCol = cursor.getColumnIndexOrThrow(Telephony.Mms.READ)
                val subjectCol = cursor.getColumnIndexOrThrow(Telephony.Mms.SUBJECT)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val box = cursor.getInt(boxCol)
                    val type = boxToType(box) ?: continue
                    val parts = allParts[id] ?: loadPartMeta(id)
                    val text = parts.firstOrNull { it.mime.equals("text/plain", true) }?.text.orEmpty()
                    val subject = cursor.getString(subjectCol).orEmpty()
                    val image = parts.firstOrNull { it.mime.startsWith("image/") }
                    out += SmsMessage(
                        id = id,
                        threadId = cursor.getLong(threadCol),
                        address = allAddrs[id]?.pick(box) ?: addressFor(id, box),
                        body = text.ifBlank { subject },
                        date = toMillis(cursor.getLong(dateCol)),
                        type = type,
                        read = cursor.getInt(readCol) != 0,
                        kind = MessageKind.MMS,
                        partId = image?.id ?: 0L,
                        mime = image?.mime.orEmpty(),
                    )
                }
            }
        }
        return out
    }

    fun loadPart(partId: Long): ByteArray? {
        if (partId <= 0L) return null
        val uri = ContentUris.withAppendedId(Uri.parse("content://mms/part"), partId)
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { readCapped(it, 8 * 1024 * 1024) }
        }.getOrNull()
    }

    data class Outgoing(val address: String, val text: String, val image: ByteArray, val mime: String)

    fun loadOutgoing(id: Long): Outgoing? {
        val message = load(id).firstOrNull { it.id == id && it.kind == MessageKind.MMS } ?: return null
        if (!message.hasImage()) return null
        val image = loadPart(message.partId) ?: return null
        return Outgoing(message.address, message.body, image, message.mime.ifBlank { "image/jpeg" })
    }

    fun insertRetrieved(message: MmsPdu.Message, fromHint: String): Long {
        // Never drop a retrieved message for a missing sender: fall back to the notification's
        // sender, then to "Unknown".
        val from = senderOf(message.from, fromHint)
        val image = message.image
        val text = message.text.ifBlank { message.subject }
        val date = if (message.dateSeconds > 0L) message.dateSeconds else System.currentTimeMillis() / 1000L
        return insert(
            address = from,
            text = text,
            image = image?.data,
            mime = image?.contentType?.substringBefore(';') ?: "",
            box = Telephony.Mms.MESSAGE_BOX_INBOX,
            messageType = MmsPdu.RETRIEVE,
            dateSeconds = date,
            read = false,
            transactionId = message.transactionId,
        )
    }

    fun insertOutgoing(address: String, text: String, jpeg: ByteArray, dateMillis: Long = System.currentTimeMillis()): Long {
        return insert(
            address = address,
            text = text,
            image = jpeg,
            mime = "image/jpeg",
            box = Telephony.Mms.MESSAGE_BOX_OUTBOX,
            messageType = MmsPdu.SEND_REQ,
            dateSeconds = dateMillis / 1000L,
            read = true,
            transactionId = "",
        )
    }

    fun updateBox(id: Long, box: Int) {
        if (id <= 0L) return
        val values = ContentValues().apply {
            put(Telephony.Mms.MESSAGE_BOX, box)
            if (box == Telephony.Mms.MESSAGE_BOX_SENT) {
                put(Telephony.Mms.READ, 1)
                put(Telephony.Mms.SEEN, 1)
            }
        }
        runCatching {
            context.contentResolver.update(
                ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, id),
                values,
                null,
                null,
            )
        }
    }

    fun deleteMessage(id: Long) {
        if (id <= 0L) return
        runCatching {
            context.contentResolver.delete(ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, id), null, null)
        }
    }

    fun deleteThread(threadId: Long) {
        if (threadId <= 0L) return
        val args = arrayOf(threadId.toString())
        runCatching {
            context.contentResolver.delete(Telephony.Mms.CONTENT_URI, "${Telephony.Mms.THREAD_ID}=?", args)
        }
    }

    fun markThreadRead(threadId: Long) {
        if (threadId <= 0L) return
        val values = ContentValues().apply {
            put(Telephony.Mms.READ, 1)
            put(Telephony.Mms.SEEN, 1)
        }
        runCatching {
            context.contentResolver.update(
                Telephony.Mms.CONTENT_URI,
                values,
                "${Telephony.Mms.THREAD_ID}=? AND ${Telephony.Mms.READ}=0",
                arrayOf(threadId.toString()),
            )
        }
    }

    private fun insert(
        address: String,
        text: String,
        image: ByteArray?,
        mime: String,
        box: Int,
        messageType: Int,
        dateSeconds: Long,
        read: Boolean,
        transactionId: String,
    ): Long {
        val address = clean(address)
        if (address.isBlank()) return 0L
        val thread = runCatching { Telephony.Threads.getOrCreateThreadId(context, address) }.getOrDefault(0L)
        val values = ContentValues().apply {
            put(Telephony.Mms.MESSAGE_BOX, box)
            put(Telephony.Mms.DATE, dateSeconds)
            put(Telephony.Mms.DATE_SENT, dateSeconds)
            put(Telephony.Mms.READ, if (read) 1 else 0)
            put(Telephony.Mms.SEEN, if (read) 1 else 0)
            put(Telephony.Mms.MESSAGE_TYPE, messageType)
            put(Telephony.Mms.MMS_VERSION, 16)
            put(Telephony.Mms.CONTENT_TYPE, "application/vnd.wap.multipart.related")
            put(Telephony.Mms.TEXT_ONLY, if (image == null || image.isEmpty()) 1 else 0)
            if (thread > 0L) put(Telephony.Mms.THREAD_ID, thread)
            if (transactionId.isNotBlank()) put(Telephony.Mms.TRANSACTION_ID, transactionId)
            val size = (image?.size ?: 0) + text.length
            put(Telephony.Mms.MESSAGE_SIZE, size)
        }
        val uri = runCatching {
            val inbox = if (box == Telephony.Mms.MESSAGE_BOX_INBOX) {
                Telephony.Mms.Inbox.CONTENT_URI
            } else {
                Telephony.Mms.CONTENT_URI
            }
            context.contentResolver.insert(inbox, values)
        }.getOrNull() ?: return 0L
        val id = ContentUris.parseId(uri)
        val addrType = if (box == Telephony.Mms.MESSAGE_BOX_INBOX) 137 else 151
        insertAddr(id, address, addrType)
        var seq = 0
        if (text.isNotBlank()) insertText(id, text, seq++)
        if (image != null && image.isNotEmpty()) insertImage(id, image, mime.ifBlank { "image/jpeg" }, seq)
        return id
    }

    private fun insertAddr(id: Long, address: String, type: Int) {
        val values = ContentValues().apply {
            put(Telephony.Mms.Addr.ADDRESS, address)
            put(Telephony.Mms.Addr.CHARSET, 106)
            put(Telephony.Mms.Addr.TYPE, type)
        }
        runCatching {
            context.contentResolver.insert(Uri.parse("content://mms/$id/addr"), values)
        }
    }

    private fun insertText(id: Long, text: String, seq: Int) {
        val values = ContentValues().apply {
            put(Telephony.Mms.Part.SEQ, seq)
            put(Telephony.Mms.Part.CONTENT_TYPE, "text/plain")
            put(Telephony.Mms.Part.CHARSET, 106)
            put(Telephony.Mms.Part.NAME, "text.txt")
            put(Telephony.Mms.Part.TEXT, text)
        }
        runCatching { context.contentResolver.insert(Uri.parse("content://mms/$id/part"), values) }
    }

    private fun insertImage(id: Long, bytes: ByteArray, mime: String, seq: Int) {
        val name = if (mime.contains("png")) "image.png" else "image.jpg"
        val values = ContentValues().apply {
            put(Telephony.Mms.Part.SEQ, seq)
            put(Telephony.Mms.Part.CONTENT_TYPE, mime)
            put(Telephony.Mms.Part.NAME, name)
            put(Telephony.Mms.Part.CONTENT_ID, "<image>")
            put(Telephony.Mms.Part.CONTENT_LOCATION, name)
        }
        val uri = runCatching {
            context.contentResolver.insert(Uri.parse("content://mms/$id/part"), values)
        }.getOrNull() ?: return
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
        }
    }

    private data class PartMeta(val id: Long, val mime: String, val text: String)

    private fun loadPartMeta(messageId: Long): List<PartMeta> {
        val out = ArrayList<PartMeta>()
        runCatching {
            context.contentResolver.query(
                Uri.parse("content://mms/$messageId/part"),
                arrayOf(Telephony.Mms.Part._ID, Telephony.Mms.Part.CONTENT_TYPE, Telephony.Mms.Part.TEXT),
                null,
                null,
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(Telephony.Mms.Part._ID)
                val typeCol = cursor.getColumnIndexOrThrow(Telephony.Mms.Part.CONTENT_TYPE)
                val textCol = cursor.getColumnIndex(Telephony.Mms.Part.TEXT)
                while (cursor.moveToNext()) {
                    val mime = cursor.getString(typeCol).orEmpty().substringBefore(';').lowercase()
                    if (mime == "application/smil") continue
                    val text = if (textCol >= 0) cursor.getString(textCol).orEmpty() else ""
                    out += PartMeta(cursor.getLong(idCol), mime, text)
                }
            }
        }
        return out
    }

    /** Every non-SMIL part for every MMS in one query, keyed by message id. Empty when unsupported. */
    private fun loadAllPartMeta(): Map<Long, List<PartMeta>> {
        val out = HashMap<Long, ArrayList<PartMeta>>()
        runCatching {
            context.contentResolver.query(
                Uri.parse("content://mms/part"),
                arrayOf(
                    Telephony.Mms.Part._ID,
                    Telephony.Mms.Part.MSG_ID,
                    Telephony.Mms.Part.CONTENT_TYPE,
                    Telephony.Mms.Part.TEXT,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(Telephony.Mms.Part._ID)
                val midCol = cursor.getColumnIndexOrThrow(Telephony.Mms.Part.MSG_ID)
                val typeCol = cursor.getColumnIndexOrThrow(Telephony.Mms.Part.CONTENT_TYPE)
                val textCol = cursor.getColumnIndex(Telephony.Mms.Part.TEXT)
                while (cursor.moveToNext()) {
                    val mime = cursor.getString(typeCol).orEmpty().substringBefore(';').lowercase()
                    if (mime == "application/smil") continue
                    val text = if (textCol >= 0) cursor.getString(textCol).orEmpty() else ""
                    out.getOrPut(cursor.getLong(midCol)) { ArrayList() } += PartMeta(cursor.getLong(idCol), mime, text)
                }
            }
        }.onFailure { out.clear() }
        return out
    }

    private class Addrs(val inbound: String, val outbound: String, val fallback: String) {
        fun pick(box: Int): String? {
            val want = if (box == Telephony.Mms.MESSAGE_BOX_INBOX) inbound else outbound
            return want.ifBlank { fallback }.ifBlank { null }
        }
    }

    /** Every MMS address row in one query, keyed by message id. Empty when unsupported. */
    private fun loadAllAddresses(): Map<Long, Addrs> {
        val inbound = HashMap<Long, String>()
        val outbound = HashMap<Long, String>()
        val fallback = HashMap<Long, String>()
        val ids = HashSet<Long>()
        runCatching {
            context.contentResolver.query(
                Uri.parse("content://mms/addr"),
                arrayOf(Telephony.Mms.Addr.MSG_ID, Telephony.Mms.Addr.ADDRESS, Telephony.Mms.Addr.TYPE),
                null,
                null,
                null,
            )?.use { cursor ->
                val midCol = cursor.getColumnIndexOrThrow(Telephony.Mms.Addr.MSG_ID)
                val addrCol = cursor.getColumnIndexOrThrow(Telephony.Mms.Addr.ADDRESS)
                val typeCol = cursor.getColumnIndexOrThrow(Telephony.Mms.Addr.TYPE)
                while (cursor.moveToNext()) {
                    val addr = cursor.getString(addrCol).orEmpty()
                    if (addr.isBlank() || addr.equals("insert-address-token", true)) continue
                    val mid = cursor.getLong(midCol)
                    val cleaned = clean(addr)
                    ids += mid
                    when (cursor.getInt(typeCol)) {
                        137 -> inbound.putIfAbsent(mid, cleaned)
                        151 -> outbound.putIfAbsent(mid, cleaned)
                    }
                    fallback.putIfAbsent(mid, cleaned)
                }
            }
        }.onFailure { ids.clear() }
        return ids.associateWith { Addrs(inbound[it].orEmpty(), outbound[it].orEmpty(), fallback[it].orEmpty()) }
    }

    private fun addressFor(id: Long, box: Int): String {
        val want = if (box == Telephony.Mms.MESSAGE_BOX_INBOX) 137 else 151
        var fallback = ""
        runCatching {
            context.contentResolver.query(
                Uri.parse("content://mms/$id/addr"),
                arrayOf(Telephony.Mms.Addr.ADDRESS, Telephony.Mms.Addr.TYPE),
                null,
                null,
                null,
            )?.use { cursor ->
                val addrCol = cursor.getColumnIndexOrThrow(Telephony.Mms.Addr.ADDRESS)
                val typeCol = cursor.getColumnIndexOrThrow(Telephony.Mms.Addr.TYPE)
                while (cursor.moveToNext()) {
                    val addr = cursor.getString(addrCol).orEmpty()
                    if (addr.isBlank() || addr.equals("insert-address-token", true)) continue
                    val cleaned = clean(addr)
                    if (cursor.getInt(typeCol) == want) return cleaned
                    if (fallback.isBlank()) fallback = cleaned
                }
            }
        }
        return fallback
    }

    private fun boxToType(box: Int): Int? = when (box) {
        Telephony.Mms.MESSAGE_BOX_INBOX -> TYPE_INBOX
        Telephony.Mms.MESSAGE_BOX_SENT -> TYPE_SENT
        Telephony.Mms.MESSAGE_BOX_OUTBOX -> TYPE_OUTBOX
        Telephony.Mms.MESSAGE_BOX_FAILED -> TYPE_FAILED
        else -> null
    }

    private fun clean(raw: String): String = raw.substringBefore('/').substringBefore(';').trim()

    private fun toMillis(date: Long): Long =
        if (date in 1L until 1_000_000_000_000L) date * 1000L else date

    companion object {
        /** Sender stored when neither the retrieved PDU nor the notification names one. */
        const val UNKNOWN_SENDER = "Unknown"

        /** PDU sender, else the notification sender, else [UNKNOWN_SENDER]. Strips "/TYPE=PLMN" suffixes. */
        fun senderOf(from: String, hint: String): String =
            usableAddress(from) ?: usableAddress(hint) ?: UNKNOWN_SENDER

        private fun usableAddress(raw: String): String? {
            val cleaned = raw.substringBefore('/').substringBefore(';').trim()
            return cleaned.takeUnless { it.isBlank() || it.equals("insert-address-token", ignoreCase = true) }
        }

        fun threadId(context: Context, address: String): Long =
            runCatching { Telephony.Threads.getOrCreateThreadId(context, address) }.getOrDefault(0L)

        fun pduFile(context: Context, name: String): File {
            val dir = File(context.cacheDir, "mms")
            dir.mkdirs()
            return File(dir, name)
        }
    }
}
