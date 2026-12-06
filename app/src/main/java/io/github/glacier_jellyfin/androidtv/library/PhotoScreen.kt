package io.github.glacier_jellyfin.androidtv.library

import android.content.Context
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.size.Size
import io.github.glacier_jellyfin.androidtv.R
import io.github.glacier_jellyfin.androidtv.core.data.media.FolderMedia
import io.github.glacier_jellyfin.androidtv.core.data.media.MediaPhoto
import io.github.glacier_jellyfin.androidtv.core.designsystem.GlacierColors
import io.github.glacier_jellyfin.androidtv.core.designsystem.GlacierIcons
import io.github.glacier_jellyfin.androidtv.core.designsystem.GlacierText
import io.github.glacier_jellyfin.androidtv.core.designsystem.KeyCap
import io.github.glacier_jellyfin.androidtv.core.designsystem.KeyHint
import io.github.glacier_jellyfin.androidtv.core.designsystem.LeftToRight
import io.github.glacier_jellyfin.androidtv.core.designsystem.LocalAccent
import io.github.glacier_jellyfin.androidtv.core.designsystem.LocalReduceMotion
import io.github.glacier_jellyfin.androidtv.core.designsystem.OptionsPanel
import io.github.glacier_jellyfin.androidtv.core.designsystem.PillButton
import io.github.glacier_jellyfin.androidtv.core.designsystem.PillShape
import io.github.glacier_jellyfin.androidtv.core.designsystem.SpinningDiamond
import io.github.glacier_jellyfin.androidtv.core.designsystem.blockKeysWhile
import io.github.glacier_jellyfin.androidtv.core.designsystem.endKey
import io.github.glacier_jellyfin.androidtv.core.designsystem.startKey
import io.github.glacier_jellyfin.androidtv.core.log.Log
import io.github.glacier_jellyfin.androidtv.core.log.ignoreErrors
import io.github.glacier_jellyfin.androidtv.core.player.BackdropGeometry
import io.github.glacier_jellyfin.androidtv.player.ControlButton
import io.github.glacier_jellyfin.androidtv.ui.BlurHashCache
import io.github.glacier_jellyfin.androidtv.ui.CollectEvents
import io.github.glacier_jellyfin.androidtv.ui.PAGE_EDGE
import io.github.glacier_jellyfin.androidtv.ui.UiEvent
import io.github.glacier_jellyfin.androidtv.ui.blurHashComponents
import io.github.glacier_jellyfin.androidtv.ui.blurHashSize
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A folder's photos and videos full screen, in the folder page's order. A video plays right here.
 * Left and right browse. OK starts a slideshow on a photo and toggles playback for a video or slideshow.
 * The options open the full player at the video's current position. Down opens the controls for either type of media.
 * The Info and Menu buttons also work as remote keys. Back closes a panel first, then the controls.
 * Holding OK opens the existing options, including deletion with confirmation when the server allows it.
 * A deleted item leaves at once and the viewer stays at the same place, and the screen goes back when none is left.
 * The location and date stay visible without a scrim until the controls open. The keys show as key caps for a
 * few seconds when the viewer opens and again on Up. A line along the
 * bottom edge shows how far a video has played, or a photo's time in the slideshow. Browsing to a photo that is not
 * loaded yet shows its BlurHash with a loader until the photo is sharp (its blurred thumbnail when it has none). The
 * next photos in the browsing direction, and the one behind, load ahead. With "Blurred
 * background" on (Settings) a photo has a blurred, dimmed copy of itself behind it instead of black bars; a portrait
 * video gets that from the player, which blurs the same decode into the frame.
 */
