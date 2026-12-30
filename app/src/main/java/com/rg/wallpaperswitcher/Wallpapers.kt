package com.rg.wallpaperswitcher

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

enum class Mode(val title: String) { FAMILY("Family"), PRIVATE("Private") }
enum class Target(val title: String, val flags: Int) {
    HOME("Home", WallpaperManager.FLAG_SYSTEM),
    LOCK("Lock", WallpaperManager.FLAG_LOCK),
    BOTH("Both", WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
}

object Wallpapers {
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private fun prefs(c: Context) = c.getSharedPreferences("rg", Context.MODE_PRIVATE)
    fun mode(c: Context) = Mode.valueOf(prefs(c).getString("mode", "FAMILY")!!)
    fun target(c: Context) = Target.valueOf(prefs(c).getString("target", "BOTH")!!)
    fun setTarget(c: Context, t: Target) = prefs(c).edit().putString("target", t.name).apply()

    private fun dir(c: Context, m: Mode) = File(c.filesDir, m.name).apply { mkdirs() }
    fun list(c: Context, m: Mode) = dir(c, m).listFiles().orEmpty().sortedBy { it.lastModified() }
    fun selected(c: Context, m: Mode): File? {
        val all = list(c, m)
        return all.find { it.name == prefs(c).getString("sel_${m.name}", null) } ?: all.firstOrNull()
    }
    fun select(c: Context, m: Mode, f: File) = prefs(c).edit().putString("sel_${m.name}", f.name).apply()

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

    /** Applies the selected wallpaper of a mode off the main thread. error == null means success. */
    fun switch(context: Context, m: Mode, done: (error: String?) -> Unit) {
        val c = context.applicationContext
        io.execute {
            val error = try {
                val wm = WallpaperManager.getInstance(c)
                check(wm.isWallpaperSupported && wm.isSetWallpaperAllowed) { "Phone ne wallpaper change block kiya hai" }
                val file = checkNotNull(selected(c, m)) { "${m.title} mein pehle wallpaper add karo" }
                val dm = c.resources.displayMetrics
                val bmp = decode(file, min(dm.widthPixels, dm.heightPixels), max(dm.widthPixels, dm.heightPixels))
                try {
                    check(wm.setBitmap(bmp, null, false, target(c).flags) != 0) { "Wallpaper set nahi hua" }
                } finally { bmp.recycle() }
                prefs(c).edit().putString("mode", m.name).apply()
                null
            } catch (e: Exception) {
                e.message ?: "Image load nahi hui"
            } catch (e: OutOfMemoryError) {
                "Image bohat bari hai"
            }
            main.post { done(error) }
        }
    }
}
