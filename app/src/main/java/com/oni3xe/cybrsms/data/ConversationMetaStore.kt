package com.oni3xe.cybrsms.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

/** App-private DataStore of pin and archive flags. The on-disk value is [MetaCodec]. */
class ConversationMetaStore(private val data: DataStore<Preferences>) {
    suspend fun snapshot(): Map<Long, ConversationMeta> =
        data.data.map { prefs -> MetaCodec.decode(prefs[META].orEmpty()) }.first()

    suspend fun setPinned(id: Long, pinned: Boolean) = update(id) { it.copy(pinned = pinned) }

    suspend fun setArchived(id: Long, archived: Boolean, at: Long) = update(id) {
        if (archived) it.copy(archived = true, archivedAt = at) else it.copy(archived = false, archivedAt = 0L)
    }

    suspend fun unarchive(id: Long) = update(id) { InboxRules.onIncoming(it) }

    suspend fun remove(id: Long) {
        data.edit { prefs ->
            val map = MetaCodec.decode(prefs[META].orEmpty()).toMutableMap()
            map.remove(id)
            prefs[META] = MetaCodec.encode(map)
        }
    }

    suspend fun contactsDismissed(): Boolean = data.data.first()[CONTACTS_DISMISSED] == true

    suspend fun dismissContacts() {
        data.edit { it[CONTACTS_DISMISSED] = true }
    }

    fun unarchiveBlocking(id: Long) {
        runBlocking { unarchive(id) }
    }

    private suspend fun update(id: Long, block: (ConversationMeta) -> ConversationMeta) {
        if (id <= 0L) return
        data.edit { prefs ->
            val map = MetaCodec.decode(prefs[META].orEmpty()).toMutableMap()
            val next = block(map[id] ?: ConversationMeta())
            if (!next.pinned && !next.archived) map.remove(id) else map[id] = next
            prefs[META] = MetaCodec.encode(map)
        }
    }

    private companion object {
        val META = stringPreferencesKey("meta")
        val CONTACTS_DISMISSED = booleanPreferencesKey("contacts_dismissed")
    }
}

object MetaCodec {
    fun encode(map: Map<Long, ConversationMeta>): String =
        map.entries.joinToString("\n") { (id, meta) ->
            "$id,${if (meta.pinned) 1 else 0},${if (meta.archived) 1 else 0},${meta.archivedAt}"
        }

    fun decode(text: String): Map<Long, ConversationMeta> {
        if (text.isBlank()) return emptyMap()
        val out = LinkedHashMap<Long, ConversationMeta>()
        for (line in text.split('\n')) {
            if (line.isBlank()) continue
            val parts = line.split(',')
            if (parts.size < 4) continue
            val id = parts[0].toLongOrNull() ?: continue
            out[id] = ConversationMeta(
                pinned = parts[1] == "1",
                archived = parts[2] == "1",
                archivedAt = parts[3].toLongOrNull() ?: 0L,
            )
        }
        return out
    }
}

object ConversationMetas {
    private val lock = Any()
    @Volatile private var cached: ConversationMetaStore? = null

    fun get(context: Context): ConversationMetaStore {
        cached?.let { return it }
        return synchronized(lock) {
            cached ?: ConversationMetaStore(
                PreferenceDataStoreFactory.create(
                    scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
                ) {
                    File(context.applicationContext.filesDir, "conversation-meta.preferences_pb")
                },
            ).also { cached = it }
        }
    }
}