@Composable
fun PhotoScreen(
    onNavigate: (UiEvent.Navigate) -> Unit,
    onBack: () -> Unit,
    viewModel: PhotoViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val video by viewModel.video.collectAsStateWithLifecycle()
    val info by viewModel.info.collectAsStateWithLifecycle()
    val blurred by viewModel.blurredBackground.collectAsStateWithLifecycle()
    CollectEvents(viewModel.events, onNavigate)
    // The last photo or video was deleted: nothing is left to show.
    LaunchedEffect(state.closed) { if (state.closed) onBack() }
    // Restore playback on return from the full player and pause when the viewer leaves the foreground.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onStop() }
    val reduceMotion = LocalReduceMotion.current
    val focus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val infoFocus = remember { FocusRequester() }
    val menuFocus = remember { FocusRequester() }
    var restoreFocus by remember { mutableStateOf(playFocus) }
    var controlsOpen by remember { mutableStateOf(false) }
    val modalOpen = info != null || state.menu != null
    val item = state.current
    val playing = if (item is FolderMedia.Video) video.playing else state.slideshowRunning
    val controlsVisible = controlsOpen && item != null && !modalOpen
    val listedLocation = state.photoLocation
    val location = listedLocation?.name ?: state.photoPlace?.name
        ?: listedLocation?.let { locationText(it.latitude, it.longitude) }
    val date = longTakenText(item?.date)
    val attributed = listedLocation?.name == null && state.photoPlace?.fromOpenStreetMap == true
    val direction = LocalLayoutDirection.current
    BackHandler(enabled = controlsVisible) { controlsOpen = false }
    LaunchedEffect(controlsVisible, modalOpen) {
        if (!modalOpen) {
            withFrameNanos { }
            ignoreErrors { (if (controlsVisible) restoreFocus else focus).requestFocus() }
        }
    }
    // A slideshow or a video runs on its own: the TV must not dim or start its screensaver meanwhile.
    val view = LocalView.current
    val running = state.slideshowRunning || video.player != null
    DisposableEffect(running) {
        view.keepScreenOn = running
        onDispose { view.keepScreenOn = false }
    }
    val context = LocalContext.current
    val shownIndex = state.index
    // Holding OK opened the options: the release that follows must not also be an OK.
    var heldOk by remember { mutableStateOf(false) }
    // The photo whose picture failed to load, so OK retries it; and the last photo that was sharp, which stays dimmed
    // behind a photo that has neither its thumbnail nor itself yet.
    var failedId by remember { mutableStateOf<UUID?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var lastSharp by remember { mutableStateOf<MediaPhoto?>(null) }
    var overlayKey by remember { mutableIntStateOf(0) }
    var overlay by remember { mutableStateOf(true) }
    LaunchedEffect(overlayKey, item?.id, state.slideshow) {
        overlay = true
        delay(if (state.slideshowRunning) SLIDESHOW_OVERLAY_MS else OVERLAY_MS)
        overlay = false
    }
    // The key caps show when the viewer opens and again on Up.
    var hintKey by remember { mutableIntStateOf(0) }
    var hints by remember { mutableStateOf(true) }
    // The time counts from the first photo or video on screen, not from the loader before it.
    val hasItem = item != null
    LaunchedEffect(hintKey, hasItem, state.slideshow) {
        if (!hasItem) return@LaunchedEffect
        hints = true
        delay(HINTS_MS)
        hints = false
    }
    // The neighbours load ahead, most in the browsing direction, so browsing does not wait for them: the photo, and
    // its placeholder (decoded now, or the thumbnail when it has no usable BlurHash).
    LaunchedEffect(state.media, state.index) {
        val loader = SingletonImageLoader.get(context)
        val step = if (state.forward) 1 else -1
        val indices = (1..PRELOAD_AHEAD).map { state.index + step * it } +
            (1..PRELOAD_BEHIND).map { state.index - step * it }
        indices.mapNotNull { state.media.getOrNull(it) as? FolderMedia.Photo }.forEach {
            val photo = it.photo
            loader.enqueue(photo.fullImageRequest(context))
            if (!photo.hasPlaceholder()) {
                loader.enqueue(photo.imageRequest(context, photo.thumbUrl).build())
            } else {
                withContext(Dispatchers.Default) { photo.placeholder() }
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            // The loader shows while no photo is there yet: only Back gets through.
            .blockKeysWhile(state.loading && state.current == null)
            .onPreviewKeyEvent { event ->
                // Without photos the keys belong to the retry button.
                // While the details or the options are open the keys belong to the panel.
                if (modalOpen || item == null) return@onPreviewKeyEvent false
                if (event.key == Key.Menu) {
                    if (event.type == KeyEventType.KeyUp) viewModel.showMenu(PhotoMenu.Options)
                    return@onPreviewKeyEvent true
                }
                if (event.key == Key.Info) {
                    if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
                        viewModel.openDetails()
                    }
                    return@onPreviewKeyEvent true
                }
                if (controlsVisible) {
                    when (event.key) {
                        Key.DirectionUp -> {
                            if (event.type == KeyEventType.KeyUp) controlsOpen = false
                        }

                        Key.DirectionDown -> Unit

                        Key.MediaPlayPause -> {
                            if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
                                viewModel.playPause()
                            }
                        }

                        else -> return@onPreviewKeyEvent false
                    }
                    return@onPreviewKeyEvent true
                }
                val isOk = event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter
                if (isOk) {
                    // Holding OK repeats the key: the first repeat opens the options, the release does nothing.
                    // OK acts on release so holding the key opens options without toggling playback.
                    val native = event.nativeKeyEvent
                    when (event.type) {
                        KeyEventType.KeyDown -> {
                            if (native.repeatCount == 0) heldOk = false
                            if (native.repeatCount == 1) {
                                heldOk = true
                                viewModel.showMenu(PhotoMenu.Options)
                            }
                        }

                        KeyEventType.KeyUp -> {
                            if (!heldOk) {
                                // On a photo that did not load OK tries again.
                                if (failedId != null && failedId == state.current?.id) {
                                    failedId = null
                                    retry++
                                } else {
                                    viewModel.playPause()
                                }
                            }
                            heldOk = false
                        }
                    }
                    overlayKey++
                    return@onPreviewKeyEvent true
                }
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    direction.startKey -> viewModel.previous()

                    direction.endKey -> viewModel.next()

                    Key.MediaPlayPause -> {
                        if (event.nativeKeyEvent.repeatCount == 0) viewModel.playPause()
                    }

                    Key.DirectionDown -> {
                        restoreFocus = playFocus
                        controlsOpen = true
                    }

                    // Up brings the key caps back.
                    Key.DirectionUp -> hintKey++

                    else -> return@onPreviewKeyEvent false
                }
                overlayKey++
                true
            }
            .focusable(),
    ) {
        val current = state.current
        // Photos keep a backdrop behind their transitions. Videos draw theirs with the still and then with each frame.
        if (blurred) {
            Crossfade(
                targetState = (current as? FolderMedia.Photo)?.takeIf { it.liveClip == null }?.photo,
                animationSpec = tween(if (reduceMotion) FADE_MS else BROWSE_MS),
                label = "backdrop",
            ) { photo ->
                if (photo != null) BlurredImageBackdrop(rememberFullPhotoModel(photo))
            }
        }
        when {
            state.loading && current == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                SpinningDiamond(110)
            }

            state.failed -> Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            ) {
                Text(stringResource(R.string.photo_error), style = GlacierText.display(30), color = GlacierColors.Ice)
                PillButton(stringResource(R.string.action_retry), onClick = viewModel::load, primary = true)
            }

            item != null -> AnimatedContent(
                targetState = item,
                contentKey = { it.id },
                transitionSpec = {
                    when {
                        reduceMotion -> fadeIn(tween(FADE_MS)) togetherWith fadeOut(tween(FADE_MS))

                        // The slideshow blends slowly, the new picture settling from a little larger.
                        state.slideshowRunning -> {
                            val enter = fadeIn(tween(SLIDESHOW_MS)) + scaleIn(tween(SLIDESHOW_MS), initialScale = 1.06f)
                            enter togetherWith fadeOut(tween(SLIDESHOW_MS))
                        }

                        // Browsing slides the picture in from the side it comes from.
                        else -> {
                            val side = if (state.forward) 1 else -1
                            val enter = slideInHorizontally(tween(BROWSE_MS)) { it / 5 * side } +
                                fadeIn(tween(BROWSE_MS))
                            val exit = slideOutHorizontally(tween(BROWSE_MS)) { -it / 5 * side } +
                                fadeOut(tween(BROWSE_MS))
                            enter togetherWith exit
                        }
                    }
                },
                label = "photo",
            ) {
                when (it) {
                    is FolderMedia.Photo -> key(retry) {
                        val still: @Composable () -> Unit = {
                            PhotoImage(
                                photo = it.photo,
                                previous = lastSharp,
                                reduceMotion = reduceMotion,
                                onSharp = { photo -> lastSharp = photo },
                                onFailed = { failed ->
                                    if (failed) {
                                        failedId = it.id
                                    } else if (failedId == it.id) {
                                        failedId = null
                                    }
                                },
                            )
                        }
                        val clip = it.liveClip
                        if (clip == null) {
                            still()
                        } else {
                            val player = if (video.id == clip.id && video.playing) video.player else null
                            InlineVideoFrame(player, ContentScale.Fit, keepStillComposed = true) {
                                if (blurred) BlurredImageBackdrop(rememberFullPhotoModel(it.photo))
                                still()
                            }
                        }
                    }

                    is FolderMedia.Video -> {
                        val selected = video.takeIf { state -> state.id == it.id }
                        val source = selected?.source?.file?.video ?: it.previewSource
                        val blur = wantsBlurredBackdrop(source, blurred)
                        InlineVideoFrame(player = selected?.player, contentScale = ContentScale.Fit) {
                            VideoStill(it, playing = selected?.player != null, blurred = blur)
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !modalOpen && (controlsVisible || location != null || date != null),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (controlsVisible) {
                            Modifier.background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD905090F))))
                        } else {
                            Modifier
                        },
                    )
                    .padding(start = PAGE_EDGE.dp, end = PAGE_EDGE.dp, top = 120.dp, bottom = 56.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                location?.let {
                    Text(
                        it,
                        modifier = Modifier.fillMaxWidth(if (hints && !controlsVisible) 0.48f else 1f),
                        style = GlacierText.display(34).copy(shadow = CaptionShadow),
                        color = GlacierColors.Ice,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                date?.let {
                    Text(it, style = GlacierText.body(21).copy(shadow = CaptionShadow), color = GlacierColors.Ice)
                }
                if (attributed) OpenStreetMapAttribution()
                if (controlsVisible) {
                    ViewerControls(
                        state = state,
                        playing = playing,
                        playFocus = playFocus,
                        infoFocus = infoFocus,
                        menuFocus = menuFocus,
                        onPrevious = viewModel::previous,
                        onNext = viewModel::next,
                        onPlayPause = viewModel::playPause,
                        onInfo = {
                            restoreFocus = infoFocus
                            viewModel.openDetails()
                        },
                        onMenu = {
                            restoreFocus = menuFocus
                            viewModel.showMenu(PhotoMenu.Options)
                        },
                    )
                }
            }
        }

        // The hints use text shadows so the picture stays unobscured while browsing.
        AnimatedVisibility(
            visible = hints && item != null && !modalOpen && !controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).fillMaxWidth(),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(end = PAGE_EDGE.dp, top = 90.dp, bottom = 56.dp),
                contentAlignment = Alignment.BottomEnd,
            ) {
                ViewerHints(state, playing)
            }
        }

        // Where in the folder this is, small in the top corner.
        AnimatedVisibility(
            visible = (overlay || controlsVisible) && state.media.size > 1 && !modalOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = PAGE_EDGE.dp),
        ) {
            // "3 / 7" reads left to right in every language.
            LeftToRight {
                Text(
                    stringResource(R.string.photo_position, shownIndex + 1, state.media.size),
                    style = GlacierText.body(18, FontWeight.SemiBold),
                    color = GlacierColors.Ice,
                    modifier = Modifier
                        .overlayPill()
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                )
            }
        }

        // Along the bottom edge: how far a video has played, or the slideshow's time for a photo.
        when {
            current is FolderMedia.Video && video.player != null -> Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(video.progress)
                    .height(SLIDE_PROGRESS_HEIGHT.dp)
                    .background(LocalAccent.current.main),
            )

            state.slideshowRunning && current is FolderMedia.Photo ->
                SlideProgress(
                    key = state.index,
                    durationMs = state.slideMs,
                    remainingMs = state.slideRemainingMs ?: state.slideMs,
                    modifier = Modifier.align(Alignment.BottomStart),
                )
        }

        current?.let { PhotoMenuHost(it, state.menu, viewModel) }

        info?.let {
            PhotoInfoPanel(
                it,
                video,
                viewModel::transcodeStatus,
                place = state.photoPlace ?: it.place,
                onDismiss = viewModel::closeDetails,
            )
        }
    }
}

