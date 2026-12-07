package com.oni3xe.cybrsms.data

import java.io.ByteArrayOutputStream
import kotlin.math.min

/**
 * Minimal OMA MMS codec for 1:1 traffic: notification-ind (download URL), retrieve-conf
 * (incoming parts) and send-req (outgoing image plus optional text). No group headers.
 */
object MmsPdu {
    const val SEND_REQ = 128
    const val NOTIFICATION = 130
    const val RETRIEVE = 132

    private const val H_BCC = 0x81
    private const val H_CC = 0x82
    private const val H_CONTENT_LOCATION = 0x83
    private const val H_CONTENT_TYPE = 0x84
    private const val H_DATE = 0x85
    private const val H_EXPIRY = 0x88
    private const val H_FROM = 0x89
    private const val H_MESSAGE_CLASS = 0x8A
    private const val H_MESSAGE_ID = 0x8B
    private const val H_MESSAGE_TYPE = 0x8C
    private const val H_VERSION = 0x8D
    private const val H_MESSAGE_SIZE = 0x8E
    private const val H_SUBJECT = 0x96
    private const val H_TO = 0x97
    private const val H_TRANSACTION_ID = 0x98

    private const val PART_LOCATION = 0x8E
    private const val PART_ID = 0xC0
    private const val PARAM_CHARSET = 0x81
    private const val PARAM_TYPE = 0x89
    private const val PARAM_START = 0x8A
    private const val PARAM_START_ALT = 0x99
    private const val ADDRESS_PRESENT = 0x80
    private const val INSERT_ADDRESS = 0x81
    private const val MULTIPART_RELATED = 0x33
    private const val TEXT_PLAIN = 0x03
    private const val IMAGE_JPEG = 0x1E
    private const val IMAGE_PNG = 0x20
    private const val IMAGE_GIF = 0x1D

    data class Part(
        val contentType: String,
        val contentId: String,
        val location: String,
        val data: ByteArray,
        val charset: Int,
    )

    data class Message(
        val messageType: Int,
        val transactionId: String,
        val from: String,
        val to: List<String>,
        val dateSeconds: Long,
        val subject: String,
        val contentLocation: String,
        val messageSize: Long,
        val expiryAbsolute: Long,
        val parts: List<Part>,
    ) {
        val isNotification: Boolean get() = messageType == NOTIFICATION
        val isRetrieve: Boolean get() = messageType == RETRIEVE
        val isSendReq: Boolean get() = messageType == SEND_REQ

        val text: String
            get() = parts.firstOrNull { it.contentType.substringBefore(';').equals("text/plain", true) }
                ?.data?.toString(Charsets.UTF_8)?.trimEnd('\u0000').orEmpty()

        val image: Part?
            get() = parts.firstOrNull { it.contentType.substringBefore(';').startsWith("image/") }
    }

    fun locate(data: ByteArray): ByteArray {
        if (data.size >= 2 && u8(data[0]) == H_MESSAGE_TYPE) return data
        val limit = min(data.size - 1, 96)
        var i = 0
        while (i < limit) {
            if (u8(data[i]) == H_MESSAGE_TYPE) {
                val type = u8(data[i + 1])
                if (type in SEND_REQ..0x86) return data.copyOfRange(i, data.size)
            }
            i++
        }
        return data
    }

    fun parse(data: ByteArray): Message? = runCatching { parseStrict(locate(data)) }.getOrNull()

    fun composeSend(
        to: String,
        transactionId: String,
        dateSeconds: Long,
        text: String,
        image: ByteArray,
        imageType: String = "image/jpeg",
        imageName: String = "image.jpg",
    ): ByteArray {
        val blobs = ArrayList<ByteArray>(3)
        blobs += partBlob(
            contentType = "application/smil",
            contentId = "<smil>",
            location = "smil.xml",
            data = smil(text.isNotEmpty(), imageName).toByteArray(Charsets.UTF_8),
            charset = 0,
        )
        if (text.isNotEmpty()) {
            blobs += partBlob("text/plain", "<text>", "text.txt", text.toByteArray(Charsets.UTF_8), 106)
        }
        blobs += partBlob(imageType, "<image>", imageName, image, 0)
        val body = Buf()
        body.uintvar(blobs.size)
        for (blob in blobs) body.raw(blob)

        val head = Buf()
        head.b(H_MESSAGE_TYPE)
        head.b(SEND_REQ)
        head.b(H_TRANSACTION_ID)
        head.text(transactionId)
        head.b(H_VERSION)
        head.b(0x90)
        head.b(H_FROM)
        head.b(1)
        head.b(INSERT_ADDRESS)
        head.b(H_TO)
        head.text(to)
        head.b(H_DATE)
        head.longInt(dateSeconds)
        head.b(H_MESSAGE_CLASS)
        head.b(ADDRESS_PRESENT)
        head.b(H_CONTENT_TYPE)
        head.raw(contentTypeValue(MULTIPART_RELATED, "<smil>", "application/smil"))
        head.raw(body.toByteArray())
        return head.toByteArray()
    }

