package io.github.glacier_jellyfin.androidtv.library

import io.github.glacier_jellyfin.androidtv.core.data.playback.SourceVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlurredBackdropTest {
    @Test
    fun `still and playback use blur for fitted SDR content when enabled`() {
        val landscape = SourceVideo(
            codec = null,
            profile = null,
            width = 1440,
            height = 1080,
            bitDepth = null,
            frameRate = null,
            rangeType = "SDR",
            dolbyVisionProfile = null,
        )
        assertTrue(wantsBlurredBackdrop(landscape, enabled = true))
        assertTrue(wantsBlurredBackdrop(landscape.copy(width = 1920, rotation = 90), enabled = true))
        assertTrue(wantsBlurredBackdrop(landscape.copy(width = 2560), enabled = true))
        assertFalse(wantsBlurredBackdrop(landscape.copy(width = 1920), enabled = true))
        assertTrue(wantsBlurredBackdrop(landscape.copy(width = 1920), enabled = true, frameAspect = 2.75f))
        assertFalse(wantsBlurredBackdrop(landscape.copy(rangeType = "HDR10"), enabled = true))
        assertFalse(wantsBlurredBackdrop(landscape, enabled = false))
        assertFalse(wantsBlurredBackdrop(null, enabled = true))
    }

    @Test
    fun `the soft decode has its own cache key`() {
        assertEquals("backdrop:http://x/y", softCacheKey("http://x/y"))
    }

    @Test
    fun `a box blur keeps a flat picture and smooths an edge`() {
        val flat = IntArray(16) { 0xFF336699.toInt() }
        val out = IntArray(16)
        boxPass(flat, out, Axis(lines = 4, length = 4, step = 1, lineStep = 4), radius = 1)
        assertEquals(flat.toList(), out.toList())
        val edge = intArrayOf(0xFF000000.toInt(), 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt())
        val smooth = IntArray(4)
        boxPass(edge, smooth, Axis(lines = 1, length = 4, step = 1, lineStep = 4), radius = 1)
        assertEquals(0xFF, smooth[0] ushr 24)
        assertEquals(0x55, smooth[1] and 0xFF)
        assertEquals(0xAA, smooth[2] and 0xFF)
    }
}