@Composable
private fun ViewerControls(
    state: PhotoState,
    playing: Boolean,
    playFocus: FocusRequester,
    infoFocus: FocusRequester,
    menuFocus: FocusRequester,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPlayPause: () -> Unit,
    onInfo: () -> Unit,
    onMenu: () -> Unit,
) {
    Row(
        Modifier
            .padding(top = 8.dp)
            .focusProperties { onExit = { cancelFocusChange() } }
            .focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LeftToRight {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.index > 0) {
                    ControlButton(GlacierIcons.SkipBack, stringResource(R.string.photo_previous), onClick = {
                        if (state.index == 1) playFocus.requestFocus()
                        onPrevious()
                    })
                }
                ControlButton(
                    if (playing) GlacierIcons.Pause else GlacierIcons.Play,
                    stringResource(state.playPauseLabel(playing)),
                    onClick = onPlayPause,
                    modifier = Modifier.focusRequester(playFocus),
                    big = true,
                )
                if (state.index < state.media.lastIndex) {
                    ControlButton(GlacierIcons.SkipForward, stringResource(R.string.photo_next), onClick = {
                        if (state.index == state.media.lastIndex - 1) playFocus.requestFocus()
                        onNext()
                    })
                }
            }
        }
        ControlButton(
            GlacierIcons.Info,
            stringResource(R.string.player_info),
            onInfo,
            Modifier.focusRequester(infoFocus),
        )
        ControlButton(
            GlacierIcons.More,
            stringResource(R.string.photo_hint_options),
            onMenu,
            Modifier.focusRequester(menuFocus),
        )
    }
}

