package io.github.glacier_jellyfin.androidtv.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackdropGeometryTest {
    @Test
    fun outputIsSixteenByNineOfTheInputHeight() {
        assertEquals(3414 to 1920, BackdropGeometry.outputSize(1080, 1920))
        assertEquals(1280 to 720, BackdropGeometry.outputSize(720, 720))
        assertEquals(1280 to 720, BackdropGeometry.outputSize(960, 720))
    }

    @Test
    fun wideInputKeepsItsOwnWidth() {
        assertEquals(2560 to 1440, BackdropGeometry.outputSize(2560, 1080))
        val sharp = BackdropGeometry.sharpExtent(2560, 1080, 2560, 1440)
        assertEquals(1f, sharp.halfWidth, 0f)
        assertEquals(0.75f, sharp.halfHeight, 0f)
    }

    @Test
    fun allFittedFormatsWithBarsCanUseTheBackdrop() {
        assertTrue(BackdropGeometry.hasBars(1920, 1080, 90))
        assertTrue(BackdropGeometry.hasBars(1440, 1080, 0))
        assertTrue(BackdropGeometry.hasBars(2560, 1080, 0))
        assertFalse(BackdropGeometry.hasBars(1920, 1080, 0))
        assertFalse(BackdropGeometry.hasBars(1080, 1920, -90))
        assertFalse(BackdropGeometry.hasBars(null, 1080, 0))
    }

    @Test
    fun galleryUsesItsWholeViewportAndFitsTheSharpVideo() {
        val frame = BackdropFrame(1760, 640)
        val (width, height) = BackdropGeometry.outputSize(1920, 1080, frame)
        assertEquals(1760 to 640, width to height)
        assertTrue(BackdropGeometry.hasBars(1920, 1080, 0, frame.aspect))
        assertFalse(BackdropGeometry.hasBars(1760, 640, 0, frame.aspect))

        val sharp = BackdropGeometry.sharpExtent(1920, 1080, width, height)
        assertEquals((16f / 9f) / frame.aspect, sharp.halfWidth, 0.001f)
        assertEquals(1f, sharp.halfHeight, 0f)
        val cover = BackdropGeometry.coverWindow(1920, 1080, width, height)
        assertEquals(1f, cover.du, 0f)
        assertEquals(sharp.halfWidth, cover.dv, 0.001f)
    }

    @Test
    fun blurTextureDependsOnDisplayAspectAndIsBounded() {
        assertEquals(60 to 106, BackdropGeometry.blurSize(1080, 1920, useRenderEffect = false))
        assertEquals(80 to 60, BackdropGeometry.blurSize(1440, 1080, useRenderEffect = false))
        assertEquals(142 to 60, BackdropGeometry.blurSize(2560, 1080, useRenderEffect = false))
        assertEquals(320 to 60, BackdropGeometry.blurSize(2048, 256, useRenderEffect = false))
    }

    @Test
    fun coverCropsHeightWithoutStretching() {
        val w = BackdropGeometry.coverWindow(1080, 1920, 3414, 1920)
        assertEquals(1f, w.du, 0.001f)
        assertEquals(0.3164f, w.dv, 0.001f)
        assertEquals((1f - w.dv) / 2f, w.v0, 0.0001f)
        // The window has the frame's aspect: 1080 x (0.3164 * 1920) = 16:9.
        assertEquals(16f / 9f, 1080f / (w.dv * 1920f), 0.01f)
    }

    @Test
    fun sharpVideoKeepsItsAspectAtFullHeight() {
        val e = BackdropGeometry.sharpExtent(1080, 1920, 3414, 1920)
        assertEquals(1f, e.halfHeight, 0f)
        assertEquals(1080f / 3414f, e.halfWidth, 0.001f)
    }

    @Test
    fun kernelIsNormalisedAndWithinTheRadius() {
        val (centre, taps) = BackdropGeometry.blurKernel(4f, 8)
        assertEquals(4, taps.size)
        assertEquals(1f, centre + 2f * taps.sumOf { it.weight.toDouble() }.toFloat(), 0.001f)
        assertTrue(taps.all { it.offset in 1f..8f })
        assertTrue(taps.zipWithNext().all { (a, b) -> a.offset < b.offset && a.weight > b.weight })
    }

    @Test
    fun olderAndroidUsesThePhotoBoxBlurSpreadInSourceCoordinates() {
        val (width, height) = BackdropGeometry.blurSize(1080, 1920, useRenderEffect = false)
        val kernelSigma = BackdropGeometry.videoKernel.standardDeviation
        assertEquals(14.4914f, kernelSigma * 240 / width, 0.1f)
        assertEquals(14.4914f, kernelSigma * (240 * 16f / 9f) / height, 0.1f)
        assertEquals(width to height, BackdropGeometry.blurSize(540, 960, useRenderEffect = false))
    }

    @Test
    fun newerAndroidUsesThePhotoRenderEffectSpreadInScreenCoordinates() {
        val (width, height) = BackdropGeometry.blurSize(1080, 1920, useRenderEffect = true)
        val kernelSigma = BackdropGeometry.videoKernel.standardDeviation
        assertEquals(29.3675f, kernelSigma * 1920 / width, 0.15f)
        assertEquals(29.3675f, kernelSigma * 1080 / height, 0.15f)
    }
}
