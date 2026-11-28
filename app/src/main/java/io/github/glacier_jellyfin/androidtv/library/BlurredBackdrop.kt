package io.github.glacier_jellyfin.androidtv.library

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import io.github.glacier_jellyfin.androidtv.core.data.playback.SourceVideo
import io.github.glacier_jellyfin.androidtv.core.player.BackdropGeometry
import io.github.glacier_jellyfin.androidtv.core.player.BackdropStyle

/**
 * The preview and playback fill margins for SDR videos. HDR videos keep their original colours through the plain path.
 */
internal fun wantsBlurredBackdrop(
    video: SourceVideo?,
    enabled: Boolean,
    frameAspect: Float = BackdropGeometry.FRAME_ASPECT,
): Boolean {
    if (!enabled || video == null) return false
    val hdr = video.rangeType?.let { !it.equals("SDR", ignoreCase = true) && !it.equals("Unknown", ignoreCase = true) }
    if (hdr == true) return false
    return BackdropGeometry.hasBars(video.width, video.height, video.rotation, frameAspect)
}

/**
 * A blurred copy of the photo or still at [model]. From Android 12 the GPU blurs the sharp request. On older devices
 * we blur a small decode once on the CPU and cache it. Any rotation in the sharp request also applies to the copy.
 */
@Composable
internal fun BlurredImageBackdrop(model: Any) {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val radius = BackdropStyle.RENDER_RADIUS_DP.dp
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(radius, BlurredEdgeTreatment.Rectangle),
            )
        } else {
            val request = remember(context, model) {
                val original = model as? ImageRequest
                val builder = original?.newBuilder(context) ?: ImageRequest.Builder(context)
                    .data(model)
                    .memoryCacheKey(softCacheKey(model.toString()))
                builder
                    .size(BackdropStyle.SOFT_DECODE_SIZE, BackdropStyle.SOFT_DECODE_SIZE)
                    .transformations(original?.transformations.orEmpty() + BoxBlur(BackdropStyle.BOX_RADIUS))
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 1f - BackdropStyle.DIM)))
    }
}

/** The memory cache key of the small, blurred decode of [url], apart from the photo's own entry. */
internal fun softCacheKey(url: String): String = "backdrop:$url"

/** Blurs a picture on the CPU with three box passes, which come close to a Gaussian, edge pixels repeated. */
internal class BoxBlur(private val radius: Int) : Transformation() {
    override val cacheKey: String = "boxblur:$radius"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val width = input.width
        val height = input.height
        var pixels = IntArray(width * height).also { input.getPixels(it, 0, width, 0, 0, width, height) }
        var spare = IntArray(pixels.size)
        repeat(BackdropStyle.BOX_PASSES) {
            boxPass(pixels, spare, Axis(lines = height, length = width, step = 1, lineStep = width), radius)
            pixels = spare.also { spare = pixels }
            boxPass(pixels, spare, Axis(lines = width, length = height, step = width, lineStep = 1), radius)
            pixels = spare.also { spare = pixels }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }
}

/** How the pixels of one direction lie in an array: [lines] rows of [length] pixels, [step] apart, rows [lineStep] apart. */
internal class Axis(
    val lines: Int,
    val length: Int,
    val step: Int,
    val lineStep: Int,
)

/** One running-average pass of [radius] pixels either side over every line of [axis], from [src] into [dst]. */
internal fun boxPass(
    src: IntArray,
    dst: IntArray,
    axis: Axis,
    radius: Int,
) {
    val window = 2 * radius + 1
    val last = axis.length - 1
    for (line in 0 until axis.lines) {
        val base = line * axis.lineStep
        var sumA = 0
        var sumR = 0
        var sumG = 0
        var sumB = 0
        for (i in -radius..radius) {
            val p = src[base + i.coerceIn(0, last) * axis.step]
            sumA += p ushr ALPHA_SHIFT
            sumR += (p shr RED_SHIFT) and CHANNEL
            sumG += (p shr GREEN_SHIFT) and CHANNEL
            sumB += p and CHANNEL
        }
        for (i in 0..last) {
            dst[base + i * axis.step] = (sumA / window shl ALPHA_SHIFT) or (sumR / window shl RED_SHIFT) or
                (sumG / window shl GREEN_SHIFT) or (sumB / window)
            val out = src[base + (i - radius).coerceIn(0, last) * axis.step]
            val inn = src[base + (i + radius + 1).coerceIn(0, last) * axis.step]
            sumA += (inn ushr ALPHA_SHIFT) - (out ushr ALPHA_SHIFT)
            sumR += ((inn shr RED_SHIFT) and CHANNEL) - ((out shr RED_SHIFT) and CHANNEL)
            sumG += ((inn shr GREEN_SHIFT) and CHANNEL) - ((out shr GREEN_SHIFT) and CHANNEL)
            sumB += (inn and CHANNEL) - (out and CHANNEL)
        }
    }
}

private const val ALPHA_SHIFT = 24
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val CHANNEL = 0xFF
