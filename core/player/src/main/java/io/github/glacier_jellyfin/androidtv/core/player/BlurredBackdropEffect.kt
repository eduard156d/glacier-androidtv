package io.github.glacier_jellyfin.androidtv.core.player

import android.content.Context
import android.opengl.GLES20
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Fits a video in the middle of its output frame, over a dimmed and blurred copy of itself. The
 * copy uses the photo blur's strength and crop order on a small texture. The output is one upscaled read per pixel for
 * the background and the sharp video on top.
 */
@OptIn(UnstableApi::class)
class BlurredBackdropEffect(private val frame: BackdropFrame? = null) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = try {
        BlurredBackdropProgram(frame, useRenderEffect = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
    } catch (e: GlUtil.GlException) {
        throw VideoFrameProcessingException.from(e)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = false
}

/** A measured viewport for the video effect, in pixels. */
data class BackdropFrame(val width: Int, val height: Int) {
    val aspect: Float get() = width.toFloat() / height
}

/** The photo backdrop settings shared with the video effect. */
object BackdropStyle {
    const val DIM = 0.55f
    const val RENDER_RADIUS_DP = 50
    const val SOFT_DECODE_SIZE = 240
    const val BOX_RADIUS = 14
    const val BOX_PASSES = 3
}

/** The sizes of [BlurredBackdropEffect], as plain functions. */
object BackdropGeometry {
    const val FRAME_ASPECT = 16f / 9f
    private const val DESIGN_WIDTH = 1920f
    private const val RADIUS_TO_SIGMA = 0.57735f
    private const val SIGMA_OFFSET = 0.5f
    private const val ASPECT_TOLERANCE = 0.01f
    private const val MIN_BLUR_SIDE = 2
    private const val MAX_BLUR_SIDE = 320

    internal val videoKernel = blurKernel(sigma = 4f, radius = 8)

    /** One blur tap: where to read, in texels from the centre, and its weight. */
    data class Tap(val offset: Float, val weight: Float)

    data class Kernel(
        val centre: Float,
        val taps: List<Tap>,
        val standardDeviation: Float,
    )

    /** A rectangle of the input in texture coordinates. */
    data class Window(
        val u0: Float,
        val v0: Float,
        val du: Float,
        val dv: Float,
    )

    /** The half size of a rectangle in the frame, as a fraction of the frame (1 = the whole of it). */
    data class Extent(val halfWidth: Float, val halfHeight: Float)

    /** Whether fitting the rotated video into the output frame leaves space around it. */
    fun hasBars(
        width: Int?,
        height: Int?,
        rotation: Int?,
        frameAspect: Float = FRAME_ASPECT,
    ): Boolean {
        val aspect = VideoRotation.displayAspect(width, height, rotation) ?: return false
        return abs(aspect - frameAspect) > ASPECT_TOLERANCE
    }

    /** Use the measured viewport when supplied, else pad the video to 16:9 at the input resolution. */
    fun outputSize(
        inputWidth: Int,
        inputHeight: Int,
        frame: BackdropFrame? = null,
    ): Pair<Int, Int> {
        if (frame != null) return frame.width to frame.height
        return if (inputWidth.toFloat() / inputHeight > FRAME_ASPECT) {
            inputWidth to (inputWidth / FRAME_ASPECT / 2f).roundToInt() * 2
        } else {
            (inputHeight * FRAME_ASPECT / 2f).roundToInt() * 2 to inputHeight
        }
    }

    /** Size the blur texture to match the photo blur using a kernel that samples adjacent texels. */
    internal fun blurSize(
        inputWidth: Int,
        inputHeight: Int,
        useRenderEffect: Boolean,
        frameAspect: Float = FRAME_ASPECT,
    ): Pair<Int, Int> {
        val (width, height) = if (useRenderEffect) {
            // Android RenderEffect converts its radius to a Gaussian sigma in the cropped view.
            val sigma = BackdropStyle.RENDER_RADIUS_DP * RADIUS_TO_SIGMA + SIGMA_OFFSET
            val targetWidth = DESIGN_WIDTH * videoKernel.standardDeviation / sigma
            targetWidth to targetWidth / frameAspect
        } else {
            // The older photo path uses Crop and requests a square decode, so its short side is 240 pixels.
            // The variance of one box with integer radius r is r * (r + 1) / 3. The three passes add in variance.
            val radius = BackdropStyle.BOX_RADIUS
            val sigma = sqrt(BackdropStyle.BOX_PASSES * radius * (radius + 1) / 3f)
            val shortSide = BackdropStyle.SOFT_DECODE_SIZE * videoKernel.standardDeviation / sigma
            val scale = shortSide / min(inputWidth, inputHeight)
            inputWidth * scale to inputHeight * scale
        }
        return width.roundToInt().coerceIn(MIN_BLUR_SIDE, MAX_BLUR_SIDE) to
            height.roundToInt().coerceIn(MIN_BLUR_SIDE, MAX_BLUR_SIDE)
    }