    private fun smil(hasText: Boolean, imageName: String): String {
        val img = "<img src=\"$imageName\" region=\"Image\"/>"
        val caption = if (hasText) "<text src=\"text.txt\" region=\"Text\"/>" else ""
        return "<smil><head><layout><root-layout width=\"100%\" height=\"100%\"/>" +
            "<region id=\"Image\" fit=\"meet\"/><region id=\"Text\" height=\"20%\" top=\"80%\"/>" +
            "</layout></head><body><par dur=\"5000ms\">$img$caption</par></body></smil>"
    }

    private fun parseStrict(data: ByteArray): Message {
        val cursor = Cursor(data)
        var messageType = 0
        var transactionId = ""
        var from = ""
        val to = ArrayList<String>()
        var dateSeconds = 0L
        var subject = ""
        var contentLocation = ""
        var messageSize = 0L
        var expiryAbsolute = 0L
        while (cursor.has()) {
            when (val field = cursor.u8()) {
                H_MESSAGE_TYPE -> messageType = cursor.u8()
                H_TRANSACTION_ID -> transactionId = cursor.text(cursor.data.size)
                H_VERSION -> cursor.u8()
                H_FROM -> from = parseFrom(cursor)
                H_TO -> to += cursor.encodedString(cursor.data.size)
                H_CC, H_BCC -> cursor.encodedString(cursor.data.size)
                H_DATE -> dateSeconds = cursor.longInt()
                H_SUBJECT -> subject = cursor.encodedString(cursor.data.size)
                H_CONTENT_LOCATION -> contentLocation = cursor.text(cursor.data.size)
                H_MESSAGE_SIZE -> messageSize = cursor.longInt()
                H_EXPIRY -> expiryAbsolute = parseExpiry(cursor)
                H_MESSAGE_ID -> cursor.text(cursor.data.size)
                H_MESSAGE_CLASS -> cursor.skipValue()
                H_CONTENT_TYPE -> {
                    cursor.skipContentType()
                    break
                }
                else -> cursor.skipValue()
            }
        }
        val parts = if (cursor.has()) parseParts(cursor) else emptyList()
        return Message(
            messageType = messageType,
            transactionId = transactionId,
            from = from,
            to = to,
            dateSeconds = dateSeconds,
            subject = subject,
            contentLocation = contentLocation,
            messageSize = messageSize,
            expiryAbsolute = expiryAbsolute,
            parts = parts,
        )
    }

    private fun parseFrom(cursor: Cursor): String {
        val len = cursor.valueLength()
        val end = (cursor.i + len).coerceAtMost(cursor.data.size)
        if (cursor.i >= end) return ""
        val token = cursor.u8()
        val addr = if (token == INSERT_ADDRESS || cursor.i >= end) "" else cursor.encodedString(end)
        cursor.i = end
        return addr.trim()
    }

    private fun parseExpiry(cursor: Cursor): Long {
        val len = cursor.valueLength()
        val end = (cursor.i + len).coerceAtMost(cursor.data.size)
        if (cursor.i >= end) {
            cursor.i = end
            return 0L
        }
        val token = cursor.u8()
        val value = if (cursor.i < end) cursor.longInt() else 0L
        cursor.i = end
        return if (token == ADDRESS_PRESENT) value else 0L
    }

