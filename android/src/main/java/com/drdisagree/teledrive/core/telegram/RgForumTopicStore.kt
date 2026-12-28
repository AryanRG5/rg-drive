package com.drdisagree.teledrive.core.telegram

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.first

/**
 * Persisted cache of verified forum topic IDs, kept in the app's existing
 * DataStore preferences file.
 *
 * The group/chat ID itself is already persisted by the existing mechanisms
 * (`storage_chat_id` preference + `storage_channels` Room entity), so no Room
 * schema change or destructive migration is needed for topic IDs. Entries are
 * `chatId|topicName|topicId`; only the six [RgFileRouting.TOPICS] names are
 * stored. The live Telegram topic list remains authoritative: this cache is
 * rewritten after every successful live verification and is only used as a
 * read fallback (for example when mapping synced messages to topic names).
 */
class RgForumTopicStore(
    private val dataStore: DataStore<Preferences>
) {
    suspend fun load(chatId: Long): Map<String, Long> {
        val entries = dataStore.data.first()[KEY].orEmpty()
        return decode(entries, chatId)
    }

    suspend fun save(chatId: Long, topicIds: Map<String, Long>) {
        val verified = topicIds.filterKeys { it in RgFileRouting.TOPICS }
        if (verified.isEmpty()) return
        dataStore.edit { preferences ->
            val others = preferences[KEY].orEmpty()
                .filterNot { entry -> entry.substringBefore('|').toLongOrNull() == chatId }
            preferences[KEY] = (others + encode(chatId, verified)).toSet()
        }
    }

    suspend fun forget(chatId: Long) {
        dataStore.edit { preferences ->
            val remaining = preferences[KEY].orEmpty()
                .filterNot { entry -> entry.substringBefore('|').toLongOrNull() == chatId }
            if (remaining.isEmpty()) {
                preferences.remove(KEY)
            } else {
                preferences[KEY] = remaining.toSet()
            }
        }
    }

    internal companion object {
        val KEY = stringSetPreferencesKey("rg_forum_topic_ids_v1")

        fun encode(chatId: Long, topicIds: Map<String, Long>): Set<String> =
            topicIds.entries
                .filter { (name, id) -> name in RgFileRouting.TOPICS && id != 0L }
                .map { (name, id) -> "$chatId|$name|$id" }
                .toSet()

        fun decode(entries: Set<String>, chatId: Long): Map<String, Long> =
            entries.mapNotNull { entry ->
                val parts = entry.split('|')
                if (parts.size != 3) return@mapNotNull null
                if (parts[0].toLongOrNull() != chatId) return@mapNotNull null
                val name = parts[1].takeIf { it in RgFileRouting.TOPICS }
                    ?: return@mapNotNull null
                val id = parts[2].toLongOrNull()?.takeIf { it != 0L }
                    ?: return@mapNotNull null
                name to id
            }.toMap()
    }
}
