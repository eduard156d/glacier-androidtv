package io.github.glacier_jellyfin.androidtv.library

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
import io.github.glacier_jellyfin.androidtv.core.data.media.VideoFrames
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
    val context = LocalContext.current
    val source = video.previewSource.takeUnless { VideoFrames.isFrame(url) }
    return remember(context, url, source) {
        // Jellyfin reports FFmpeg's counterclockwise display angle. Android's bitmap matrix uses clockwise degrees.
        val clockwise = VideoRotation.normalized(-(source?.rotation ?: 0))
        if (url != null && source != null && clockwise % HALF_TURN != 0) {
            ImageRequest.Builder(context)
                .data(url)
                .transformations(VideoPreviewRotation(source.width ?: 0, source.height ?: 0, clockwise))
                .build()
        } else {
            url
        }
    }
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
