package io.github.glacier_jellyfin.androidtv.library

import io.github.glacier_jellyfin.androidtv.core.data.playback.SourceVideo
import io.github.glacier_jellyfin.androidtv.core.player.VideoRotation
import org.junit.Assert.assertEquals
import org.junit.Test

class LivePhotoRotationTest {
    private val clip = SourceVideo(
        codec = null,
        profile = null,
        width = 1920,
        height = 1080,
        bitDepth = null,
        frameRate = null,
        rangeType = null,
        dolbyVisionProfile = null,
        rotation = -90,
    )

    @Test
    fun sidewaysLivePhotoJpegTakesTheClipsTurnInEitherDirection() {
        for ((ffmpeg, clockwise) in listOf(-90 to 90, 90 to 270)) {
            val turn = clip.copy(rotation = ffmpeg).stillClockwiseTurn()
            assertEquals(clockwise, VideoRotation.frameCorrection(1920, 1080, turn, 1920, 1440))
        }
    }

    @Test
    fun portraitJpegThatWasAlreadyTurnedByTheDecoderStaysUpright() {
        assertEquals(0, VideoRotation.frameCorrection(1920, 1080, clip.stillClockwiseTurn(), 720, 960))
    }

    @Test
    fun aQuarterTurnNeedsKnownNonSquareDimensionsAndVideoRotation() {
        assertEquals(0, clip.copy(rotation = 0).stillClockwiseTurn())
        assertEquals(0, clip.copy(rotation = 180).stillClockwiseTurn())
        assertEquals(0, clip.copy(width = null).stillClockwiseTurn())
        assertEquals(0, clip.copy(width = 1080).stillClockwiseTurn())
    }
}
