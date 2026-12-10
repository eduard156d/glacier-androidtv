package io.github.glacier_jellyfin.androidtv.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.glacier_jellyfin.androidtv.R
import io.github.glacier_jellyfin.androidtv.core.data.media.ItemKind
import io.github.glacier_jellyfin.androidtv.core.data.media.MediaItem
import io.github.glacier_jellyfin.androidtv.core.designsystem.ActionButton
import io.github.glacier_jellyfin.androidtv.core.designsystem.GlacierColors
import io.github.glacier_jellyfin.androidtv.core.designsystem.GlacierIcons
import io.github.glacier_jellyfin.androidtv.core.designsystem.GlacierText
import io.github.glacier_jellyfin.androidtv.core.designsystem.LocalAccent
import io.github.glacier_jellyfin.androidtv.core.designsystem.LocalReduceMotion
import io.github.glacier_jellyfin.androidtv.core.designsystem.endKey
import io.github.glacier_jellyfin.androidtv.core.designsystem.startKey
import io.github.glacier_jellyfin.androidtv.ui.FactsRow
import io.github.glacier_jellyfin.androidtv.ui.ProgressBar
import io.github.glacier_jellyfin.androidtv.ui.episodeText
import io.github.glacier_jellyfin.androidtv.ui.runtimeText
import io.github.glacier_jellyfin.androidtv.ui.yearText

/** Width of the header's title column in dp, used for both measurement and layout. */
private const val INFO_WIDTH = 900

@Composable
internal fun HomeHeaderContent(
    title: String,
    actions: @Composable () -> Unit,
    details: @Composable ColumnScope.(titleWraps: Boolean) -> Unit,
) {
    val titleStyle = GlacierText.display(76)
        .copy(lineHeight = 78.sp, shadow = Shadow(Color(0x99000000), blurRadius = 30f))
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    // Measure up front so the first frame already reserves the right amount of room for the overview.
    val titleWraps = remember(title, titleStyle, measurer, density, layoutDirection) {
        measurer.measure(
            text = title,
            style = titleStyle,
            overflow = TextOverflow.Ellipsis,
            maxLines = 2,
            constraints = Constraints(maxWidth = with(density) { INFO_WIDTH.dp.roundToPx() }),
            layoutDirection = layoutDirection,
            density = density,
        ).lineCount > 1
    }
    Column(
        Modifier.fillMaxHeight().padding(start = 80.dp, top = 124.dp, bottom = 36.dp).width(INFO_WIDTH.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Anchor the title below the navigation. Only the space below the metadata changes with focus.
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                title,
                style = titleStyle,
                color = GlacierColors.Ice,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            details(titleWraps)
        }
        actions()
    }
}

@Composable
internal fun ColumnScope.HomeOverview(
    text: String?,
    showActions: Boolean,
    titleWraps: Boolean,
) {
    if (text.isNullOrBlank()) return
    Text(
        text,
        style = GlacierText.body(21).copy(lineHeight = 34.sp),
        color = GlacierColors.Ice,
        maxLines = when {
            !showActions -> Int.MAX_VALUE
            titleWraps -> 2
            else -> 3
        },
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.width(820.dp).weight(1f, fill = false),
    )
}

/**
 * The home screen's hero ("Spotlight"): backdrop, title, facts, actions and position dots.
 * Left on "Play" and Right on the favorite button move to the previous and next title;
 * coming into it from elsewhere always lands on "Play".
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun Spotlight(
    items: List<MediaItem>,
    index: Int,
    onSelect: (Int) -> Unit,
    onPlay: (MediaItem) -> Unit,
    onInfo: (MediaItem) -> Unit,
    onFavorite: (MediaItem) -> Unit,
    playFocus: FocusRequester,
    height: Dp,
    modifier: Modifier = Modifier,
    /** Time to the next title as 0..1, shown in the active dot; null while it does not move on. */
    progress: () -> Float? = { null },
    /** Lets the screen find a button again (keys "play", "info", "favorite"). */
    buttonModifier: (String) -> Modifier = { Modifier },
    showActions: Boolean = true,
) {
    val item = items.getOrNull(index) ?: return
    val direction = LocalLayoutDirection.current
    fun step(by: Int) = Modifier.onPreviewKeyEvent { event ->
        val key = if (by < 0) direction.startKey else direction.endKey
        if (items.size < 2 || event.key != key) return@onPreviewKeyEvent false
        if (event.type == KeyEventType.KeyDown) onSelect((index + by).mod(items.size))
        true
    }
    val focusGroup = if (showActions) {
        Modifier.focusProperties { onEnter = { playFocus.requestFocus() } }.focusGroup()
    } else {
        Modifier
    }
    // Clipped: the Ken Burns zoom would otherwise spill over the first row.
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clipToBounds()
            .then(focusGroup),
    ) {
        val artTransition = updateTransition(item, label = "spotlight-artwork")
        val fadeMillis = if (LocalReduceMotion.current) 0 else 600
        artTransition.Crossfade(animationSpec = tween(fadeMillis), contentKey = { it.id }) { shown ->
            SpotlightArtwork(shown)
        }
        SpotlightGradients()
        SpotlightInfo(
            item = item,
            onPlay = { onPlay(item) },
            onInfo = { onInfo(item) },
            onFavorite = { onFavorite(item) },
            playFocus = playFocus,
            showActions = showActions,
            buttonModifier = { key ->
                when (key) {
                    "play" -> step(-1)
                    "favorite" -> step(1)
                    else -> Modifier
                }.then(buttonModifier(key))
            },
        )
        if (items.size > 1 && showActions) {
            Row(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 80.dp, bottom = 54.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items.indices.forEach { i -> Dot(active = i == index, progress = progress) }
            }
        }
    }
}

