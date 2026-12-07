package com.oni3xe.cybrsms.data

object Conversations {
    const val SNIPPET_MAX = 140

    fun group(messages: List<SmsMessage>): List<Conversation> {
        if (messages.isEmpty()) return emptyList()
        return messages
            .groupBy { it.threadId }
            .map { (threadId, rows) ->
                val newest = rows.maxWith(compareBy<SmsMessage> { it.date }.thenBy { it.id })
                Conversation(
                    threadId = threadId,
                    address = newest.address,
                    snippet = preview(newest),
                    date = newest.date,
                    unreadCount = rows.count { it.isIncoming() && !it.read },
                    messageCount = rows.size,
                )
            }
            .sortedWith(compareByDescending<Conversation> { it.date }.thenByDescending { it.threadId })
    }

    fun sortThread(messages: List<SmsMessage>): List<SmsMessage> =
        messages.sortedWith(compareBy<SmsMessage> { it.date }.thenBy { it.kind.ordinal }.thenBy { it.id })

    fun filter(
        conversations: List<Conversation>,
        query: String,
        displayNames: Map<String, String> = emptyMap(),
    ): List<Conversation> {
        val needle = fold(query)
        if (needle.isEmpty()) return conversations
        val digitNeedle = needle.filter { it.isDigit() }
        return conversations.filter { row ->
            val name = displayLabel(row.address, displayNames)
            fold(row.address).contains(needle) ||
                fold(name).contains(needle) ||
                fold(row.snippet).contains(needle) ||
                (digitNeedle.length >= 3 && PhoneNumbers.lastDigits(row.address).contains(digitNeedle))
        }
    }

    fun displayLabel(address: String, displayNames: Map<String, String>): String {
        if (address.isBlank()) return "UNKNOWN"
        val exact = displayNames[address]
        if (!exact.isNullOrBlank()) return exact
        val normalized = PhoneNumbers.normalize(address)
        val byNorm = displayNames[normalized]
        if (!byNorm.isNullOrBlank()) return byNorm
        val match = displayNames.entries.firstOrNull { PhoneNumbers.sameAddress(it.key, address) }?.value
        return if (!match.isNullOrBlank()) match else address
    }

    /** Text snippet, or IMAGE when the newest row is an image with no caption. */
    fun preview(message: SmsMessage): String {
        val text = snippet(message.body)
        if (text.isNotEmpty()) return text
        return if (message.hasImage()) "IMAGE" else ""
    }

    fun snippet(body: String): String {
        val collapsed = body.trim().replace(WHITESPACE, " ")
        if (collapsed.length <= SNIPPET_MAX) return collapsed
        return collapsed.take(SNIPPET_MAX)
    }

    internal fun fold(value: String): String = value.trim().replace(WHITESPACE, " ").lowercase()

    private val WHITESPACE = Regex("\\s+")
}