    private fun parseParts(cursor: Cursor): List<Part> {
        val count = cursor.uintvar()
        if (count > 32) throw IllegalArgumentException("too many parts")
        val parts = ArrayList<Part>(count)
        repeat(count) {
            val headerLen = cursor.uintvar()
            val dataLen = cursor.uintvar()
            if (dataLen > 2 * 1024 * 1024) throw IllegalArgumentException("part too large")
            val headerEnd = (cursor.i + headerLen).coerceAtMost(cursor.data.size)
            val part = parsePartHeaders(cursor, headerEnd)
            cursor.i = headerEnd
            parts += part.copy(data = cursor.bytes(dataLen))
        }
        return parts
    }

    private fun parsePartHeaders(cursor: Cursor, end: Int): Part {
        var type = ""
        var id = ""
        var location = ""
        var charset = 0
        if (cursor.i < end) {
            if (cursor.peek() in 0..31) {
                val len = cursor.valueLength()
                val ctEnd = min(cursor.i + len, end)
                type = cursor.mediaType(ctEnd)
                while (cursor.i < ctEnd) {
                    val param = cursor.u8()
                    if (param == PARAM_CHARSET) charset = cursor.charsetValue(ctEnd) else cursor.skipParam(ctEnd)
                }
                cursor.i = ctEnd
            } else {
                type = cursor.mediaType(end)
            }
        }
        while (cursor.i < end) {
            when (cursor.u8()) {
                PART_LOCATION -> location = cursor.text(end)
                PART_ID -> id = cursor.text(end).trim('"').trim('<', '>')
                PARAM_CHARSET -> charset = cursor.charsetValue(end)
                else -> if (cursor.i < end) cursor.skipParam(end)
            }
        }
        return Part(type, id, location, ByteArray(0), charset)
    }

    private fun contentTypeValue(shortType: Int, start: String, typeName: String): ByteArray {
        val inner = Buf()
        inner.b(shortType or 0x80)
        inner.b(PARAM_START)
        inner.text(start)
        inner.b(PARAM_TYPE)
        inner.text(typeName)
        val raw = inner.toByteArray()
        val out = Buf()
        out.valueLength(raw.size)
        out.raw(raw)
        return out.toByteArray()
    }

    private fun partBlob(contentType: String, contentId: String, location: String, data: ByteArray, charset: Int): ByteArray {
        val headers = Buf()
        headers.raw(partContentType(contentType, charset))
        headers.b(PART_LOCATION)
        headers.text(location)
        headers.b(PART_ID)
        headers.b('"'.code)
        headers.raw(contentId.toByteArray(Charsets.UTF_8))
        headers.b('"'.code)
        headers.b(0)
        val headerBytes = headers.toByteArray()
        val out = Buf()
        out.uintvar(headerBytes.size)
        out.uintvar(data.size)
        out.raw(headerBytes)
        out.raw(data)
        return out.toByteArray()
    }

    private fun partContentType(type: String, charset: Int): ByteArray {
        val known = wellKnown(type)
        if (known >= 0 && charset <= 0) return byteArrayOf((known or 0x80).toByte())
        val inner = Buf()
        if (known >= 0) inner.b(known or 0x80) else inner.text(type)
        if (charset > 0) {
            inner.b(PARAM_CHARSET)
            if (charset < 128) inner.b(charset or 0x80) else inner.longInt(charset.toLong())
        }
        val raw = inner.toByteArray()
        val out = Buf()
        out.valueLength(raw.size)
        out.raw(raw)
        return out.toByteArray()
    }

    private fun wellKnown(type: String): Int = when (type.lowercase()) {
        "text/plain" -> TEXT_PLAIN
        "image/jpeg" -> IMAGE_JPEG
        "image/png" -> IMAGE_PNG
        "image/gif" -> IMAGE_GIF
        "application/vnd.wap.multipart.related" -> MULTIPART_RELATED
        else -> -1
    }

    private fun mediaName(index: Int): String = when (index) {
        TEXT_PLAIN -> "text/plain"
        IMAGE_GIF -> "image/gif"
        IMAGE_JPEG -> "image/jpeg"
        IMAGE_PNG -> "image/png"
        0x23 -> "application/vnd.wap.multipart.mixed"
        MULTIPART_RELATED -> "application/vnd.wap.multipart.related"
        else -> "application/octet-stream"
    }

    private fun u8(b: Byte): Int = b.toInt() and 255

