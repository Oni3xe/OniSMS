package com.oni3xe.cybrsms

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.oni3xe.cybrsms.data.ConversationMeta
import com.oni3xe.cybrsms.data.ConversationMetaStore
import com.oni3xe.cybrsms.data.InboxRules
import com.oni3xe.cybrsms.data.MetaCodec
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationMetaStoreTest {
    @Test
    fun codecRoundTrip() {
        val original = mapOf(
            7L to ConversationMeta(pinned = true, archived = false),
            9L to ConversationMeta(pinned = false, archived = true, archivedAt = 42L),
        )
        assertEquals(original, MetaCodec.decode(MetaCodec.encode(original)))
        assertTrue(MetaCodec.decode("").isEmpty())
        assertTrue(MetaCodec.decode("nope").isEmpty())
    }

    @Test
    fun pinPersistsAcrossStoreRestart() = runBlocking {
        val dir = File.createTempFile("meta", "dir")
        dir.delete()
        dir.mkdirs()
        val file = File(dir, "conversation-meta.preferences_pb")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val first = ConversationMetaStore(PreferenceDataStoreFactory.create(scope = scope) { file })
        first.setPinned(42L, true)
        first.setArchived(42L, true, 100L)
        val copy = File(dir, "copy.preferences_pb")
        file.copyTo(copy, overwrite = true)
        val second = ConversationMetaStore(PreferenceDataStoreFactory.create(scope = scope) { copy })
        val loaded = second.snapshot()[42L]
        assertEquals(true, loaded?.pinned)
        assertEquals(true, loaded?.archived)
        assertEquals(100L, loaded?.archivedAt)
        second.unarchive(42L)
        val after = second.snapshot()[42L]
        assertEquals(true, after?.pinned)
        assertEquals(false, after?.archived)
        assertEquals(InboxRules.onIncoming(loaded!!), after)
        assertFalse(file.readBytes().isEmpty())
    }
}
