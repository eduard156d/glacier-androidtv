package io.github.glacier_jellyfin.androidtv.core.data.media

import org.jellyfin.sdk.model.api.ImageInfo
import org.jellyfin.sdk.model.api.ImageType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LivePhotoClipsTest {
    @Test
    fun shortMovMatchesItsStillBesideIt() {
        val stems = livePhotoStems(sequenceOf("/photos/2026/IMG_8452.HEIC", """C:\Fotos\2026\Bild.01.jpg"""))
        assertTrue(isLivePhotoClip("/photos/2026/IMG_8452.MOV", 2_500L, stems))
        assertTrue(isLivePhotoClip("""C:\Fotos\2026\Bild.01.mov""", 3_000L, stems))
    }

    @Test
    fun unmatchedOrAmbiguousVideoRemainsVisible() {
        val stems = livePhotoStems(sequenceOf("/photos/2026/IMG_8452.HEIC", "sameNameWithoutFolder.jpg", null))
        assertFalse(isLivePhotoClip("/photos/2026/Short.mov", 2_000L, stems))
        assertFalse(isLivePhotoClip("/another/2026/IMG_8452.MOV", 2_000L, stems))
        assertFalse(isLivePhotoClip("/photos/2026/IMG_8452.mp4", 2_000L, stems))
        assertFalse(isLivePhotoClip("/photos/2026/IMG_8452.MOV", 6_000L, stems))
        assertFalse(isLivePhotoClip("/photos/2026/IMG_8452.MOV", null, stems))
        assertFalse(isLivePhotoClip("/photos/2026/sameNameWithoutFolder.mov", 2_000L, stems))
    }

    @Test
    fun primaryJpegAttachedToShortMovIsItsStill() {
        val stem = requireNotNull(livePhotoClipStem("""C:\Fotos\2026\Bild.01.mov""", 2_238L))
        val image = ImageInfo(ImageType.PRIMARY, path = "C:/Fotos/2026/Bild.01.JPEG", size = 42)
        assertTrue(image.isAttachedLivePhotoStill(stem))
        assertNull(livePhotoClipStem("""C:\Fotos\2026\Bild.01.mov""", 5_001L))
    }

    @Test
    fun generatedArtworkAndOtherImagesAreNotStills() {
        val stem = requireNotNull(livePhotoClipStem("/photos/2026/IMG_8452.mov", 2_000L))
        val image = ImageInfo(ImageType.PRIMARY, path = "/photos/2026/IMG_8452.jpg", size = 42)
        assertFalse(image.copy(path = "/cache/IMG_8452.jpg").isAttachedLivePhotoStill(stem))
        assertFalse(image.copy(path = "/photos/2026/IMG_8452-thumb.jpg").isAttachedLivePhotoStill(stem))
        assertFalse(image.copy(path = "/photos/2026/IMG_8452.png").isAttachedLivePhotoStill(stem))
        assertFalse(image.copy(imageType = ImageType.BACKDROP).isAttachedLivePhotoStill(stem))
        assertFalse(image.copy(path = null).isAttachedLivePhotoStill(stem))
    }

    @Test
    fun attachedImageDetailsDescribeTheJpeg() {
        val image = ImageInfo(
            ImageType.PRIMARY,
            path = "/photos/2026/IMG_8452.jpg",
            width = 3024,
            height = 4032,
            size = 42,
        )
        val details = image.photoDetails(taken = null, location = PhotoLocation())

        assertEquals("IMG_8452.jpg", details.fileName)
        assertEquals("2026", details.folderName)
        assertEquals("jpg", details.format)
        assertEquals(3024, details.width)
        assertEquals(4032, details.height)
        assertEquals(42L, details.sizeBytes)
        assertNull(details.runtimeMs)
    }
}