@Composable
private fun SpotlightInfo(
    item: MediaItem,
    onPlay: () -> Unit,
    onInfo: () -> Unit,
    onFavorite: () -> Unit,
    playFocus: FocusRequester,
    buttonModifier: (String) -> Modifier,
    showActions: Boolean,
) {
    val isEpisode = item.kind == ItemKind.Episode
    HomeHeaderContent(
        title = if (isEpisode) item.parentTitle ?: item.title else item.title,
        actions = {
            if (showActions) SpotlightActions(item, onPlay, onInfo, onFavorite, playFocus, buttonModifier)
        },
    ) { titleWraps ->
        if (isEpisode) {
            val episode = episodeText(item)
            Text(
                listOfNotNull(episode, item.title).joinToString(" · "),
                style = GlacierText.body(24, FontWeight.SemiBold),
                color = GlacierColors.Ice,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FactsRow(
            item,
            listOfNotNull(
                yearText(item),
                item.runtimeMinutes?.takeIf { it > 0 }?.let { runtimeText(it) },
                item.genres.firstOrNull(),
            ),
        )
        item.progress?.let { progress ->
            Column(Modifier.width(520.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                ProgressBar(progress, Modifier.height(6.dp))
                item.remainingMinutes?.let {
                    Text(
                        stringResource(R.string.minutes_left, it),
                        style = GlacierText.body(17),
                        color = GlacierColors.Mist,
                    )
                }
            }
        }
        HomeOverview(item.overview, showActions, titleWraps)
    }
}

@Composable
private fun SpotlightActions(
    item: MediaItem,
    onPlay: () -> Unit,
    onInfo: () -> Unit,
    onFavorite: () -> Unit,
    playFocus: FocusRequester,
    buttonModifier: (String) -> Modifier,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        val season = item.seasonNumber
        val episode = item.episodeNumber
        val playLabel = when {
            item.progress == null -> stringResource(R.string.hero_play)

            item.kind == ItemKind.Episode && season != null && episode != null -> stringResource(
                R.string.hero_resume_episode,
                season,
                episode,
            )

            else -> stringResource(R.string.hero_resume)
        }
        ActionButton(
            onClick = onPlay,
            label = playLabel,
            icon = GlacierIcons.Play,
            primary = true,
            modifier = Modifier.focusRequester(playFocus).then(buttonModifier("play")),
        )
        ActionButton(
            onClick = onInfo,
            label = stringResource(R.string.hero_more_info),
            modifier = buttonModifier("info"),
        )
        ActionButton(
            onClick = onFavorite,
            icon = if (item.isFavorite) GlacierIcons.HeartFilled else GlacierIcons.Heart,
            on = item.isFavorite,
            contentDescription = stringResource(
                if (item.isFavorite) R.string.action_unfavorite else R.string.action_favorite,
            ),
            modifier = buttonModifier("favorite"),
        )
    }
}

/**
 * Position dot; the active one is a wide pill. While the spotlight moves on by
 * itself the accent fills it as the time to the next title runs down.
 */
@Composable
private fun Dot(active: Boolean, progress: () -> Float?) {
    val accent = LocalAccent.current.main
    val width by animateDpAsState(if (active) 34.dp else 12.dp, label = "dot")
    Box(
        Modifier
            .height(26.dp)
            .width(width)
            // Drawn, not composed: the fill changes every frame.
            .drawBehind {
                val bar = Size(size.width, 12.dp.toPx())
                val top = Offset(0f, (size.height - bar.height) / 2)
                val radius = CornerRadius(bar.height / 2)
                val filled = if (active) progress() else null
                val track = when {
                    !active -> Color(0x4DE8F4F7)
                    filled != null -> accent.copy(alpha = 0.3f)
                    else -> accent
                }
                drawRoundRect(track, top, bar, radius)
                if (filled != null && filled > 0f) {
                    // A plain bar cut to the pill: a narrow round rect of its own would bulge out.
                    val pill = Path().apply { addRoundRect(RoundRect(Rect(top, bar), radius)) }
                    // From the start edge: the right one in a right-to-left layout.
                    val fill = bar.width * filled.coerceIn(0f, 1f)
                    val from = if (layoutDirection == LayoutDirection.Rtl) bar.width - fill else 0f
                    clipPath(pill) { drawRect(accent, Offset(from, top.y), Size(fill, bar.height)) }
                }
            },
    )
}
