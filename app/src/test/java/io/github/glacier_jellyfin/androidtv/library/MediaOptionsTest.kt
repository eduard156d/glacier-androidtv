package io.github.glacier_jellyfin.androidtv.library

import io.github.glacier_jellyfin.androidtv.R
import io.github.glacier_jellyfin.androidtv.core.data.media.FolderContent
import io.github.glacier_jellyfin.androidtv.core.data.media.FolderMedia
import io.github.glacier_jellyfin.androidtv.core.data.media.ItemKind
import io.github.glacier_jellyfin.androidtv.core.data.media.LivePhotoClip
import io.github.glacier_jellyfin.androidtv.core.data.media.MediaItem
import io.github.glacier_jellyfin.androidtv.core.data.media.MediaPhoto
import io.github.glacier_jellyfin.androidtv.core.data.media.PhotoDetails
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun aLivePhotoUsesPhotoActionsWithOrWithoutClipPlayback() {
        val id = UUID.randomUUID()
        val still = photo(canDelete = true, id = id).copy(
            attachedImageDetails = PhotoDetails(path = "/photos/live.jpg"),
        )
        val motion = still.copy(liveClip = LivePhotoClip(id, 2_000L))

        assertEquals(still.id, motion.id)
        for (item in listOf(still, motion)) {
            val viewerActions = listOf(MediaAction.Slideshow, MediaAction.Details, MediaAction.Delete)
            assertEquals(listOf(MediaAction.OpenPhoto) + viewerActions, mediaActions(item))
            assertEquals(viewerActions, mediaActions(item, inViewer = true))
            assertEquals(R.string.live_photo_delete, deleteMenuLabel(item))
            assertEquals(R.string.live_photo_delete_title, deleteConfirmationTitle(item))
        }
        assertFalse(MediaAction.Delete in mediaActions(still.copy(canDelete = false)))
        assertFalse(MediaAction.Delete in mediaActions(motion.copy(canDelete = false)))
    }

    @Test
    fun regularMediaKeepsItsOwnConfirmation() {
        val photo = photo(canDelete = true)
        val video = video(canDelete = true)
        assertEquals(R.string.photo_delete, deleteMenuLabel(photo))
        assertEquals(R.string.photo_delete, deleteMenuLabel(video))
        assertEquals(R.string.photo_delete_title, deleteConfirmationTitle(photo))
        assertEquals(R.string.video_delete_title, deleteConfirmationTitle(video))
    }

    @Test
    fun withoutMediaDropsOnlyThatItem() {
        val keep = photo(canDelete = true)
        val drop = photo(canDelete = true)
        val content = FolderContent(null, emptyList(), listOf(keep, drop))
        assertEquals(listOf<FolderMedia>(keep), content.withoutMedia(drop.id).media)
    }
}
