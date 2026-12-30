package com.rg.wallpaperswitcher

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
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
        return dir(c, m, s).listFiles().orEmpty().filter { it.isFile && it.length() > 0 }
            .sortedBy { it.lastModified() }
    }

    data class ImportResult(val added: List<File>, val failed: Int)

    /**
     * Copies picked images into private app storage and normalizes each one to a
     * plain JPEG. v2.1 validated with a 64x64 ImageDecoder crop decode, which
     * fails on transparent PNGs, animated WebP/GIF and some HEIF photos, so the
     * new wallpaper was deleted again and never appeared. Normalizing once at
     * import means every later decode/apply works on a known-good JPEG.
     */
    fun import(c: Context, m: Mode, s: WallpaperSurface, uris: List<Uri>): ImportResult {
        migrate(c)
        val added = mutableListOf<File>()
        var failed = 0
        for (uri in uris) {
            val raw = File(c.cacheDir, "import_${UUID.randomUUID()}")
            val out = File(dir(c, m, s), "${UUID.randomUUID()}.jpg")
            val ok = runCatching {
                c.contentResolver.openInputStream(uri)!!.use { i ->
                    raw.outputStream().use { i.copyTo(it) }
                }
                check(raw.length() > 0) { "empty" }
                if (!normalize(raw, out)) {
                    // Conversion failed but the file may still be a valid image:
                    // keep the original bytes if its bounds decode.
                    check(bounds(raw) != null) { "not an image" }
                    raw.copyTo(out, overwrite = true)
                }
                check(out.length() > 0) { "empty out" }
                // v2.5: NO auto upscale on import. The v2.4 2x upscale invented
                // pixels and burst the picture; the original resolution is kept
                // exactly as added (only capped at 3840px on the longest side).
            }.isSuccess
            raw.delete()
            if (ok) added += out else { out.delete(); failed++ }
        }
        CacheCleaner.clear(c)
        return ImportResult(added, failed)
    }

    private fun bounds(f: File): Pair<Int, Int>? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, o)
        return if (o.outWidth > 0 && o.outHeight > 0) o.outWidth to o.outHeight else null
    }

    /** Decode (rotation-corrected by ImageDecoder), flatten alpha, save as JPEG. */
    private fun normalize(src: File, out: File): Boolean = runCatching {
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(src)) { d, info, _ ->
            val longest = max(info.size.width, info.size.height)
            if (longest > 3840) {
                val scale = 3840f / longest
                d.setTargetSize(
                    max(1, (info.size.width * scale).toInt()),
                    max(1, (info.size.height * scale).toInt())
                )
            }
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        try {
            val flat = flatten(bmp)
            try {
                FileOutputStream(out).use { flat.compress(Bitmap.CompressFormat.JPEG, 98, it) }
            } finally { if (flat !== bmp) flat.recycle() }
        } finally { bmp.recycle() }
        out.length() > 0
    }.getOrDefault(false)

    private fun flatten(bmp: Bitmap): Bitmap {
        if (!bmp.hasAlpha()) return bmp
        val out = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        Canvas(out).apply { drawColor(Color.BLACK); drawBitmap(bmp, 0f, 0f, null) }
        return out
    }

    /**
     * Crop-first decode at exactly w x h. v2.4 scaled the WHOLE picture first
     * and cropped after (extra interpolation = soft pixels) and upscaled
     * whenever the source was smaller than the target. Now the exact crop
     * rectangle from CropMath is cut from the source first and only then
     * resized — down when the crop has screen-sized pixels or more. An
     * upscale happens only when the picture itself is smaller than the
     * screen, which no app can avoid; the adjustment screen caps zoom so a
     * big enough picture never gets there.
     */
    fun decode(f: File, w: Int, h: Int, crop: CropAdjust = CropAdjust()): Bitmap {
        val decoded = ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, info, _ ->
            // Decode enough pixels for the crop window, never more than native:
            // downsample only when the source is far bigger than the target.
            val scale = max(w.toFloat() / info.size.width, h.toFloat() / info.size.height)
            if (scale < 0.5f) {
                val s = scale * 2f
                d.setTargetSize(
                    max(w, ceil(info.size.width * s).toInt()),
                    max(h, ceil(info.size.height * s).toInt())
                )
            }
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val flat = flatten(decoded)
        if (flat !== decoded) decoded.recycle()
        val r = CropMath.rect(flat.width, flat.height, w, h, crop)
        val cropped = Bitmap.createBitmap(flat, r.left, r.top, r.width, r.height)
        if (cropped !== flat) flat.recycle()
        if (cropped.width == w && cropped.height == h) return cropped
        val out = Bitmap.createScaledBitmap(cropped, w, h, true)
        if (out !== cropped) cropped.recycle()
        return out
    }

    /** Whole picture, native aspect, longest side capped — for the adjustment preview. */
    fun decodePreview(f: File, maxLongest: Int = 1600): Bitmap {
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, info, _ ->
            val longest = max(info.size.width, info.size.height)
            if (longest > maxLongest) {
                val scale = maxLongest.toFloat() / longest
                d.setTargetSize(
                    max(1, (info.size.width * scale).toInt()),
                    max(1, (info.size.height * scale).toInt())
                )
            }
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val flat = flatten(bmp)
        if (flat !== bmp) bmp.recycle()
        return flat
    }

    private fun setOne(c: Context, wm: WallpaperManager, file: File, s: WallpaperSurface, crop: CropAdjust) {
        val dm = c.resources.displayMetrics
        // Exact screen pixels. v2.4 used desiredMinimumWidth/Height (often
        // double the screen width for scrolling) with no crop hint, so Samsung
        // re-cropped the bitmap itself and the set position shifted.
        val w = min(dm.widthPixels, dm.heightPixels)
        val h = max(dm.widthPixels, dm.heightPixels)
        val bmp = decode(file, w, h, crop)
        try {
            // Samsung One UI can keep serving the cached wallpaper bitmap;
            // forget it and allow backup so the new picture actually sticks.
            runCatching { wm.forgetLoadedWallpaper() }
            val hint = Rect(0, 0, w, h)
            var id = wm.setBitmap(bmp, hint, true, s.flag)
            if (id == 0) {
                CacheCleaner.clear(c)
                runCatching { wm.forgetLoadedWallpaper() }
                id = wm.setBitmap(bmp, hint, true, s.flag)
            }
            check(id != 0) { "${s.title} wallpaper set nahi hua" }
        } finally { bmp.recycle() }
    }

    /** Applies the mode's own Home picture to Home and its own Lock picture to Lock. */
    fun apply(c: Context, home: File, lock: File, homeCrop: CropAdjust = CropAdjust(), lockCrop: CropAdjust = CropAdjust()) {
        val wm = WallpaperManager.getInstance(c)
        check(wm.isWallpaperSupported && wm.isSetWallpaperAllowed) { "Phone ne wallpaper change block kiya hai" }
        setOne(c, wm, home, WallpaperSurface.HOME, homeCrop)
        // Lock last, so a Home set can never overwrite the separate Lock picture.
        setOne(c, wm, lock, WallpaperSurface.LOCK, lockCrop)
        CacheCleaner.clear(c)
    }
}
