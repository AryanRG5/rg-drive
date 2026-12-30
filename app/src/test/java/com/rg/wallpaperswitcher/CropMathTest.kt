package com.rg.wallpaperswitcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Crop math logic tests: position set in preview must equal applied crop. */
class CropMathTest {
    // Galaxy A16 class screen.
    private val tw = 1080
    private val th = 2340

    @Test fun centreCropOfWidePicture() {
        val r = CropMath.rect(4000, 3000, tw, th, CropAdjust())
        assertEquals(3000, r.height)
        assertTrue(kotlin.math.abs((3000f * tw / th).toInt() - r.width) <= 2)
        assertTrue(kotlin.math.abs((4000 - r.width) / 2 - r.left) <= 1)
        assertEquals(0, r.top)
    }

    @Test fun offsetsReachBothEdgesAndStayInBounds() {
        val left = CropMath.rect(4000, 3000, tw, th, CropAdjust(1f, -1f, 0f))
        val right = CropMath.rect(4000, 3000, tw, th, CropAdjust(1f, 1f, 0f))
        assertEquals(0, left.left)
        assertEquals(4000 - right.width, right.left)
        val zoomed = CropMath.rect(4000, 3000, tw, th, CropAdjust(3f, 1f, 1f))
        assertTrue(zoomed.left + zoomed.width <= 4000)
        assertTrue(zoomed.top + zoomed.height <= 3000)
    }

    @Test fun maxZoomNeverForcesUpscale() {
        // 2160x4680 source = exactly 2x screen, so max zoom is 2, not 3.
        assertEquals(2f, CropMath.maxZoom(2160, 4680, tw, th), 0.01f)
        // Screen-sized source: no zoom headroom at all.
        assertEquals(1f, CropMath.maxZoom(tw, th, tw, th), 0.01f)
        // Small source: still 1, never below.
        assertEquals(1f, CropMath.maxZoom(720, 1280, tw, th), 0.01f)
        val z = CropMath.maxZoom(4000, 3000, tw, th)
        val r = CropMath.rect(4000, 3000, tw, th, CropAdjust(z, 0f, 0f))
        assertTrue("crop ${r.width}x${r.height} below screen", r.width >= tw - 2 && r.height >= th - 2)
    }

    @Test fun dragRightMovesWindowLeft() {
        val start = CropAdjust(1f, 0f, 0f)
        val dragged = CropMath.gesture(start, panX = 100f, panY = 0f, frameW = 500f, frameH = 1083f,
            zoomChange = 1f, srcW = 4000, srcH = 3000, targetW = tw, targetH = th)
        assertTrue(dragged.offsetX < 0f)
        val r0 = CropMath.rect(4000, 3000, tw, th, start)
        val r1 = CropMath.rect(4000, 3000, tw, th, dragged)
        assertTrue(r1.left < r0.left)
    }

    @Test fun dragFullFrameWidthMovesByOneWindow() {
        val start = CropAdjust(1f, -1f, 0f) // window at left edge
        val dragged = CropMath.gesture(start, panX = -500f, panY = 0f, frameW = 500f, frameH = 1083f,
            zoomChange = 1f, srcW = 4000, srcH = 3000, targetW = tw, targetH = th)
        val r0 = CropMath.rect(4000, 3000, tw, th, start)
        val r1 = CropMath.rect(4000, 3000, tw, th, dragged)
        assertTrue(kotlin.math.abs(r0.width - (r1.left - r0.left)) <= 2)
    }

    @Test fun pinchZoomClampedToMaxZoom() {
        val pinched = CropMath.gesture(CropAdjust(), 0f, 0f, 500f, 1083f,
            zoomChange = 10f, srcW = 2160, srcH = 4680, targetW = tw, targetH = th)
        assertEquals(2f, pinched.zoom, 0.01f)
    }

    @Test fun axisWithoutTravelIsForcedCentre() {
        // Wide picture at zoom 1 fills height: Y cannot move.
        assertFalse(CropMath.canMoveY(4000, 3000, tw, th, CropAdjust()))
        assertTrue(CropMath.canMoveX(4000, 3000, tw, th, CropAdjust()))
        val g = CropMath.gesture(CropAdjust(1f, 0f, 0.8f), 0f, 200f, 500f, 1083f,
            1f, 4000, 3000, tw, th)
        assertEquals(0f, g.offsetY, 0.001f)
    }
}
