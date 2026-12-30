package com.rg.wallpaperswitcher

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * HD Enhance: converts a wallpaper picture to Full High Resolution.
 * 1) Upscale 2x (longest side capped at 3840px) with smooth filtering, in steps.
 * 2) Colour/contrast enhance so the picture looks clear, not washed out.
 * 3) Unsharp-mask sharpening so edges/detail come back after upscaling.
 * Saved back over the same file as JPEG quality 97. On-device only, no upload.
 * Honest limit: this is classic image enhancement, not AI super-resolution —
 * it makes small/soft pictures much clearer at wallpaper size, it cannot
 * invent detail that was never in the original photo.
 */
object HdEnhancer {
    private const val MAX_LONGEST = 3840
    private const val MIN_TARGET_LONGEST = 2560

    data class Result(val oldWidth: Int, val oldHeight: Int, val newWidth: Int, val newHeight: Int)

    fun resolution(f: File): Pair<Int, Int>? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, o)
        return if (o.outWidth > 0 && o.outHeight > 0) o.outWidth to o.outHeight else null
    }

    /** Target size after enhance: 2x, at least ~2560px longest side, max 3840px. */
    fun targetSize(w: Int, h: Int): Pair<Int, Int> {
        val longest = max(w, h)
        val target = min(MAX_LONGEST, max(longest * 2, MIN_TARGET_LONGEST))
        if (target <= longest) return w to h
        val scale = target.toFloat() / longest
        return max(1, (w * scale).roundToInt()) to max(1, (h * scale).roundToInt())
    }

    fun enhance(f: File): Result? = runCatching {
        val (oldW, oldH) = resolution(f) ?: return null
        val (tw, th) = targetSize(oldW, oldH)
        var bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, _, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        // Flatten alpha on black (wallpapers have no transparency).
        if (bmp.hasAlpha()) {
            val flat = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
            Canvas(flat).apply { drawColor(android.graphics.Color.BLACK); drawBitmap(bmp, 0f, 0f, null) }
            bmp.recycle(); bmp = flat
        }
        // Stepwise upscale (max 1.5x per step) = smoother than one big jump.
        while (bmp.width < tw || bmp.height < th) {
            val nw = min(tw, max(bmp.width + 1, (bmp.width * 1.5f).roundToInt()))
            val nh = min(th, max(bmp.height + 1, (bmp.height * 1.5f).roundToInt()))
            val scaled = Bitmap.createScaledBitmap(bmp, nw, nh, true)
            if (scaled !== bmp) bmp.recycle()
            bmp = scaled
        }
        bmp = colourEnhance(bmp)
        bmp = sharpen(bmp, amount = 0.85f)
        val tmp = File(f.parentFile, f.name + ".hd.tmp")
        try {
            FileOutputStream(tmp).use { bmp.compress(Bitmap.CompressFormat.JPEG, 97, it) }
            check(tmp.length() > 0) { "empty" }
            check(tmp.renameTo(f) || (f.delete() && tmp.renameTo(f))) { "replace failed" }
        } finally {
            bmp.recycle()
            tmp.delete()
        }
        Result(oldW, oldH, tw, th)
    }.getOrNull()

    /** Slight saturation + contrast + brightness so the HD picture looks clear. */
    private fun colourEnhance(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val sat = ColorMatrix().apply { setSaturation(1.14f) }
        val contrast = 1.07f
        val t = (-0.5f * contrast + 0.5f + 0.012f) * 255f
        val con = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, t,
                0f, contrast, 0f, 0f, t,
                0f, 0f, contrast, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )
        )
        con.postConcat(sat)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(con)
        }
        Canvas(out).drawBitmap(src, 0f, 0f, paint)
        src.recycle()
        return out
    }

    /** Unsharp mask: out = original + amount * (original - blurred). */
    private fun sharpen(src: Bitmap, amount: Float): Bitmap {
        val w = src.width; val h = src.height
        val small = Bitmap.createScaledBitmap(src, max(1, w / 4), max(1, h / 4), true)
        val blur = Bitmap.createScaledBitmap(small, w, h, true)
        small.recycle()
        val orig = IntArray(w * h); src.getPixels(orig, 0, w, 0, 0, w, h)
        val blurred = IntArray(w * h); blur.getPixels(blurred, 0, w, 0, 0, w, h)
        blur.recycle()
        for (i in orig.indices) {
            val o = orig[i]; val b = blurred[i]
            val r = chan((o shr 16) and 0xFF, (b shr 16) and 0xFF, amount)
            val g = chan((o shr 8) and 0xFF, (b shr 8) and 0xFF, amount)
            val bl = chan(o and 0xFF, b and 0xFF, amount)
            orig[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(orig, 0, w, 0, 0, w, h)
        src.recycle()
        return out
    }

    private fun chan(o: Int, b: Int, amount: Float): Int =
        (o + amount * (o - b)).roundToInt().coerceIn(0, 255)
}