private fun PhotoState.playPauseLabel(playing: Boolean): Int = when {
    slideshowRunning -> R.string.photo_slideshow_pause
    slideshow == PhotoSlideshow.Paused -> R.string.photo_slideshow_resume
    current !is FolderMedia.Video -> R.string.photo_slideshow_start
    playing -> R.string.player_pause
    else -> R.string.player_play
}

private val CaptionShadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 2f), 8f)

/** A line filling over the remaining display time of the current photo. */
@Composable
private fun SlideProgress(
    key: Int,
    durationMs: Long,
    remainingMs: Long,
    modifier: Modifier,
) {
    val progress = remember(key, durationMs, remainingMs) {
        Animatable((1f - remainingMs.toFloat() / durationMs).coerceIn(0f, 1f))
    }
    LaunchedEffect(progress) { progress.animateTo(1f, tween(remainingMs.toInt(), easing = LinearEasing)) }
    Box(
        modifier
            .fillMaxWidth(progress.value)
            .height(SLIDE_PROGRESS_HEIGHT.dp)
            .background(LocalAccent.current.main),
    )
}

/** A pill over the picture that reads on black bars and on bright photos alike: a dark, slightly lifted fill and an outline that shows next to black. */
private fun Modifier.overlayPill(): Modifier = this
    .clip(PillShape)
    .background(OverlayPillFill)
    .background(GlacierColors.GlassFill2)
    .border(PILL_BORDER.dp, GlacierColors.Ice.copy(alpha = PILL_BORDER_ALPHA), PillShape)

