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
enum class Target(val title: String, val flags: Int) {
    HOME("Home", WallpaperManager.FLAG_SYSTEM),
    LOCK("Lock", WallpaperManager.FLAG_LOCK),
    BOTH("Both", WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
}

object Wallpapers {
    private fun dir(c: Context, m: Mode) = File(c.filesDir, m.name).apply { mkdirs() }
    fun list(c: Context, m: Mode) = dir(c, m).listFiles().orEmpty().sortedBy { it.lastModified() }
    /** Copies picked images into private app storage. Returns the number that failed. */
    fun import(c: Context, m: Mode, uris: List<Uri>): Int = uris.count { uri ->
        val file = File(dir(c, m), UUID.randomUUID().toString())
        runCatching {
            c.contentResolver.openInputStream(uri)!!.use { i -> file.outputStream().use { i.copyTo(it) } }
            decode(file, 64, 64).recycle()
        }.onFailure { file.delete() }.isFailure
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

    fun apply(c: Context, file: File, flags: Int) {
        val wm = WallpaperManager.getInstance(c)
        check(wm.isWallpaperSupported && wm.isSetWallpaperAllowed) { "Phone ne wallpaper change block kiya hai" }
        val dm = c.resources.displayMetrics
        val bmp = decode(file, min(dm.widthPixels, dm.heightPixels), max(dm.widthPixels, dm.heightPixels))
        try {
            check(wm.setBitmap(bmp, null, false, flags) != 0) { "Wallpaper set nahi hua" }
        } finally { bmp.recycle() }
    }
}
