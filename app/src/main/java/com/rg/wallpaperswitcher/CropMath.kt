package com.rg.wallpaperswitcher

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The ONE crop calculation used by both the adjustment preview and the final
 * wallpaper apply, so the position set in the preview is exactly the position
 * that lands on the Home/Lock screen (WYSIWYG).
 *
 * Model: the crop window is the largest rectangle with the phone screen's
 * aspect ratio that fits inside the picture, shrunk by [CropAdjust.zoom].
 * Offsets -1..1 slide that window across the leftover picture area
 * (-1 = window at the start edge, 0 = centred, +1 = at the far edge).
 * An axis where the window already fills the picture has no travel; its
 * offset is forced to 0 instead of silently doing nothing.
 */
object CropMath {

    data class Rect(val left: Int, val top: Int, val width: Int, val height: Int)

    /** Largest screen-aspect window inside the picture, before zoom. */
    fun baseWindow(srcW: Int, srcH: Int, targetW: Int, targetH: Int): Pair<Float, Float> {
        val aspect = targetW.toFloat() / targetH
        return if (srcW.toFloat() / srcH > aspect) srcH * aspect to srcH.toFloat()
        else srcW.toFloat() to srcW / aspect
    }

    /**
     * Highest zoom that still leaves at least screen-sized pixels in the crop,
     * so zooming never forces an upscale (that is what burst the pixels).
     * Capped at 3x; at least 1x even when the picture itself is small.
     */
    fun maxZoom(srcW: Int, srcH: Int, targetW: Int, targetH: Int): Float {
        val (bw, bh) = baseWindow(srcW, srcH, targetW, targetH)
        return min(3f, min(bw / targetW, bh / targetH)).coerceAtLeast(1f)
    }

    /** Crop rectangle in source pixels for this adjustment. Always in-bounds. */
    fun rect(srcW: Int, srcH: Int, targetW: Int, targetH: Int, crop: CropAdjust): Rect {
        val c = crop.clamped()
        val (bw, bh) = baseWindow(srcW, srcH, targetW, targetH)
        val w = max(1, (bw / c.zoom).roundToInt()).coerceAtMost(srcW)
        val h = max(1, (bh / c.zoom).roundToInt()).coerceAtMost(srcH)
        val left = ((srcW - w) * (c.offsetX + 1f) / 2f).roundToInt().coerceIn(0, srcW - w)
        val top = ((srcH - h) * (c.offsetY + 1f) / 2f).roundToInt().coerceIn(0, srcH - h)
        return Rect(left, top, w, h)
    }

    /** True when the crop window can actually move along X / Y. */
    fun canMoveX(srcW: Int, srcH: Int, targetW: Int, targetH: Int, crop: CropAdjust): Boolean =
        rect(srcW, srcH, targetW, targetH, crop).width < srcW

    fun canMoveY(srcW: Int, srcH: Int, targetW: Int, targetH: Int, crop: CropAdjust): Boolean =
        rect(srcW, srcH, targetW, targetH, crop).height < srcH

    /**
     * Finger drag + pinch on the preview frame -> new adjustment.
     * Dragging the picture right moves the crop window left over the source,
     * exactly like dragging a photo inside a frame. Pinch changes zoom around
     * the current centre (offsets are normalised, so the centre stays put).
     */
    fun gesture(
        crop: CropAdjust,
        panX: Float, panY: Float,
        frameW: Float, frameH: Float,
        zoomChange: Float,
        srcW: Int, srcH: Int, targetW: Int, targetH: Int
    ): CropAdjust {
        val zoom = (crop.zoom * zoomChange).coerceIn(1f, maxZoom(srcW, srcH, targetW, targetH))
        val r = rect(srcW, srcH, targetW, targetH, crop.copy(zoom = zoom))
        var ox = crop.offsetX
        var oy = crop.offsetY
        val travelX = srcW - r.width
        val travelY = srcH - r.height
        if (travelX > 0 && frameW > 0) {
            // pan px on screen -> source px the window shifts the other way.
            val shift = -panX / frameW * r.width
            ox = (ox + 2f * shift / travelX).coerceIn(-1f, 1f)
        } else ox = 0f
        if (travelY > 0 && frameH > 0) {
            val shift = -panY / frameH * r.height
            oy = (oy + 2f * shift / travelY).coerceIn(-1f, 1f)
        } else oy = 0f
        return CropAdjust(zoom, ox, oy).clamped()
    }
}
