package io.github.glacier_jellyfin.androidtv.library

import io.github.glacier_jellyfin.androidtv.core.data.media.FolderContent
import io.github.glacier_jellyfin.androidtv.core.data.media.FolderMedia
import io.github.glacier_jellyfin.androidtv.core.data.media.ItemKind
import io.github.glacier_jellyfin.androidtv.core.data.media.MediaItem
import io.github.glacier_jellyfin.androidtv.core.data.media.MediaPhoto
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaOptionsTest {
    private fun photo(canDelete: Boolean, id: UUID = UUID.randomUUID()) =
        FolderMedia.Photo(MediaPhoto(id, "p", "thumb", "full"), date = null, canDelete = canDelete)

    private fun video(canDelete: Boolean) = FolderMedia.Video(
        MediaItem(
            id = UUID.randomUUID(),
            kind = ItemKind.Other,
            title = "v",
            sortName = null,
            year = null,
            communityRating = null,
            officialRating = null,
            runtimeMinutes = null,
            genres = emptyList(),
            overview = null,
            parentTitle = null,
            seasonNumber = null,
            episodeNumber = null,
            progress = null,
            remainingMinutes = null,
            unwatchedCount = null,
            isFavorite = false,
            played = false,
            childCount = null,
            quality = null,
            posterUrl = null,
            thumbUrl = null,
            backdropUrl = null,
        ),
        date = null,
        canDelete = canDelete,
    )

    @Test
    fun aPhotoCardOpensAndOffersTheSameSlideshowAndDetailsAsTheViewer() {
        val item = photo(canDelete = true)
        val viewer = listOf(MediaAction.Slideshow, MediaAction.Details, MediaAction.Delete)
        assertEquals(listOf(MediaAction.OpenPhoto) + viewer, mediaActions(item))
        assertEquals(viewer, mediaActions(item, inViewer = true))
    }

    @Test
    fun aVideoHasTheSameMenuOnACardAndInTheViewer() {
        val item = video(canDelete = true)
        val expected = listOf(MediaAction.PlayInPlayer, MediaAction.Slideshow, MediaAction.Details, MediaAction.Delete)
        assertEquals(expected, mediaActions(item))
        assertEquals(expected, mediaActions(item, inViewer = true))
    }

    @Test
    fun readOnlyPhotosAndVideosStillOfferSlideshowAndDetails() {
        assertEquals(
            listOf(MediaAction.OpenPhoto, MediaAction.Slideshow, MediaAction.Details),
            mediaActions(photo(canDelete = false)),
        )
        assertEquals(
            listOf(MediaAction.PlayInPlayer, MediaAction.Slideshow, MediaAction.Details),
            mediaActions(video(canDelete = false)),
        )
    }

    @Test
    fun withoutMediaDropsOnlyThatItem() {
        val keep = photo(canDelete = true)
        val drop = photo(canDelete = true)
        val content = FolderContent(null, emptyList(), listOf(keep, drop))
        assertEquals(listOf<FolderMedia>(keep), content.withoutMedia(drop.id).media)
    }
}