    private class Buf {
        private val out = ByteArrayOutputStream()
        fun b(v: Int) { out.write(v and 255) }
        fun raw(bytes: ByteArray) { out.write(bytes) }
        fun text(value: String) {
            val bytes = value.toByteArray(Charsets.UTF_8)
            if (bytes.isNotEmpty() && u8(bytes[0]) >= 128) b(127)
            out.write(bytes)
            b(0)
        }
        fun uintvar(value: Int) {
            val stack = ArrayList<Int>(4)
            var rest = value
            stack.add(rest and 127)
            rest = rest ushr 7
            while (rest > 0) {
                stack.add((rest and 127) or 128)
                rest = rest ushr 7
            }
            for (i in stack.indices.reversed()) b(stack[i])
        }
        fun valueLength(len: Int) {
            if (len < 31) b(len) else {
                b(31)
                uintvar(len)
            }
        }
        fun longInt(value: Long) {
            val bytes = ArrayList<Int>(8)
            var rest = value
            if (rest <= 0L) bytes.add(0) else {
                while (rest > 0L) {
                    bytes.add((rest and 255L).toInt())
                    rest = rest ushr 8
                }
            }
            b(bytes.size)
            for (i in bytes.indices.reversed()) b(bytes[i])
        }
        fun size(): Int = out.size()
        fun toByteArray(): ByteArray = out.toByteArray()
    }

    private class Cursor(val data: ByteArray) {
        var i: Int = 0
        fun has(): Boolean = i < data.size
        fun u8(): Int {
            if (i >= data.size) throw IllegalArgumentException("truncated")
            return data[i++].toInt() and 255
        }
        fun peek(): Int = if (i < data.size) data[i].toInt() and 255 else -1
        fun bytes(n: Int): ByteArray {
            if (n < 0 || i + n > data.size) throw IllegalArgumentException("truncated")
            val slice = data.copyOfRange(i, i + n)
            i += n
            return slice
        }
        fun uintvar(): Int {
            var value = 0
            repeat(5) {
                val b = u8()
                value = (value shl 7) or (b and 127)
                if (b and 128 == 0) return value
            }
            throw IllegalArgumentException("uintvar")
        }
        fun valueLength(): Int {
            val b = u8()
            return if (b < 31) b else uintvar()
        }
        fun longInt(): Long {
            val n = u8()
            if (n > 8) throw IllegalArgumentException("long-int")
            var value = 0L
            repeat(n) { value = (value shl 8) or u8().toLong() }
            return value
        }
        fun text(limit: Int): String {
            val end = min(limit, data.size)
            if (i < end && peek() == 127) u8()
            val start = i
            while (i < end && data[i] != 0.toByte()) i++
            val value = data.copyOfRange(start, i).toString(Charsets.UTF_8)
            if (i < end && data[i] == 0.toByte()) i++
            return value
        }
        fun encodedString(limit: Int): String {
            if (peek() in 0..30) {
                val len = valueLength()
                val end = min(i + len, limit)
                if (peek() >= 128) u8()
                val value = text(end)
                i = end
                return value
            }
            return text(limit)
        }
        fun mediaType(limit: Int): String {
            val b = peek()
            return when {
                b >= 128 -> mediaName(u8() and 127)
                b in 32..127 -> text(limit)
                else -> ""
            }
        }
        fun charsetValue(limit: Int): Int = when {
            peek() >= 128 -> u8() and 127
            peek() in 0..31 -> longInt().toInt()
            else -> {
                text(limit)
                0
            }
        }
        fun skipValue() {
            when (val b = peek()) {
                -1 -> return
                in 128..255 -> u8()
                in 32..127 -> text(data.size)
                else -> {
                    val n = valueLength()
                    bytes(n.coerceAtMost(data.size - i))
                }
            }
        }
        fun skipParam(limit: Int) {
            when (peek()) {
                -1 -> return
                in 128..255 -> u8()
                in 32..127 -> text(limit)
                in 0..31 -> {
                    val n = valueLength()
                    val end = min(i + n, limit)
                    i = end
                }
            }
        }
        fun skipContentType() {
            when (peek()) {
                in 0..31 -> {
                    val n = valueLength()
                    i = min(i + n, data.size)
                }
                in 128..255 -> u8()
                in 32..127 -> text(data.size)
            }
        }
    }
}
