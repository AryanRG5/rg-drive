package com.rg.wallpaperswitcher

import android.content.Context
import java.io.File

/**
 * Auto cache clear. Deletes only cache locations (cacheDir, code cache,
 * external cache) — saved wallpapers live in filesDir and are never touched.
 * Runs on app start, after importing pictures and after applying a wallpaper,
 * so stale thumbnails/import leftovers never pile up or get served again.
 */
object CacheCleaner {
    fun clear(c: Context) {
        val app = c.applicationContext
        listOfNotNull(app.cacheDir, app.codeCacheDir, app.externalCacheDir)
            .forEach { runCatching { deleteChildren(it) } }
    }

    private fun deleteChildren(dir: File) {
        dir.listFiles().orEmpty().forEach { child ->
            runCatching { if (child.isDirectory) child.deleteRecursively() else child.delete() }
        }
    }
}
