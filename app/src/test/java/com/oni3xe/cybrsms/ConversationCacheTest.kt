package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.data.CachedInbox
import com.oni3xe.cybrsms.data.Conversation
import com.oni3xe.cybrsms.data.ConversationCache
import com.oni3xe.cybrsms.data.ConversationCacheCodec
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ConversationCacheTest {
    @get:Rule val tmp = TemporaryFolder()

    private val sample = CachedInbox(
        listOf(
            Conversation(7L, "+15145550100", "see you at 5", 1_700_000_000_000L, 2, 14),
            Conversation(9L, "Bank", "tab\there\nnew line \\ slash\r", 1_600_000_000_000L, 0, 1),
            Conversation(11L, "", "", 0L, 0, 0),
        ),
        linkedMapOf("+15145550100" to "Alex", "5145550100" to "Alex", "Bank" to "A\tB"),
    )

    @Test fun roundTripKeepsEveryField() {
        val decoded = ConversationCacheCodec.decode(ConversationCacheCodec.encode(sample))
        assertEquals(sample, decoded)
    }

    @Test fun emptyInboxRoundTrips() {
        val empty = CachedInbox(emptyList(), emptyMap())
        assertEquals(empty, ConversationCacheCodec.decode(ConversationCacheCodec.encode(empty)))
    }

    @Test fun wrongHeaderOrBadRowIsNoCache() {
        assertNull(ConversationCacheCodec.decode(""))
        assertNull(ConversationCacheCodec.decode("other\nC\t1\ta\tb\t1\t1\t1\n"))
        val good = ConversationCacheCodec.encode(sample)
        assertNull(ConversationCacheCodec.decode(good + "C\tnope\n"))
        assertNull(ConversationCacheCodec.decode(good + "X\t1\n"))
        assertNull(ConversationCacheCodec.decode(good.replace("\t7\t", "\tseven\t")))
        assertNull(ConversationCacheCodec.decode(ConversationCacheCodec.HEADER + "\nN\tk\tbad\\q\n"))
    }

    @Test fun encodedTextHasNoStrayTabsOrNewlinesInsideFields() {
        val lines = ConversationCacheCodec.encode(sample).trimEnd('\n').split('\n')
        assertEquals(1 + 3 + 3, lines.size)
        assertTrue(lines.drop(1).filter { it.startsWith("C") }.all { it.split('\t').size == 7 })
    }

    @Test fun fileSaveLoadClear() {
        val file = File(tmp.root, "inbox.txt")
        val cache = ConversationCache(file)
        assertNull(cache.load())
        cache.save(sample)
        assertEquals(sample, ConversationCache(file).load())
        assertFalse(File(tmp.root, "inbox.txt.tmp").exists())
        val next = sample.copy(conversations = sample.conversations.take(1))
        cache.save(next)
        assertEquals(next, cache.load())
        cache.clear()
        assertFalse(file.exists())
        assertNull(cache.load())
    }

    @Test fun corruptFileIsIgnored() {
        val file = File(tmp.root, "inbox.txt")
        file.writeText("garbage")
        assertNull(ConversationCache(file).load())
    }
}
