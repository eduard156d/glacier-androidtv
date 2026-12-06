package io.github.glacier_jellyfin.androidtv.core.data.media

import androidx.exifinterface.media.ExifInterface
import io.github.glacier_jellyfin.androidtv.core.jellyfin.runSuspendCatching
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

private const val JPEG_HEADER_LIMIT = 256 * 1024
private const val TIMEOUT_MS = 5_000
private const val MAX_LATITUDE = 90.0
private const val MAX_LONGITUDE = 180.0

/** A successful read with no GPS returns an empty location; a failed download can be retried. */
internal suspend fun attachedPhotoExifLocation(url: String, authorization: String): PhotoLocation? =
    runSuspendCatching {
        runInterruptible(Dispatchers.IO) {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.setRequestProperty("Authorization", authorization)
                connection.setRequestProperty("Accept", "image/jpeg")
                // Only the JPEG header is needed, and we also cap reads from servers that ignore Range.
                connection.setRequestProperty("Range", "bytes=0-${JPEG_HEADER_LIMIT - 1}")
                when (connection.responseCode) {
                    HttpURLConnection.HTTP_OK, HttpURLConnection.HTTP_PARTIAL ->
                        connection.inputStream.use(::jpegExifLocation)

                    else -> null
                }
            } finally {
                connection.disconnect()
            }
        }
    }.getOrNull()

internal fun jpegExifLocation(input: InputStream): PhotoLocation {
    val bytes = ByteArray(JPEG_HEADER_LIMIT)
    var length = 0
    while (length < bytes.size) {
        val count = input.read(bytes, length, bytes.size - length)
        if (count <= 0) break
        length += count
    }
    if (length < 2 || bytes[0] != 0xff.toByte() || bytes[1] != 0xd8.toByte()) return PhotoLocation()
    val (latitude, longitude) = ExifInterface(ByteArrayInputStream(bytes, 0, length)).latLong ?: return PhotoLocation()
    return if (latitude in -MAX_LATITUDE..MAX_LATITUDE && longitude in -MAX_LONGITUDE..MAX_LONGITUDE) {
        PhotoLocation(latitude = latitude, longitude = longitude)
    } else {
        PhotoLocation()
    }
}