/**
 * What [menu] has open over the viewer for [item]: its options in a panel, or the question before deleting it.
 * Options: start the slideshow or play the video, the details, and delete when the server allows it.
 */
@Composable
private fun PhotoMenuHost(
    item: FolderMedia,
    menu: PhotoMenu?,
    viewModel: PhotoViewModel,
) {
    when (menu) {
        null -> Unit

        PhotoMenu.ConfirmDelete -> MediaDeleteDialog(
            item = item,
            onConfirm = viewModel::deleteCurrent,
            onDismiss = { viewModel.showMenu(null) },
        )

        PhotoMenu.Options -> {
            val first = remember { FocusRequester() }
            OptionsPanel(
                title = item.name,
                subtitle = longTakenText(item.date),
                onDismiss = { viewModel.showMenu(null) },
                first = first,
            ) {
                MediaOptionRows(item, first, inViewer = true) { action ->
                    when (action) {
                        MediaAction.OpenPhoto -> Unit

                        MediaAction.PlayInPlayer -> {
                            viewModel.showMenu(null)
                            viewModel.openInPlayer()
                        }

                        MediaAction.Slideshow -> {
                            viewModel.showMenu(null)
                            viewModel.startSlideshow()
                        }

                        MediaAction.Details -> {
                            viewModel.showMenu(null)
                            viewModel.openDetails()
                        }

                        MediaAction.Delete -> viewModel.showMenu(PhotoMenu.ConfirmDelete)
                    }
                }
            }
        }
    }
}

