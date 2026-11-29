package io.github.glacier_jellyfin.androidtv.library

import io.github.glacier_jellyfin.androidtv.core.data.settings.FolderSettings
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LivePhotoTimingTest {
    @Test
    fun defaultsToOneSecondAndMuted() {
        val settings = Json.decodeFromString<FolderSettings>("{}")
        assertEquals(1, settings.livePhotoDelaySeconds)
        assertFalse(settings.livePhotoSound)
    }

    @Test
    fun preservesAnExplicitlySavedDelay() {
        val settings = Json.decodeFromString<FolderSettings>("""{"livePhotoDelaySeconds":3}""")
        assertEquals(3, settings.livePhotoDelaySeconds)
    }

    @Test
    fun configuredDelayAppliesInFullscreenAndWhenThereIsRoomInASlide() {
        assertEquals(3_000L, livePhotoDelayMs(3_000L, 2_200L, null))
        assertEquals(3_000L, livePhotoDelayMs(3_000L, 2_200L, 8_000L))
        assertEquals(0L, livePhotoDelayMs(0L, 2_200L, 8_000L))
    }

    @Test
    fun delayShortensToFitTheSlideWithoutExtendingIt() {
        assertEquals(2_800L, livePhotoDelayMs(3_000L, 2_200L, 5_000L))
        assertEquals(0L, livePhotoDelayMs(3_000L, 4_000L, 3_000L))
    }
}
