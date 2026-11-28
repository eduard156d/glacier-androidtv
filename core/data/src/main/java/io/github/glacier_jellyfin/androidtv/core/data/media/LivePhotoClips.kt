package io.github.glacier_jellyfin.androidtv.core.data.media

private const val MAX_LIVE_PHOTO_MS = 5_000L

/** Matching uses the original server paths, including their directory, rather than item titles. */
internal fun livePhotoStems(stillPaths: Sequence<String?>): Set<String> =
    stillPaths.mapNotNull { it?.replace('\\', '/')?.fileStem() }.toSet()

/** A short MOV alongside its still image is treated as an exported Live Photo clip. */
internal fun isLivePhotoClip(path: String?, runtimeMs: Long?, stillStems: Set<String>): Boolean {
    if (stillStems.isEmpty() || runtimeMs == null || runtimeMs !in 1L..MAX_LIVE_PHOTO_MS) return false
    val normalized = path?.replace('\\', '/') ?: return false
    if (!normalized.endsWith(".mov", ignoreCase = true)) return false
    val stem = normalized.fileStem() ?: return false
    return stem in stillStems
}

private fun String.fileStem(): String? {
    val slash = lastIndexOf('/')
    val dot = lastIndexOf('.')
    if (slash < 0 || dot <= slash + 1) return null
    return substring(0, dot)
}