/** Whether the photo has a BlurHash that decodes and a shape to draw it in; otherwise its thumbnail stands in. */
private fun MediaPhoto.hasPlaceholder(): Boolean {
    // The oriented thumbnail can use the decoded image's shape. The server's BlurHash may still be sideways.
    if (livePhotoVideo.stillClockwiseTurn() != 0) return false
    val hash = blurHash ?: return false
    return aspectRatio != null && blurHashComponents(hash) != null
}

private fun MediaPhoto.fullImageRequest(context: Context): ImageRequest = imageRequest(context, fullUrl)
    .size(Size.ORIGINAL)
    .memoryCacheKey(fullUrl)
    .build()

@Composable
private fun rememberFullPhotoModel(photo: MediaPhoto): Any {
    val context = LocalContext.current
    return remember(context, photo) {
        if (photo.livePhotoVideo.stillClockwiseTurn() == 0) photo.fullUrl else photo.fullImageRequest(context)
    }
}

private fun MediaPhoto.placeholderSize(): Pair<Int, Int> = blurHashSize(aspectRatio ?: 1f)

/** The decoded placeholder if it is in the cache already; cheap, safe on the main thread. */
private fun MediaPhoto.cachedPlaceholder(): ImageBitmap? {
    val hash = blurHash ?: return null
    if (aspectRatio == null) return null
    val (w, h) = placeholderSize()
    return BlurHashCache.get(hash, w, h)
}

/** The placeholder, decoded now when it is not cached: call off the main thread. */
private fun MediaPhoto.placeholder(): ImageBitmap? {
    val hash = blurHash ?: return null
    if (aspectRatio == null) return null
    val (w, h) = placeholderSize()
    return BlurHashCache.decode(hash, w, h)
}

/**
 * The keys of the viewer as plain glyphs and labels: browse, OK, controls and the options (hold OK, or Menu).
 * The options' ring fills once as the row appears (at once with
 * "reduce motion"). The arrows are the physical keys and mirror with the layout like the browsing does.
 */
@Composable
private fun ViewerHints(state: PhotoState, playing: Boolean) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(HINT_GAP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!state.slideshowRunning) {
            HintItem(stringResource(R.string.photo_hint_browse)) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    HintIcon(GlacierIcons.ChevronLeft)
                    HintIcon(GlacierIcons.ChevronRight)
                }
            }
        }
        HintItem(stringResource(state.playPauseLabel(playing))) { OkGlyph() }
        HintItem(stringResource(R.string.photo_hint_controls)) { HintIcon(GlacierIcons.ChevronDown) }
        if (!state.slideshowRunning) HintItem(stringResource(R.string.photo_hint_options)) { OptionsRing() }
    }
}

/** A key's [glyph] and what it does; the soft shadow keeps the label readable on bright photos. */
@Composable
private fun HintItem(label: String, glyph: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        glyph()
        Text(label, style = hintStyle(FontWeight.Medium, HINT_TEXT_SP), color = GlacierColors.Ice)
    }
}

@Composable
private fun HintIcon(icon: ImageVector) =
    Icon(icon, contentDescription = null, tint = GlacierColors.Ice, modifier = Modifier.size(HINT_ICON.dp))

/** The OK key as bold small text. */
@Composable
private fun OkGlyph() = Text("OK", style = hintStyle(FontWeight.Bold, HINT_OK_SP), color = GlacierColors.Ice)

/** OK in a thin ring whose accent arc runs round once as it appears; the rest of the ring is a faint track. */
@Composable
private fun OptionsRing() {
    val accent = LocalAccent.current.main
    val reduceMotion = LocalReduceMotion.current
    val sweep = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) sweep.snapTo(1f) else sweep.animateTo(1f, tween(RING_MS, easing = FastOutSlowInEasing))
    }
    Box(
        Modifier
            .size(RING_SIZE.dp)
            .drawBehind {
                val stroke = RING_STROKE.dp.toPx()
                val inset = stroke / 2
                val arc = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                val at = Offset(inset, inset)
                drawArc(GlacierColors.Ice.copy(alpha = 0.28f), 0f, 360f, false, at, arc, style = Stroke(stroke))
                drawArc(
                    accent,
                    startAngle = -90f,
                    sweepAngle = 360f * sweep.value,
                    useCenter = false,
                    topLeft = at,
                    size = arc,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            },
        contentAlignment = Alignment.Center,
    ) { Text("OK", style = hintStyle(FontWeight.Bold, RING_OK_SP), color = GlacierColors.Ice) }
}

