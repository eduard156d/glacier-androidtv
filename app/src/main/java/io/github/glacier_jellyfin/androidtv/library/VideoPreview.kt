package io.github.glacier_jellyfin.androidtv.library

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import io.github.glacier_jellyfin.androidtv.core.data.media.FolderMedia
import io.github.glacier_jellyfin.androidtv.core.data.media.MediaPhoto
import io.github.glacier_jellyfin.androidtv.core.data.media.VideoFrames
import io.github.glacier_jellyfin.androidtv.core.data.playback.SourceVideo
import io.github.glacier_jellyfin.androidtv.core.player.VideoRotation
import io.github.glacier_jellyfin.androidtv.rotateBy

/** The large still in the viewer and gallery. A server's thumbnail may already include the video's display turn. */
@Composable
internal fun VideoPreview(
    video: FolderMedia.Video,
    contentDescription: String?,
    contentScale: ContentScale,
    modifier: Modifier,
    blurred: Boolean,
) {
    val model = rememberVideoThumbnailModel(video, video.item.thumbUrl ?: video.item.posterUrl)
    Box(modifier) {
        if (blurred && model != null) BlurredImageBackdrop(model)
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
internal fun rememberVideoThumbnailModel(video: FolderMedia.Video, url: String? = video.item.thumbUrl): Any? {
    val picture = url ?: return null
    return rememberStillImageModel(picture, video.previewSource.takeUnless { VideoFrames.isFrame(picture) })
}

@Composable
internal fun rememberPhotoImageModel(photo: MediaPhoto, url: String = photo.thumbUrl): Any =
    rememberStillImageModel(url, photo.livePhotoVideo)

@Composable
private fun rememberStillImageModel(url: String, source: SourceVideo?): Any {
    val context = LocalContext.current
    return remember(context, url, source) {
        if (source.stillClockwiseTurn() == 0) url else stillImageRequest(context, url, source).build()
    }
}

internal fun MediaPhoto.imageRequest(context: Context, url: String): ImageRequest.Builder =
    stillImageRequest(context, url, livePhotoVideo)

private fun stillImageRequest(
    context: Context,
    url: String,
    source: SourceVideo?,
): ImageRequest.Builder = ImageRequest.Builder(context).data(url).apply {
    val turn = source.stillClockwiseTurn()
    if (turn != 0 && source != null) {
        transformations(VideoPreviewRotation(source.width ?: 0, source.height ?: 0, turn))
    }
}

/** Jellyfin reports FFmpeg's counterclockwise angle. Android's bitmap matrix uses clockwise degrees. */
internal fun SourceVideo?.stillClockwiseTurn(): Int {
    if (this == null) return 0
    val videoWidth = width ?: return 0
    val videoHeight = height ?: return 0
    if (videoWidth <= 0 || videoHeight <= 0 || videoWidth == videoHeight) return 0
    val turn = VideoRotation.normalized(-(rotation ?: 0))
    return if (turn % HALF_TURN == 0) 0 else turn
}

private class VideoPreviewRotation(
    private val videoWidth: Int,
    private val videoHeight: Int,
    private val clockwiseDegrees: Int,
) : Transformation() {
    override val cacheKey: String = "video-preview:$videoWidth:$videoHeight:$clockwiseDegrees"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap = input.rotateBy(
        VideoRotation.frameCorrection(videoWidth, videoHeight, clockwiseDegrees, input.width, input.height),
    )
}

private const val HALF_TURN = 180
