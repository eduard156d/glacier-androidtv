package io.github.glacier_jellyfin.androidtv.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoRotationTest {
    @Test
    fun uprightVideosStayOnTheDirectPath() {
        for (degrees in listOf(null, 0, 360, 45)) {
            assertFalse("$degrees", VideoRotation.appliedByApp(degrees))
            assertEquals("$degrees", 0, VideoRotation.normalized(degrees))
        }
    }

    @Test
    fun turnedVideosAreRotatedByTheApp() {
        val expected = mapOf(90 to 90, 180 to 180, 270 to 270, -90 to 270, 450 to 90)
        for ((degrees, normalized) in expected) {
            assertTrue("$degrees", VideoRotation.appliedByApp(degrees))
            assertEquals("$degrees", normalized, VideoRotation.normalized(degrees))
        }
    }

    @Test
    fun displayAspectFollowsTheRotation() {
        assertEquals(0.5625f, VideoRotation.displayAspect(1080, 1920, 0)!!, 0.001f)
        assertEquals(0.5625f, VideoRotation.displayAspect(1920, 1080, 90)!!, 0.001f)
        assertEquals(16f / 9f, VideoRotation.displayAspect(1920, 1080, 0)!!, 0.001f)
        assertEquals(16f / 9f, VideoRotation.displayAspect(1080, 1920, 270)!!, 0.001f)
        assertNull(VideoRotation.displayAspect(null, 1920, 0))
    }

    @Test
    fun aSidewaysStillFollowsTheVideoTurnInEitherDirection() {
        assertEquals(90, VideoRotation.frameCorrection(1920, 1080, 90, 720, 405))
        assertEquals(270, VideoRotation.frameCorrection(1920, 1080, -90, 720, 405))
        assertEquals(270, VideoRotation.frameCorrection(1080, 1920, 270, 405, 720))
    }

    @Test
    fun uprightAndAmbiguousStillsAreNotTurnedAgain() {
        assertEquals(0, VideoRotation.frameCorrection(1920, 1080, 90, 405, 720))
        assertEquals(0, VideoRotation.frameCorrection(1080, 1920, 0, 405, 720))
        assertEquals(0, VideoRotation.frameCorrection(1920, 1080, 180, 720, 405))
        assertEquals(0, VideoRotation.frameCorrection(1920, 1080, 90, 720, 720))
        assertEquals(0, VideoRotation.frameCorrection(0, 1080, 90, 720, 405))
    }
}
