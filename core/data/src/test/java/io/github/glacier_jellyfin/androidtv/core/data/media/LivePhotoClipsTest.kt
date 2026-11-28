package io.github.glacier_jellyfin.androidtv.core.data.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LivePhotoClipsTest {
    @Test
    fun shortMovMatchesItsStillBesideIt() {
        val stems = livePhotoStems(sequenceOf("/photos/2026/IMG_8452.HEIC", "C:\\Fotos\\2026\\Bild.01.jpg"))
        assertTrue(isLivePhotoClip("/photos/2026/IMG_8452.MOV", 2_500L, stems))
        assertTrue(isLivePhotoClip("C:\\Fotos\\2026\\Bild.01.mov", 3_000L, stems))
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
}