    /** The part of the input that covers the frame when scaled evenly. */
    fun coverWindow(
        inputWidth: Int,
        inputHeight: Int,
        outputWidth: Int,
        outputHeight: Int,
    ): Window {
        val scale = max(outputWidth.toFloat() / inputWidth, outputHeight.toFloat() / inputHeight)
        val du = min(1f, outputWidth / (inputWidth * scale))
        val dv = min(1f, outputHeight / (inputHeight * scale))
        return Window((1f - du) / 2f, (1f - dv) / 2f, du, dv)
    }

    /** The sharp input centred in the frame at its original aspect. */
    fun sharpExtent(
        inputWidth: Int,
        inputHeight: Int,
        outputWidth: Int,
        outputHeight: Int,
    ): Extent {
        val inputAspect = inputWidth.toFloat() / inputHeight
        val outputAspect = outputWidth.toFloat() / outputHeight
        return Extent(min(1f, inputAspect / outputAspect), min(1f, outputAspect / inputAspect))
    }

    /**
     * The Gaussian of [sigma] over [radius] texels (an even number) as the centre weight and pairs of neighbours merged into
     * one linearly filtered read each; the taps are mirrored around the centre, so the weights sum to 1 with the centre
     * counted once and each tap twice.
     */
    fun blurKernel(sigma: Float, radius: Int): Kernel {
        val raw = FloatArray(radius + 1) { exp(-(it * it) / (2f * sigma * sigma)) }
        var total = raw[0]
        for (i in 1..radius) total += 2f * raw[i]
        val weights = FloatArray(radius + 1) { raw[it] / total }
        val taps = (1..radius step 2).map { near ->
            val pair = weights[near] + weights[near + 1]
            Tap((near * weights[near] + (near + 1) * weights[near + 1]) / pair, pair)
        }
        val variance = (1..radius).sumOf { 2.0 * weights[it] * it * it }
        return Kernel(weights[0], taps, sqrt(variance).toFloat())
    }
}

@OptIn(UnstableApi::class)
private class BlurredBackdropProgram(private val frame: BackdropFrame?, private val useRenderEffect: Boolean) :
    BaseGlShaderProgram(false, 1) {
    private val downsample = GlProgram(VERTEX, DOWNSAMPLE)
    private val blur = GlProgram(VERTEX, blurShader())
    private val copy = GlProgram(VERTEX, COPY_FRAGMENT)
    private val quad = GlUtil.getNormalizedCoordinateBounds()

    private var outputWidth = 0
    private var outputHeight = 0
    private var blurWidth = 0
    private var blurHeight = 0
    private var sampleUv = WHOLE
    private var copyUv = WHOLE
    private var sharp = BackdropGeometry.Extent(1f, 1f)
    private val textures = IntArray(2)
    private val framebuffers = IntArray(2)
    private var allocated = false

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        try {
            val (outW, outH) = BackdropGeometry.outputSize(inputWidth, inputHeight, frame)
            outputWidth = outW
            outputHeight = outH
            val window = BackdropGeometry.coverWindow(inputWidth, inputHeight, outW, outH)
            val crop = floatArrayOf(window.u0, window.v0, window.du, window.dv)
            // Newer Android blurs the cropped photo. The older path blurs the whole bitmap before cropping.
            sampleUv = if (useRenderEffect) crop else WHOLE
            copyUv = if (useRenderEffect) WHOLE else crop
            sharp = BackdropGeometry.sharpExtent(inputWidth, inputHeight, outW, outH)
            val (blurW, blurH) = BackdropGeometry.blurSize(
                inputWidth,
                inputHeight,
                useRenderEffect,
                outW.toFloat() / outH,
            )
            if (!allocated || blurW != blurWidth || blurH != blurHeight) {
                freeTextures()
                blurWidth = blurW
                blurHeight = blurH
                for (i in textures.indices) {
                    textures[i] = GlUtil.createTexture(blurW, blurH, false)
                    framebuffers[i] = GlUtil.createFboForTexture(textures[i])
                }
                allocated = true
            }
            return Size(outW, outH)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException.from(e)
        }
    }