/** The hints' text: a soft dark shadow instead of a box behind it. */
@Composable
private fun hintStyle(weight: FontWeight, size: Int) = GlacierText.body(size, weight).copy(
    shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 2f), blurRadius = 8f),
)

private const val HINT_GAP = 34
private const val HINT_TEXT_SP = 20
private const val HINT_OK_SP = 17
private const val RING_OK_SP = 13
private const val HINT_ICON = 22
private const val RING_SIZE = 34
private const val RING_STROKE = 2
private const val RING_MS = 900

/**
 * The whole photo, as large as the screen allows. Until it is sharp its BlurHash shows with a loader, tiny and drawn
 * smoothed up over exactly the area the photo will fill. A photo without a usable BlurHash shows its thumbnail instead
 * (decoded tiny and drawn smoothed up, which blurs it on every Android version); when neither is there, [previous]
 * stays dimmed. A photo that is in the memory cache comes without any of it. A line and a retry hint show when it
 * does not load.
 */
@Composable
private fun PhotoImage(
    photo: MediaPhoto,
    previous: MediaPhoto?,
    reduceMotion: Boolean,
    onSharp: (MediaPhoto) -> Unit,
    onFailed: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val fullModel = rememberFullPhotoModel(photo)
    val fullKey = MemoryCache.Key(photo.fullUrl, (fullModel as? ImageRequest)?.memoryCacheKeyExtras.orEmpty())
    val thumbModel = remember(context, photo) {
        photo.imageRequest(context, photo.thumbUrl)
            .size(BLUR_PX, BLUR_PX)
            .memoryCacheKey("blur:${photo.thumbUrl}")
            .build()
    }
    val thumbKey = MemoryCache.Key("blur:${photo.thumbUrl}", thumbModel.memoryCacheKeyExtras)
    val cached = remember(fullKey) {
        SingletonImageLoader.get(context).memoryCache?.get(fullKey) != null
    }
    var loaded by remember(photo.id) { mutableStateOf(false) }
    var assumedCached by remember(photo.id) { mutableStateOf(cached) }
    var thumbnail by remember(photo.id) { mutableStateOf(false) }
    // The placeholder is decoded off the main thread; a neighbour decoded ahead is in the cache already.
    val hasPlaceholder = photo.hasPlaceholder()
    var placeholder by remember(photo.id) { mutableStateOf(if (hasPlaceholder) photo.cachedPlaceholder() else null) }
    LaunchedEffect(photo.id) {
        if (hasPlaceholder && placeholder == null) {
            placeholder = withContext(Dispatchers.Default) { photo.placeholder() }
        }
    }
    var failed by remember(photo.id) { mutableStateOf(false) }
    LaunchedEffect(failed) { onFailed(failed) }
    DisposableEffect(photo.id) { onDispose { onFailed(false) } }
    // A cache entry the picture then does not use must not leave a black screen without a loader.
    LaunchedEffect(photo.id) {
        if (assumedCached) {
            delay(CACHE_CLAIM_MS)
            if (!loaded) assumedCached = false
        }
    }
    val scope = rememberCoroutineScope()

    /** Removes a failed URL from the disk cache and the memory cache [memoryKey]. */
    fun dropCached(url: String, memoryKey: MemoryCache.Key) {
        val loader = SingletonImageLoader.get(context)
        loader.memoryCache?.remove(memoryKey)
        scope.launch(Dispatchers.IO) { loader.diskCache?.remove(url) }
    }
    val sharp = loaded || assumedCached
    val alpha by animateFloatAsState(
        if (sharp) 1f else 0f,
        tween(if (reduceMotion) FADE_MS else CROSSFADE_MS),
        label = "sharp",
    )
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (failed) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(stringResource(R.string.photo_error), style = GlacierText.body(21), color = GlacierColors.Mist)
                KeyHint(stringResource(R.string.action_retry)) { KeyCap("OK", strong = true) }
            }
        } else {
            // Under the sharp photo while it fades in.
            if (alpha < 1f) {
                if (!hasPlaceholder) {
                    if (!thumbnail && previous != null && previous.id != photo.id) {
                        AsyncImage(
                            model = rememberFullPhotoModel(previous),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            alpha = DIMMED_ALPHA,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    AsyncImage(
                        model = thumbModel,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        onSuccess = { thumbnail = true },
                        onError = { dropCached(photo.thumbUrl, thumbKey) },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    // Sized by the photo's shape, so it covers where the photo will be. The tiny bitmap's whole
                    // pixels round its shape a little, so it is stretched to the box instead of fitted into it.
                    placeholder?.let {
                        Image(
                            bitmap = it,
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            filterQuality = FilterQuality.Low,
                            modifier = Modifier.aspectRatio(photo.aspectRatio ?: 1f),
                        )
                    }
                }
            }
            if (!sharp) SpinningDiamond(LOADER_SIZE)
            AsyncImage(
                model = fullModel,
                contentDescription = photo.name,
                contentScale = ContentScale.Fit,
                onSuccess = {
                    loaded = true
                    onSharp(photo)
                },
                onError = { error ->
                    // A broken entry (an aborted transfer) must not poison the photo: the retry goes to the network.
                    Log.w(TAG, "Loading the photo ${photo.id} failed", error.result.throwable)
                    dropCached(photo.fullUrl, fullKey)
                    failed = true
                },
                modifier = Modifier.fillMaxSize().alpha(alpha),
            )
        }
    }
}

/**
 * A video's whole frame until it plays, with the same background as the video and a play sign before its stream opens.
 */
@Composable
private fun VideoStill(
    video: FolderMedia.Video,
    playing: Boolean,
    blurred: Boolean,
) {
    val accent = LocalAccent.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        VideoPreview(
            video = video,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = if (blurred) Modifier.aspectRatio(BackdropGeometry.FRAME_ASPECT) else Modifier.fillMaxSize(),
            blurred = blurred,
        )
        if (!playing) {
            Box(
                Modifier
                    .size(96.dp)
                    .clip(PillShape)
                    .background(accent.main),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    GlacierIcons.Play,
                    contentDescription = null,
                    tint = GlacierColors.Void,
                    modifier = Modifier.size(36.dp),
                )
            }
        }
    }
}

