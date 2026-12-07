package com.oni3xe.cybrsms.data

import java.io.File

/** The last inbox list this app showed: rows plus the contact names that were resolved for them. */
data class CachedInbox(
    val conversations: List<Conversation>,
    val names: Map<String, String>,
)

/**
 * Plain text, one record per line, tab-separated, with `\`, tab, CR and LF escaped.
 * Anything that does not parse is treated as no cache at all, never as partial data.
 */
object ConversationCacheCodec {
    const val HEADER = "oni-sms-inbox-cache-1"

    fun encode(inbox: CachedInbox): String {
        val out = StringBuilder(HEADER).append('\n')
        for (row in inbox.conversations) {
            out.append("C\t").append(row.threadId)
                .append('\t').append(escape(row.address))
                .append('\t').append(escape(row.snippet))
                .append('\t').append(row.date)
                .append('\t').append(row.unreadCount)
                .append('\t').append(row.messageCount)
                .append('\n')
        }
        for ((key, name) in inbox.names) {
            out.append("N\t").append(escape(key)).append('\t').append(escape(name)).append('\n')
        }
        return out.toString()
    }

    fun decode(text: String): CachedInbox? {
        val lines = text.split('\n')
        if (lines.firstOrNull() != HEADER) return null
        val rows = ArrayList<Conversation>()
        val names = LinkedHashMap<String, String>()
        for (line in lines.drop(1)) {
            if (line.isEmpty()) continue
            val f = line.split('\t')
            when (f[0]) {
                "C" -> {
                    if (f.size != 7) return null
                    rows += Conversation(
                        threadId = f[1].toLongOrNull() ?: return null,
                        address = unescape(f[2]) ?: return null,
                        snippet = unescape(f[3]) ?: return null,
                        date = f[4].toLongOrNull() ?: return null,
                        unreadCount = f[5].toIntOrNull() ?: return null,
                        messageCount = f[6].toIntOrNull() ?: return null,
                    )
                }
                "N" -> {
                    if (f.size != 3) return null
                    names[unescape(f[1]) ?: return null] = unescape(f[2]) ?: return null
                }
                else -> return null
            }
        }
        return CachedInbox(rows, names)
    }

    internal fun escape(value: String): String {
        if (value.none { it == '\\' || it == '\t' || it == '\n' || it == '\r' }) return value
        val out = StringBuilder(value.length + 8)
        for (c in value) {
            when (c) {
                '\\' -> out.append("\\\\")
                '\t' -> out.append("\\t")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                else -> out.append(c)
            }
        }
        return out.toString()
    }

    internal fun unescape(value: String): String? {
        if (!value.contains('\\')) return value
        val out = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c != '\\') {
                out.append(c)
                i++
                continue
            }
            if (i + 1 >= value.length) return null
            when (value[i + 1]) {
                '\\' -> out.append('\\')
                't' -> out.append('\t')
                'n' -> out.append('\n')
                'r' -> out.append('\r')
                else -> return null
            }
            i += 2
        }
        return out.toString()
    }
}

/**
 * On-disk copy of the last inbox list, so the next launch can draw it before the provider
 * answers. Lives in app-private no-backup storage. Writes go to a temp file and are renamed.
 */
class ConversationCache(private val file: File) {
    private var lastWritten: String? = null

    fun load(): CachedInbox? {
        val text = runCatching { file.readText() }.getOrNull() ?: return null
        return ConversationCacheCodec.decode(text)
    }

    fun save(inbox: CachedInbox) {
        val text = ConversationCacheCodec.encode(inbox)
        if (text == lastWritten) return
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) {
                file.delete()
                if (!tmp.renameTo(file)) tmp.delete()
            }
            lastWritten = text
        }
    }

    fun clear() {
        lastWritten = null
        runCatching { file.delete() }
    }
}