    override fun shouldClearTextureBuffer(): Boolean = false

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            val target = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, target, 0)
            GLES20.glDisable(GLES20.GL_BLEND)
            GlUtil.bindTexture(GLES20.GL_TEXTURE_2D, inputTexId, GLES20.GL_LINEAR)

            // 1. Shrink the input into the small texture.
            GlUtil.focusFramebufferUsingCurrentContext(framebuffers[0], blurWidth, blurHeight)
            downsample.use()
            downsample.setSamplerTexIdUniform("uTex", inputTexId, 0)
            downsample.setFloatsUniform("uStep", floatArrayOf(sampleUv[2] / blurWidth, sampleUv[3] / blurHeight))
            draw(downsample, FULL, sampleUv)

            // 2. Blur adjacent texels so that each linear read really combines two neighbouring taps.
            blurPass(textures[0], framebuffers[1], 1f / blurWidth, 0f)
            blurPass(textures[1], framebuffers[0], 0f, 1f / blurHeight)

            // 3. The frame: the blurred copy upscaled with linear filtering and dimmed, the sharp input in the middle.
            GlUtil.focusFramebufferUsingCurrentContext(target[0], outputWidth, outputHeight)
            copy.use()
            copy.setSamplerTexIdUniform("uTex", textures[0], 0)
            copy.setFloatUniform("uFactor", BackdropStyle.DIM)
            draw(copy, FULL, copyUv)
            copy.setSamplerTexIdUniform("uTex", inputTexId, 0)
            copy.setFloatUniform("uFactor", 1f)
            draw(copy, floatArrayOf(0f, 0f, sharp.halfWidth, sharp.halfHeight), WHOLE)
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException.from(e, presentationTimeUs)
        }
    }

    private fun blurPass(
        sourceTexture: Int,
        targetFramebuffer: Int,
        stepX: Float,
        stepY: Float,
    ) {
        GlUtil.focusFramebufferUsingCurrentContext(targetFramebuffer, blurWidth, blurHeight)
        blur.use()
        blur.setSamplerTexIdUniform("uTex", sourceTexture, 0)
        blur.setFloatsUniform("uStep", floatArrayOf(stepX, stepY))
        draw(blur, FULL, WHOLE)
    }

    private fun draw(
        program: GlProgram,
        rect: FloatArray,
        uv: FloatArray,
    ) {
        program.setFloatsUniform("uRect", floatArrayOf(rect[0], rect[1], rect[2], rect[3]))
        program.setFloatsUniform("uUv", uv)
        program.setBufferAttribute("aFramePosition", quad, GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
        program.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, QUAD_VERTICES)
    }

    private fun freeTextures() {
        if (!allocated) return
        for (i in textures.indices) {
            GlUtil.deleteFbo(framebuffers[i])
            GlUtil.deleteTexture(textures[i])
        }
        allocated = false
    }

    override fun release() {
        super.release()
        try {
            freeTextures()
            downsample.delete()
            blur.delete()
            copy.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException.from(e)
        }
    }

    private companion object {
        const val QUAD_VERTICES = 4
        val FULL = floatArrayOf(0f, 0f, 1f, 1f)
        val WHOLE = floatArrayOf(0f, 0f, 1f, 1f)

        // uRect: centre x, y and half width, height in the frame (clip space); uUv: first u, v and the size of the window.
        const val VERTEX = """
            attribute vec4 aFramePosition;
            uniform vec4 uRect;
            uniform vec4 uUv;
            varying vec2 vTex;
            void main() {
              gl_Position = vec4(uRect.xy + aFramePosition.xy * uRect.zw, 0.0, 1.0);
              vTex = uUv.xy + (aFramePosition.xy * 0.5 + 0.5) * uUv.zw;
            }
        """

        const val COPY_FRAGMENT = """
            precision mediump float;
            uniform sampler2D uTex;
            uniform float uFactor;
            varying vec2 vTex;
            void main() {
              gl_FragColor = vec4(texture2D(uTex, vTex).rgb * uFactor, 1.0);
            }
        """

        // 4 x 4 linear reads spread over one texel of the small texture, so the shrinking averages instead of skipping.
        const val DOWNSAMPLE = """
            precision mediump float;
            uniform sampler2D uTex;
            uniform vec2 uStep;
            varying vec2 vTex;
            void main() {
              vec3 sum = vec3(0.0);
              for (int y = 0; y < 4; y++) {
                for (int x = 0; x < 4; x++) {
                  vec2 at = (vec2(float(x), float(y)) - 1.5) * 0.25 * uStep;
                  sum += texture2D(uTex, vTex + at).rgb;
                }
              }
              gl_FragColor = vec4(sum / 16.0, 1.0);
            }
        """

        fun blurShader(): String {
            val (centre, taps) = BackdropGeometry.videoKernel
            val reads = taps.joinToString("\n") {
                val offset = String.format(Locale.US, "%.6f", it.offset)
                val weight = String.format(Locale.US, "%.6f", it.weight)
                "  sum += (texture2D(uTex, vTex + uStep * $offset).rgb + " +
                    "texture2D(uTex, vTex - uStep * $offset).rgb) * $weight;"
            }
            return """
                precision mediump float;
                uniform sampler2D uTex;
                uniform vec2 uStep;
                varying vec2 vTex;
                void main() {
                  vec3 sum = texture2D(uTex, vTex).rgb * ${String.format(Locale.US, "%.6f", centre)};
                $reads
                  gl_FragColor = vec4(sum, 1.0);
                }
            """
        }
    }
}
