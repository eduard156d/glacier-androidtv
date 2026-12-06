package io.github.glacier_jellyfin.androidtv.core.data.media

import org.jellyfin.sdk.model.api.ImageInfo
import org.jellyfin.sdk.model.api.ImageType

private const val MAX_LIVE_PHOTO_MS = 5_000L

/** Matching uses the original server paths, including their directory, rather than item titles. */
internal fun livePhotoStems(stillPaths: Sequence<String?>): Set<String> =
    stillPaths.mapNotNull(::livePhotoStillStem).toSet()

internal fun livePhotoStillStem(path: String?): String? = path?.replace('\\', '/')?.fileStem()

/** A short MOV alongside its still image is treated as an exported Live Photo clip. */
internal fun isLivePhotoClip(
    path: String?,
    runtimeMs: Long?,
    stillStems: Set<String>,
): Boolean = livePhotoClipStem(path, runtimeMs)?.let(stillStems::contains) == true

internal fun livePhotoClipStem(path: String?, runtimeMs: Long?): String? {
    if (runtimeMs == null || runtimeMs !in 1L..MAX_LIVE_PHOTO_MS) return null
    val normalized = path?.replace('\\', '/') ?: return null
    return normalized.takeIf { it.endsWith(".mov", ignoreCase = true) }?.fileStem()
}

/** Jellyfin can index the matching JPEG as the clip's primary artwork instead of a separate photo. */
internal fun ImageInfo.isAttachedLivePhotoStill(clipStem: String): Boolean {
    val path = path?.replace('\\', '/') ?: return false
    return imageType == ImageType.PRIMARY && path.fileStem() == clipStem &&
        (path.endsWith(".jpg", ignoreCase = true) || path.endsWith(".jpeg", ignoreCase = true))
}

private fun String.fileStem(): String? {
    val slash = lastIndexOf('/')
    val dot = lastIndexOf('.')
    if (slash < 0 || dot <= slash + 1) return null
    return substring(0, dot)
}
