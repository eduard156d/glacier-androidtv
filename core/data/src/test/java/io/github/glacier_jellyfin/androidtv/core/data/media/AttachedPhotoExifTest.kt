package io.github.glacier_jellyfin.androidtv.core.data.media

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class AttachedPhotoExifTest {
    @Test
    fun readsSignedCoordinatesFromTheJpegWithoutReadingTheWholeResponse() {
        val jpeg = Base64.getDecoder().decode(SYNTHETIC_JPEG)
        val input = jpeg.copyOf(512 * 1024).inputStream()

        assertEquals(PhotoLocation(latitude = -33.5, longitude = 151.25), jpegExifLocation(input))
        assertTrue(input.available() > 0)
    }

    @Test
    fun aJpegWithoutExifDoesNotInventCoordinates() {
        val jpeg = Base64.getDecoder().decode(SYNTHETIC_JPEG)
        // Drop the EXIF APP1 segment while keeping the actual JPEG intact.
        val app1Length = ((jpeg[4].toInt() and 0xff) shl 8) + (jpeg[5].toInt() and 0xff)
        val withoutExif = jpeg.copyOfRange(0, 2) + jpeg.copyOfRange(4 + app1Length, jpeg.size)

        assertEquals(PhotoLocation(), jpegExifLocation(withoutExif.inputStream()))
    }

    private companion object {
        // A synthetic gray image with GPS tags in both hemispheres; it contains no personal media.
        const val SYNTHETIC_JPEG =
            "/9j/4QCURXhpZgAASUkqAAgAAAABACWIBAABAAAAGgAAAAAAAAAFAAAAAQAEAAAAAgMAAAEAAgACAAAAUwAAAAIABQAD" +
                "AAAAXAAAAAMAAgACAAAARQAAAAQABQADAAAAdAAAAAAAAAAhAAAAAQAAAB4AAAABAAAAAAAAAAEAAACXAAAAAQAAAA8" +
                "AAAABAAAAAAAAAAEAAAD/4AAQSkZJRgABAgAAAQABAAD//gAPTGF2YzYzLjEuMTAxAP/bAEMACAQEBAQEBQUFBQUF" +
                "BgYGBgYGBgYGBgcHBwgICAcHBwYGBwcICAgICQkJCAgICAkJCgoKDAwLCw4ODhERFP/EAEoAAQAAAAAAAAAAAAAAAAAAAAAB" +
                "AQAAAAAAAAAAAAAAAAAAAAAQAQAAAAAAAAAAAAAAAAAAAAARAQAAAAAAAAAAAAAAAAAAAAD/wAARCAAgACADASIAAhEAAxEA" +
                "/9oADAMBAAIRAxEAPwAAAAAAAAD/2Q=="
    }
}
