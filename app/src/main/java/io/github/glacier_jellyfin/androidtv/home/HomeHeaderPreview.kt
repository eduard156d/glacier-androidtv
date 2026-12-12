package io.github.glacier_jellyfin.androidtv.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import io.github.glacier_jellyfin.androidtv.R
import io.github.glacier_jellyfin.androidtv.core.data.media.HomeRecommendation
import io.github.glacier_jellyfin.androidtv.core.data.media.ItemKind
import io.github.glacier_jellyfin.androidtv.core.data.media.MediaItem
import io.github.glacier_jellyfin.androidtv.core.data.settings.HomeRow
import io.github.glacier_jellyfin.androidtv.core.designsystem.ActionButton
import io.github.glacier_jellyfin.androidtv.core.designsystem.GlacierColors
import io.github.glacier_jellyfin.androidtv.core.designsystem.GlacierText
import io.github.glacier_jellyfin.androidtv.library.libraryTitle
import io.github.glacier_jellyfin.androidtv.ui.BackdropSlideshow
import io.github.glacier_jellyfin.androidtv.ui.FactsRow
import io.github.glacier_jellyfin.androidtv.ui.RetryingImage
import io.github.glacier_jellyfin.androidtv.ui.yearText

/** Navigation keys are saved by the home screen. Resolve them against the current content on return. */
internal sealed interface HomeHeaderPreview {
    val row: String

    data class Title(override val row: String, val item: MediaItem) : HomeHeaderPreview

    class Card(
        override val row: String,
        val title: String,
        val subtitle: String?,
        val image: String? = null,
        val media: MediaItem? = null,
        val cover: String? = null,
        val open: () -> Unit,
    ) : HomeHeaderPreview
}

internal val HomeRecommendation.rowKey: String get() = "${block.name}-$id"

@Composable
internal fun rememberHomePreviews(
    state: HomeState,
    recommendations: Map<HomeRow, List<HomeRecommendation>>,
    viewModel: HomeViewModel,
): Map<String, HomeHeaderPreview> {
    val content = state.content ?: return emptyMap()
    val songsTitle = stringResource(R.string.home_favorite_songs)
    val libraryNames = content.libraries.map { libraryTitle(it, content.libraries) }
    return remember(content, state.activity, recommendations, libraryNames, songsTitle, viewModel) {
        buildMap {
            fun title(
                row: String,
                key: String,
                item: MediaItem,
            ) {
                this[key] = when (item.kind) {
                    ItemKind.Album,
                    ItemKind.Artist,
                    ItemKind.Collection,
                    ItemKind.Playlist,
                    -> {
                        HomeHeaderPreview.Card(row, item.title, item.parentTitle, media = item) {
                            viewModel.openDetails(item)
                        }
                    }

                    else -> HomeHeaderPreview.Title(row, item)
                }
            }
            content.continueWatching.forEach { title("continue", "continue-${it.id}", it) }
            content.favorites.forEach { title("favorites", "favorites-${it.id}", it) }
            content.latest.forEach { (library, titles) ->
                val row = "latest-${library.id}"
                titles.forEach { title(row, "$row-${it.id}", it) }
            }
            recommendations.values.flatten().forEach { recommendation ->
                val row = recommendation.rowKey
                recommendation.movies.forEach { title(row, "$row-${it.id}", it) }
            }
            content.recentAlbums.forEach { title("recent-albums", "recent-${it.id}", it) }
            content.recordings.forEach { title("recordings", "recording-${it.id}", it) }
            state.activity.forEach { entry ->
                val key = "activity-${entry.key}"
                if (entry.seriesId == null) {
                    title("activity", key, entry.item)
                } else {
                    this[key] = HomeHeaderPreview.Card(
                        "activity",
                        entry.seriesTitle ?: entry.item.title,
                        entry.item.title,
                        media = entry.item,
                    ) { viewModel.openActivity(entry) }
                }
            }
            content.libraries.forEachIndexed { index, library ->
                this["library-${library.id}"] = HomeHeaderPreview.Card(
                    "libraries",
                    libraryNames[index],
                    null,
                    image = library.imageUrl,
                ) { viewModel.openLibrary(library) }
            }
            content.favoriteSongs.forEach { track ->
                this["favorite-${track.id}"] = HomeHeaderPreview.Card(
                    "favorite-songs",
                    track.title,
                    track.artist,
                    cover = track.coverUrl,
                ) { viewModel.playFavorite(track, songsTitle) }
            }
            content.liveChannels.forEach { channel ->
                this["live-channel-${channel.id}"] = HomeHeaderPreview.Card(
                    "live-channels",
                    channel.name,
                    channel.now?.title,
                    channel.now?.imageUrl,
                    cover = channel.logoUrl,
                ) { viewModel.playChannel(channel) }
                channel.now?.let { program ->
                    this["live-now-${channel.id}"] = HomeHeaderPreview.Card(
                        "live-now",
                        program.title,
                        channel.name,
                        program.imageUrl,
                        cover = channel.logoUrl,
                    ) { viewModel.playChannel(channel) }
                }
            }
        }
    }
}

@Composable
internal fun HomeCardHeader(
    card: HomeHeaderPreview.Card,
    height: Dp,
    showActions: Boolean,
    playFocus: FocusRequester,
    modifier: Modifier = Modifier,
    buttonModifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth().height(height).clipToBounds()) {
        if (card.media != null) {
            key(card.media.id) { SpotlightArtwork(card.media) }
        } else {
            BackdropSlideshow(url = card.image, urls = emptyList(), paused = false, cropToFill = true)
            if (card.image == null && card.cover != null) {
                RetryingImage(
                    model = card.cover,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.Center,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 112.dp)
                        .fillMaxHeight(0.7f).aspectRatio(1f),
                )
            }
        }
        SpotlightGradients()
        HomeHeaderContent(
            title = card.title,
            actions = {
                if (showActions) {
                    ActionButton(
                        onClick = card.open,
                        label = stringResource(R.string.photo_open),
                        primary = true,
                        modifier = Modifier.focusRequester(playFocus).then(buttonModifier),
                    )
                }
            },
        ) { titleWraps ->
            card.subtitle?.let {
                Text(
                    it,
                    style = GlacierText.body(23),
                    color = GlacierColors.Mist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            card.media?.let { FactsRow(it, listOfNotNull(yearText(it), it.genres.firstOrNull())) }
            HomeOverview(card.media?.overview, showActions, titleWraps)
        }
    }
}
