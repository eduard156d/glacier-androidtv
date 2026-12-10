package io.github.glacier_jellyfin.androidtv.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import io.github.glacier_jellyfin.androidtv.core.data.media.MediaItem
import io.github.glacier_jellyfin.androidtv.core.designsystem.GlacierColors
import io.github.glacier_jellyfin.androidtv.core.designsystem.startGradient
import io.github.glacier_jellyfin.androidtv.ui.BackdropSlideshow
import io.github.glacier_jellyfin.androidtv.ui.RetryingImage
import io.github.glacier_jellyfin.androidtv.ui.artworkFill

/** Open on the original Spotlight image, then rotate through the title's or its parent's backdrops. */
internal fun MediaItem.spotlightBackdrops(failed: Set<String>): List<String> {
    val backdrops = backdropUrls.filterNot(failed::contains).ifEmpty { parentBackdropUrls.filterNot(failed::contains) }
    val first = backdropUrl?.takeUnless(failed::contains)
    return (listOfNotNull(first) + backdrops).distinct()
        .ifEmpty { listOfNotNull(thumbUrl, showThumbUrl).filterNot(failed::contains).take(1) }
}

@Composable
internal fun SpotlightArtwork(item: MediaItem) {
    var failed by remember(item.id) { mutableStateOf(emptySet<String>()) }
    val backdrops = remember(item, failed) { item.spotlightBackdrops(failed) }
    var visible by remember { mutableStateOf(true) }
    Box(
        Modifier.fillMaxSize().artworkFill().onGloballyPositioned { visible = !it.boundsInWindow().isEmpty },
    ) {
        if (backdrops.isNotEmpty()) {
            BackdropSlideshow(backdrops.first(), backdrops, paused = !visible, cropToFill = true) { failed += it }
        }
        if (backdrops.isEmpty()) {
            item.posterUrl?.takeUnless(failed::contains)?.let { poster ->
                RetryingImage(
                    model = poster,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.Center,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 112.dp)
                        .fillMaxHeight(0.76f).aspectRatio(2f / 3f),
                    onFailure = { failed += poster },
                )
            }
        }
    }
}

/** The original Spotlight overlays stay in place as the pictures crossfade beneath them. */
@Composable
internal fun BoxScope.SpotlightGradients() {
    Box(
        Modifier.fillMaxSize()
            .startGradient(0f to Color(0xF50A1420), 0.38f to Color(0xC20A1420), 0.72f to Color(0x1A0A1420)),
    )
    Box(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(260.dp)
            .background(Brush.verticalGradient(listOf(Color.Transparent, GlacierColors.Void))),
    )
}
