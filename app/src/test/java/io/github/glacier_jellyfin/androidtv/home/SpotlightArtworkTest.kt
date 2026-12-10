package io.github.glacier_jellyfin.androidtv.home

import io.github.glacier_jellyfin.androidtv.core.data.media.ItemKind
import io.github.glacier_jellyfin.androidtv.core.data.media.MediaItem
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Test

class SpotlightArtworkTest {
    private val item = MediaItem(
        id = UUID.randomUUID(),
        kind = ItemKind.Episode,
        title = "Episode",
        sortName = null,
        year = null,
        communityRating = null,
        officialRating = null,
        runtimeMinutes = null,
        genres = emptyList(),
        overview = null,
        parentTitle = "Series",
        seasonNumber = null,
        episodeNumber = null,
        progress = null,
        remainingMinutes = null,
        unwatchedCount = null,
        isFavorite = false,
        played = false,
        childCount = null,
        quality = null,
        posterUrl = "poster",
        thumbUrl = "episode-still",
        showThumbUrl = "show-still",
        backdropUrl = "own-1",
        backdropUrls = listOf("own-1", "own-2"),
        parentBackdropUrls = listOf("parent-1", "parent-2"),
    )

    @Test
    fun `rotates own artwork first and skips failed images`() {
        assertEquals(item.backdropUrls, item.spotlightBackdrops(emptySet()))
        assertEquals(listOf("own-2"), item.spotlightBackdrops(setOf("own-1")))
        assertEquals(item.parentBackdropUrls, item.spotlightBackdrops(item.backdropUrls.toSet()))
    }

    @Test
    fun `opens on the original spotlight backdrop even when the gallery order differs`() {
        val reordered = item.copy(backdropUrl = "own-2")
        assertEquals(listOf("own-2", "own-1"), reordered.spotlightBackdrops(emptySet()))
    }

    @Test
    fun `without backdrops uses one still then yields to the portrait fallback`() {
        val noBackdrops = item.copy(backdropUrl = null, backdropUrls = emptyList(), parentBackdropUrls = emptyList())
        assertEquals(listOf("episode-still"), noBackdrops.spotlightBackdrops(emptySet()))
        assertEquals(listOf("show-still"), noBackdrops.spotlightBackdrops(setOf("episode-still")))
        assertEquals(emptyList<String>(), noBackdrops.spotlightBackdrops(setOf("episode-still", "show-still")))
    }
}