/** Transitions: browsing by hand, the slideshow's slow blend, and a plain fade with "reduce motion". */
private const val BROWSE_MS = 350
private const val SLIDESHOW_MS = 1_200
private const val FADE_MS = 300

/** "Tuesday, 22 July 2025 · 08:00" in the app language: when a photo or video was taken, in full. */
@Composable
internal fun longTakenText(date: LocalDateTime?): String? {
    date ?: return null
    val locale = LocalLocale.current.platformLocale
    val day = date.format(
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMMyyyy"), locale),
    )
    val time = date.format(
        DateTimeFormatter.ofPattern(
            DateFormat.getBestDateTimePattern(
                locale,
                if (DateFormat.is24HourFormat(LocalContext.current)) "Hm" else "hma",
            ),
            locale,
        ),
    )
    return "$day · $time"
}

private const val TAG = "Photos"

/** The blurred thumbnail of a photo without a BlurHash: decoded to this many pixels on its long side, then drawn up. */
private const val BLUR_PX = 48

/** How many photos ahead in the browsing direction, and behind it, load before they are asked for. */
private const val PRELOAD_AHEAD = 3
private const val PRELOAD_BEHIND = 1
private const val CROSSFADE_MS = 250
private val OverlayPillFill = Color(0xE60F1A24)
private const val PILL_BORDER = 1.5f
private const val PILL_BORDER_ALPHA = 0.35f
private const val DIMMED_ALPHA = 0.35f
private const val LOADER_SIZE = 72

/** How long a photo from the memory cache may take to show before the thumbnail and loader come after all. */
private const val CACHE_CLAIM_MS = 400L

/** How long the key caps stay. */
private const val HINTS_MS = 5_000L

/** The slideshow's progress line at the bottom edge. */
private const val SLIDE_PROGRESS_HEIGHT = 5

/** How long name and position stay after a change; in a slideshow shorter, so they do not lie over every photo. */
private const val OVERLAY_MS = 4_000L
private const val SLIDESHOW_OVERLAY_MS = 1_500L
