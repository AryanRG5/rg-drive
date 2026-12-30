package com.rg.wallpaperswitcher

import android.content.Context
import java.io.File

/** Crop adjustment for one picture: zoom 1..3, offsets -1..1 (0 = centre). */
data class CropAdjust(val zoom: Float = 1f, val offsetX: Float = 0f, val offsetY: Float = 0f) {
    fun clamped() = CropAdjust(
        zoom.coerceIn(1f, 3f),
        offsetX.coerceIn(-1f, 1f),
        offsetY.coerceIn(-1f, 1f)
    )
}

/** Saves the crop adjustment per mode + surface + picture, so it survives switches. */
object CropStore {
    private const val PREFS = "rg_crop"

    private fun prefs(c: Context) =
        c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(m: Mode, s: WallpaperSurface, f: File) = "${m.name}_${s.name}_${f.name}"

    fun get(c: Context, m: Mode, s: WallpaperSurface, f: File): CropAdjust {
        val raw = prefs(c).getString(key(m, s, f), null) ?: return CropAdjust()
        val parts = raw.split(",").mapNotNull { it.toFloatOrNull() }
        return if (parts.size == 3) CropAdjust(parts[0], parts[1], parts[2]).clamped() else CropAdjust()
    }

    fun save(c: Context, m: Mode, s: WallpaperSurface, f: File, crop: CropAdjust) {
        val v = crop.clamped()
        prefs(c).edit().putString(key(m, s, f), "${v.zoom},${v.offsetX},${v.offsetY}").apply()
    }

    fun reset(c: Context, m: Mode, s: WallpaperSurface, f: File) {
        prefs(c).edit().remove(key(m, s, f)).apply()
    }
}
