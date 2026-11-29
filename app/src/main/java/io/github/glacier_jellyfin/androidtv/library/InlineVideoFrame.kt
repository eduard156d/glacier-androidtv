package io.github.glacier_jellyfin.androidtv.library

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import androidx.media3.ui.compose.modifiers.resizeWithContentScale
import androidx.media3.ui.compose.state.rememberPresentationState
import io.github.glacier_jellyfin.androidtv.core.designsystem.GlacierColors
import io.github.glacier_jellyfin.androidtv.core.designsystem.LocalReduceMotion

/** Keeps one still above the texture while the player attaches, buffers, and presents its first frame. */
@OptIn(UnstableApi::class)
@Composable
internal fun InlineVideoFrame(
    player: Player?,
    contentScale: ContentScale,
    keepStillComposed: Boolean = false,
    still: @Composable () -> Unit,
) {
    val presentation = rememberPresentationState(player)
    val waitingForFrame = player == null || presentation.coverSurface
    var holdStill by remember(player) { mutableStateOf(true) }
    LaunchedEffect(player, waitingForFrame) {
        if (!waitingForFrame) {
            // The decoder can report its first frame before the TextureView draws it.
            repeat(SURFACE_SETTLE_FRAMES) { withFrameNanos { } }
        }
        holdStill = waitingForFrame
    }
    val showStill = waitingForFrame || holdStill
    val reduceMotion = LocalReduceMotion.current
    Box(Modifier.fillMaxSize().clipToBounds()) {
        PlayerSurface(
            player = player,
            modifier = Modifier.resizeWithContentScale(contentScale, presentation.videoSizeDp),
            surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
        )
        if (keepStillComposed) {
            // A Live Photo returns to this same image; keep it ready when its clip ends.
            val opacity by animateFloatAsState(
                if (showStill) 1f else 0f,
                tween(if (showStill || reduceMotion) 0 else STILL_FADE_MS),
                label = "liveStill",
            )
            Box(Modifier.matchParentSize().alpha(opacity).background(GlacierColors.Void)) { still() }
        } else {
            AnimatedVisibility(
                visible = showStill,
                modifier = Modifier.matchParentSize(),
                enter = EnterTransition.None,
                exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(STILL_FADE_MS)),
            ) {
                Box(Modifier.fillMaxSize().background(GlacierColors.Void)) { still() }
            }
        }
    }
}

private const val SURFACE_SETTLE_FRAMES = 2
private const val STILL_FADE_MS = 100
