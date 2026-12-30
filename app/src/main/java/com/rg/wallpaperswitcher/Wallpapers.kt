package com.rg.wallpaperswitcher

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import java.io.File
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

enum class Mode(val title: String) { FAMILY("Family"), PRIVATE("Private"), PROFESSIONAL("Professional") }

/** Home screen and Lock screen each keep their own wallpaper, per mode. */
enum class WallpaperSurface(val title: String, val flag: Int) {
    HOME("Home", WallpaperManager.FLAG_SYSTEM),
    LOCK("Lock", WallpaperManager.FLAG_LOCK)
}

object Wallpapers {
    private fun dir(c: Context, m: Mode, s: WallpaperSurface) =
        File(c.filesDir, "${m.name}_${s.name}").apply { mkdirs() }

    /**
     * v2.0 kept one collection per mode (filesDir/<MODE>) applied to both screens.
     * Copy it once into both the Home and Lock collections so nothing is lost and
     * the two screens start equal, then can be changed independently.
     * Marker-guarded: deleting every Home picture later never re-copies the old set.
     */
    @Synchronized
    fun migrate(c: Context) {
        val marker = File(c.filesDir, ".migrated_v21")
        if (marker.exists()) return
        for (m in Mode.entries) {
            val legacy = File(c.filesDir, m.name)
            val files = legacy.listFiles().orEmpty().filter { it.isFile }
            for (s in WallpaperSurface.entries) {
                val target = dir(c, m, s)
                if (target.listFiles().orEmpty().isEmpty()) {
                    files.forEach { f -> runCatching { f.copyTo(File(target, f.name), overwrite = false) } }
                }
            }
        }
        runCatching { marker.createNewFile() }
    }

    fun list(c: Context, m: Mode, s: WallpaperSurface): List<File> {
        migrate(c)
        return dir(c, m, s).listFiles().orEmpty().filter { it.isFile }.sortedBy { it.lastModified() }
    }

    /** Copies picked images into private app storage. Returns the number that failed. */
    fun import(c: Context, m: Mode, s: WallpaperSurface, uris: List<Uri>): Int {
        migrate(c)
        return uris.count { uri ->
            val file = File(dir(c, m, s), UUID.randomUUID().toString())
            runCatching {
                c.contentResolver.openInputStream(uri)!!.use { i -> file.outputStream().use { i.copyTo(it) } }
                decode(file, 64, 64).recycle()
            }.onFailure { file.delete() }.isFailure
        }
    }

    /** Downsampled, rotation-corrected, center-cropped bitmap: keeps RAM low. */
    fun decode(f: File, w: Int, h: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, info, _ ->
            val scale = max(w.toFloat() / info.size.width, h.toFloat() / info.size.height)
            val tw = max(w, ceil(info.size.width * scale).toInt())
            val th = max(h, ceil(info.size.height * scale).toInt())
            d.setTargetSize(tw, th)
            val x = (tw - w) / 2
            val y = (th - h) / 2
            d.crop = Rect(x, y, x + w, y + h)
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }

    private fun setOne(c: Context, wm: WallpaperManager, file: File, s: WallpaperSurface) {
        val dm = c.resources.displayMetrics
        val bmp = decode(file, min(dm.widthPixels, dm.heightPixels), max(dm.widthPixels, dm.heightPixels))
        try {
            check(wm.setBitmap(bmp, null, false, s.flag) != 0) { "${s.title} wallpaper set nahi hua" }
        } finally { bmp.recycle() }
    }

    /** Applies the mode's own Home picture to Home and its own Lock picture to Lock. */
    fun apply(c: Context, home: File, lock: File) {
        val wm = WallpaperManager.getInstance(c)
        check(wm.isWallpaperSupported && wm.isSetWallpaperAllowed) { "Phone ne wallpaper change block kiya hai" }
        setOne(c, wm, home, WallpaperSurface.HOME)
        setOne(c, wm, lock, WallpaperSurface.LOCK)
    }
}
