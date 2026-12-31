package com.drdisagree.teledrive.domain.repository

import kotlinx.coroutines.flow.Flow

interface CacheRepository {

    fun observeStats(): Flow<CacheStats>

    suspend fun refreshStats()

    suspend fun clearThumbnails()

    suspend fun clearLinkThumbnails()

    suspend fun clearTemp()

    suspend fun clearAll()

    suspend fun enforceLimit(maxBytes: Long)

    /**
     * H Drive auto cache clear: temp cache and old staging leftovers are
     * cleared automatically and the cache limit is enforced. User files,
     * backup data and in-use staging are never touched.
     */
    suspend fun autoClear(maxBytes: Long) = enforceLimit(maxBytes)
}
