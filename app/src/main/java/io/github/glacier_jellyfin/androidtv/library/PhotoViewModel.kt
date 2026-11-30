package io.github.glacier_jellyfin.androidtv.library

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.glacier_jellyfin.androidtv.R
import io.github.glacier_jellyfin.androidtv.core.data.geodata.GeoDataManager
import io.github.glacier_jellyfin.androidtv.core.data.media.FolderContent
import io.github.glacier_jellyfin.androidtv.core.data.media.FolderMedia
import io.github.glacier_jellyfin.androidtv.core.data.media.FolderRepository
import io.github.glacier_jellyfin.androidtv.core.data.media.LivePhotoClip
import io.github.glacier_jellyfin.androidtv.core.data.media.PhotoDetails
import io.github.glacier_jellyfin.androidtv.core.data.media.PhotoLocation
import io.github.glacier_jellyfin.androidtv.core.data.playback.PlaybackRepository
import io.github.glacier_jellyfin.androidtv.core.data.playback.PlaybackSource
import io.github.glacier_jellyfin.androidtv.core.data.playback.StreamBudget
import io.github.glacier_jellyfin.androidtv.core.data.playback.TranscodeStatus
import io.github.glacier_jellyfin.androidtv.core.data.settings.MaxBitrate
import io.github.glacier_jellyfin.androidtv.core.data.settings.SettingsRepository
import io.github.glacier_jellyfin.androidtv.core.jellyfin.runSuspendCatching
import io.github.glacier_jellyfin.androidtv.core.log.Log
import io.github.glacier_jellyfin.androidtv.navigation.PhotoRoute
import io.github.glacier_jellyfin.androidtv.navigation.PlayerRoute
import io.github.glacier_jellyfin.androidtv.ui.UiEvent
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PhotoState(
    val loading: Boolean = true,
    val failed: Boolean = false,
    /** The folder's videos and photos in the folder page's order. */
    val media: List<FolderMedia> = emptyList(),
    val index: Int = 0,
    val slideshow: PhotoSlideshow = PhotoSlideshow.Off,
    /** The last move went to the next one, not back; the picture slides in from that side. */
    val forward: Boolean = true,
    /** How long the slideshow shows each photo (Settings). */
    val slideMs: Long = 5_000,
    /** Remaining timer duration at the last start or pause. */
    val slideRemainingMs: Long? = null,
    /** The options or the delete confirmation over the viewer, null while neither is open. */
    val menu: PhotoMenu? = null,
    /** The last photo or video was deleted: the screen goes back. */
    val closed: Boolean = false,
    val resolvedPhoto: Pair<UUID, PhotoPlace>? = null,
    val resolvedLocation: Pair<UUID, PhotoLocation>? = null,
) {
    val current: FolderMedia? get() = media.getOrNull(index)
    val slideshowRunning: Boolean get() = slideshow == PhotoSlideshow.Running
    val photoPlace: PhotoPlace? get() = resolvedPhoto?.takeIf { it.first == current?.id }?.second
    val photoLocation: PhotoLocation? get() = resolvedLocation?.takeIf { it.first == current?.id }?.second
        ?: (current as? FolderMedia.Photo)?.photo?.location
}

enum class PhotoSlideshow { Off, Running, Paused }

/** Give the clip room within the photo's interval. A long clip can still be cut off by the slideshow timer. */
internal fun livePhotoDelayMs(delayMs: Long, clipMs: Long, slideMs: Long?): Long =
    if (slideMs == null) delayMs else minOf(delayMs, (slideMs - clipMs).coerceAtLeast(0L))

/** What is open over the viewer: the options of the current item, or the question before deleting it. */
enum class PhotoMenu { Options, ConfirmDelete }

/** The details panel of one photo or video: [details] once loaded, [failed] when they could not be. */
data class PhotoInfoState(
    val item: FolderMedia,
    val details: PhotoDetails? = null,
    val failed: Boolean = false,
    val place: PhotoPlace? = null,
) {
    val loading: Boolean get() = details == null && !failed
}

@HiltViewModel
class PhotoViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @param:ApplicationContext context: Context,
    private val repository: FolderRepository,
    private val settings: SettingsRepository,
    private val geocoder: PhotoGeocoder,
    private val playback: PlaybackRepository,
    private val memory: BrowseMemory,
    private val geoData: GeoDataManager,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<PhotoRoute>()

    private val _state = MutableStateFlow(PhotoState())
    val state: StateFlow<PhotoState> = _state.asStateFlow()

    /** The current video, playing right here. */
    private val inline = InlineVideo(
        context,
        playback,
        viewModelScope,
        onEnded = ::onVideoEnded,
        onFailed = ::onVideoFailed,
        blurredBackground = { settings.settings.value.folders.blurredBackground },
    )
    val video: StateFlow<InlineVideoState> = inline.state

    /** Whether photos and videos fill their margins with a blurred background. */
    val blurredBackground: StateFlow<Boolean> = settings.settings
        .map { it.folders.blurredBackground }
        .stateIn(viewModelScope, SharingStarted.Eagerly, settings.settings.value.folders.blurredBackground)

    /** The open details panel, null while it is closed; it stays with the item it was opened for. */
    private val _info = MutableStateFlow<PhotoInfoState?>(null)
    val info: StateFlow<PhotoInfoState?> = _info.asStateFlow()
    private val detailedLocation = MutableStateFlow<Pair<UUID, PhotoLocation>?>(null)
    private var infoJob: Job? = null
    private var deleteJob: Job? = null

    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var photoTimer: Job? = null
    private var photoDeadlineMs: Long? = null
    private var liveClipStart: Job? = null
    private var liveClipStartAt: Long? = null
    private var liveClipDelayRemaining: Long? = null
    private var active = true
    private var triedSmallerStream = false

    /** Position sent to the full player; restored to the preview when coming back. */
    private var handedOver: Pair<UUID, Long>? = null

    init {
        load()
        viewModelScope.launch { geoData.ensure() }
        val photos = state.map { (it.current as? FolderMedia.Photo) to it.slideshowRunning }.distinctUntilChanged()
        val locations = combine(photos, detailedLocation) { (photo, slideshow), detail ->
            photo?.let { Triple(it, detail?.takeIf { entry -> entry.first == it.id }?.second, !slideshow) }
        }.distinctUntilChanged()
        viewModelScope.launch {
            combine(locations, settings.photoGeocoding) { location, options -> location to options }
                .collectLatest { (location, options) ->
                    _state.update { it.copy(resolvedPhoto = null) }
                    val (photo, lookedUp, interactive) = location ?: return@collectLatest
                    val listed = repository.photoLocation(photo)
                    val source = when {
                        listed.name != null -> listed
                        lookedUp?.name != null -> lookedUp
                        listed.coordinates != null -> listed
                        else -> lookedUp ?: listed
                    }
                    val id = photo.id
                    _state.update { if (it.current?.id == id) it.copy(resolvedLocation = id to source) else it }
                    geocoder.observePlace(source, options, Locale.getDefault(), interactive).collect { place ->
                        _state.update {
                            if (it.current?.id == id) it.copy(resolvedPhoto = place?.let { id to it }) else it
                        }
                    }
                }
        }
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, failed = false) }
            runSuspendCatching { repository.media(UUID.fromString(route.folderId)) }
                .onSuccess { all ->
                    // The page's order and filter: all in one timeline, or only videos or photos.
                    val folders = settings.settings.value.folders
                    val media = mediaSections(FolderContent(null, emptyList(), all), folders).flatMap { it.media }
                    val start = media.indexOfFirst { it.id.toString() == route.photoId }.coerceAtLeast(0)
                    val slideshow = if (route.slideshow) PhotoSlideshow.Running else PhotoSlideshow.Off
                    _state.update {
                        it.copy(loading = false, media = media, index = start, slideshow = slideshow)
                    }
                    showCurrent(route.startMs ?: 0L)
                }
                .onFailure { error ->
                    Log.w(TAG, "Loading the photos failed", error)
                    _state.update { it.copy(loading = false, failed = true) }
                }
        }
    }

    /** The next photo or video; during a slideshow a photo's time starts anew. */
    fun next() {
        if (step(1)) showCurrent()
    }

    fun previous() {
        if (step(-1)) showCurrent()
    }

    /** Hand the current video to the full player at the preview's position. */
    fun openInPlayer() {
        val current = _state.value.current as? FolderMedia.Video ?: return
        val position = inline.positionMs
        val playerRoute = PlayerRoute(current.id.toString(), queueOf = route.folderId, startMs = position)
        handedOver = current.id to position
        inline.release()
        viewModelScope.launch {
            _events.send(UiEvent.Navigate(playerRoute))
        }
    }

    /** Start or resume the slideshow at the currently displayed item. */
    fun startSlideshow() {
        val state = _state.value
        val current = state.current ?: return
        if (state.slideshowRunning) return
        _state.update { it.copy(slideshow = PhotoSlideshow.Running) }
        when (current) {
            is FolderMedia.Video -> resumeVideo(current)
            is FolderMedia.Photo -> {
                val duration = startPhotoTimer(state.slideRemainingMs)
                if (state.slideshow == PhotoSlideshow.Off) {
                    prepareLivePhoto(current.liveClip, duration)
                } else {
                    resumeLivePhoto()
                }
            }
        }
    }

    /**
     * Options and the delete question pause playback until the user resumes it. Deleting requires server permission.
     */
    fun showMenu(menu: PhotoMenu?) {
        val current = _state.value.current
        when (menu) {
            PhotoMenu.Options -> {
                if (current == null) return
                pausePlayback()
            }

            PhotoMenu.ConfirmDelete -> {
                if (current?.canDelete != true || deleteJob?.isActive == true) return
                pausePlayback()
            }

            null -> Unit
        }
        _state.update { it.copy(menu = menu) }
        if (menu == null) resumeLivePhoto()
    }

    /**
     * Deletes the current item. It leaves the list at once and the viewer stays at the same place, which is
     * the next item; without any left the screen goes back. When the server refuses it comes back.
     */
    fun deleteCurrent() {
        val state = _state.value
        if (state.menu != PhotoMenu.ConfirmDelete || deleteJob?.isActive == true) return
        val item = state.current?.takeIf { it.canDelete } ?: return
        val at = state.index
        val rest = Browse(state.media, state.index).without(at)
        val wasLast = rest.items.isEmpty()
        if (item is FolderMedia.Video) inline.release()
        _state.update {
            it.copy(menu = null, media = rest.items, index = rest.index)
        }
        showCurrent()
        deleteJob = viewModelScope.launch {
            runSuspendCatching { repository.delete(item.id) }
                .onSuccess {
                    _events.send(UiEvent.Toast(R.string.photo_deleted, listOf(item.name)))
                    // Returning to the folder clears this view model and cancels its requests.
                    if (wasLast) _state.update { it.copy(closed = true) }
                }
                .onFailure { error ->
                    Log.w(TAG, "Deleting ${item.id} failed", error)
                    _state.update {
                        val back = Browse(it.media, it.index).with(item, at)
                        it.copy(media = back.items, index = back.index)
                    }
                    if (wasLast) showCurrent()
                    _events.send(UiEvent.Toast(R.string.photo_delete_failed))
                }
        }
    }

    /** Opens the details of the current item and ends a slideshow; the server is asked only now. */
    fun openDetails() {
        val item = _state.value.current ?: return
        if (_state.value.slideshowRunning) stopSlideshow()
        if (item is FolderMedia.Photo) pauseLivePhoto()
        _info.value = PhotoInfoState(item)
        infoJob?.cancel()
        infoJob = viewModelScope.launch {
            val details = runSuspendCatching { repository.photoDetails(item) }
                .onFailure { error ->
                    Log.w(TAG, "Loading the details of ${item.id} failed", error)
                    _info.update { it?.copy(failed = true) }
                }
                .getOrNull() ?: return@launch
            _info.update { it?.copy(details = details) }
            when (item) {
                is FolderMedia.Photo -> detailedLocation.value = item.id to details.location
                is FolderMedia.Video -> geocoder.observeOfflinePlace(details.location, Locale.getDefault())
                    .collect { place ->
                        _info.update { if (it?.item?.id == item.id) it.copy(place = place) else it }
                    }
            }
        }
    }

    /** The transcoder's state for the video playing here, for the details; null when it does not transcode. */
    suspend fun transcodeStatus(): TranscodeStatus? = inline.transcodeStatus()

    fun closeDetails() {
        infoJob?.cancel()
        _info.value = null
        resumeLivePhoto()
    }

    /** OK and Play/Pause share playback control, including when a video belongs to a slideshow. */
    fun playPause() {
        val state = _state.value
        val current = state.current ?: return
        when (state.slideshow) {
            PhotoSlideshow.Running -> pausePlayback()

            PhotoSlideshow.Paused -> startSlideshow()

            PhotoSlideshow.Off -> when (current) {
                is FolderMedia.Photo -> startSlideshow()
                is FolderMedia.Video -> if (video.value.playing) inline.pause() else resumeVideo(current)
            }
        }
    }

    private fun resumeVideo(item: FolderMedia.Video) {
        val current = video.value
        if (current.id == item.id && !current.failed) {
            inline.play()
        } else {
            triedSmallerStream = false
            val position = if (current.id == item.id) inline.positionMs else 0L
            inline.open(item.id, startMs = position)
        }
    }

    /** Restore the preview after returning from the full player. A paused slideshow stays paused. */
    fun onResume() {
        active = true
        resumeLivePhoto()
        val (id, position) = handedOver ?: return
        handedOver = null
        triedSmallerStream = false
        val current = _state.value.current
        if (current is FolderMedia.Video && current.id == id) {
            inline.open(id, startMs = position, autoPlay = _state.value.slideshow != PhotoSlideshow.Paused)
        }
    }

    /** Leaving the screen, not for the full player: nothing plays on behind it. */
    fun onStop() {
        active = false
        if (handedOver == null) pausePlayback()
    }

    /** Moves by [by]; false at either end, where it stays. */
    private fun step(by: Int): Boolean {
        val current = _state.value
        val target = current.index + by
        if (target !in current.media.indices) return false
        _state.update { it.copy(index = target, forward = by > 0) }
        return true
    }

    /** A photo stays for the slideshow's time; a video plays here to its end. */
    private fun showCurrent(startMs: Long = 0L) {
        cancelPhotoTimer()
        cancelLiveClipStart()
        liveClipDelayRemaining = null
        _state.update { it.copy(slideRemainingMs = null) }
        triedSmallerStream = false
        // The folder's grid focuses this item's card when it is shown again.
        _state.value.current?.let { memory.photoViewed(UUID.fromString(route.folderId), it.id) }
        when (val current = _state.value.current) {
            is FolderMedia.Video -> inline.open(
                current.id,
                startMs = startMs,
                autoPlay = _state.value.slideshow != PhotoSlideshow.Paused,
            )

            is FolderMedia.Photo -> {
                val slideMs = when (_state.value.slideshow) {
                    PhotoSlideshow.Off -> null
                    PhotoSlideshow.Running -> startPhotoTimer()
                    PhotoSlideshow.Paused -> settings.settings.value.folders.slideSeconds * 1000L
                }
                prepareLivePhoto(current.liveClip, slideMs)
            }

            null -> inline.release()
        }
    }

    private fun startPhotoTimer(remainingMs: Long? = null): Long {
        val slideMs = if (remainingMs != null) {
            _state.value.slideMs
        } else {
            settings.settings.value.folders.slideSeconds * 1000L
        }
        val duration = (remainingMs ?: slideMs).coerceAtLeast(1L)
        _state.update { it.copy(slideMs = slideMs, slideRemainingMs = duration) }
        photoDeadlineMs = SystemClock.elapsedRealtime() + duration
        photoTimer = viewModelScope.launch {
            delay(duration)
            advance()
        }
        return duration
    }

    private fun prepareLivePhoto(clip: LivePhotoClip?, slideMs: Long?) {
        finishLivePhoto()
        if (clip == null) return
        val delaySeconds = settings.settings.value.folders.livePhotoDelaySeconds.coerceAtLeast(0)
        liveClipDelayRemaining = livePhotoDelayMs(delaySeconds * 1000L, clip.runtimeMs, slideMs)
        resumeLivePhoto()
    }

    private fun resumeLivePhoto() {
        val state = _state.value
        val clip = (state.current as? FolderMedia.Photo)?.liveClip ?: return
        if (!active || state.slideshow == PhotoSlideshow.Paused || state.menu != null || _info.value != null) return
        if (liveClipStart?.isActive == true) return
        val wait = liveClipDelayRemaining
        if (wait == null) {
            if (video.value.id == clip.id && !video.value.failed) inline.play(restartEnded = false)
            return
        }
        // Prepare during the still's delay so buffering takes up less of the slideshow interval.
        inline.open(clip.id, autoPlay = false, muted = !settings.settings.value.folders.livePhotoSound)
        liveClipStartAt = SystemClock.elapsedRealtime() + wait
        liveClipStart = viewModelScope.launch {
            delay(wait)
            liveClipDelayRemaining = null
            liveClipStartAt = null
            inline.play(restartEnded = false)
        }
    }

    private fun pauseLivePhoto() {
        liveClipStartAt?.let { liveClipDelayRemaining = (it - SystemClock.elapsedRealtime()).coerceAtLeast(0L) }
        cancelLiveClipStart()
        inline.pause()
    }

    private fun finishLivePhoto() {
        cancelLiveClipStart()
        liveClipDelayRemaining = null
        inline.release()
    }

    private fun cancelLiveClipStart() {
        liveClipStart?.cancel()
        liveClipStart = null
        liveClipStartAt = null
    }

    /** The slideshow's next step; after the last one it ends there. */
    private fun advance() {
        if (step(1)) showCurrent() else stopSlideshow()
    }

    private fun onVideoEnded() {
        val state = _state.value
        when (state.current) {
            is FolderMedia.Photo -> finishLivePhoto()
            is FolderMedia.Video -> if (state.slideshowRunning) advance()
            null -> Unit
        }
    }

    private fun onVideoFailed(
        id: UUID,
        position: Long,
        stalled: PlaybackSource?,
    ) {
        val state = _state.value
        if ((state.current as? FolderMedia.Photo)?.liveClip?.id == id) {
            finishLivePhoto()
            return
        }
        if (!active || state.current?.id != id) return
        if (state.slideshowRunning) {
            advance()
            return
        }
        if (state.slideshow == PhotoSlideshow.Paused || state.menu != null || _info.value != null) return
        val automaticQuality = settings.settings.value.playback.maxBitrate == MaxBitrate.Auto
        val bitrate = stalled?.takeIf { it.ladder == null }?.streamBitrate?.takeIf { it > StreamBudget.FLOOR }
        if (!triedSmallerStream && automaticQuality && bitrate != null) {
            triedSmallerStream = true
            playback.lowerBudget(bitrate)
            inline.open(id, startMs = position, recovering = true)
            return
        }
        _events.trySend(UiEvent.Toast(R.string.player_error))
    }

    private fun pausePlayback() {
        if (_state.value.slideshowRunning) {
            val remaining = photoDeadlineMs?.let { (it - SystemClock.elapsedRealtime()).coerceAtLeast(0L) }
            cancelPhotoTimer()
            _state.update { it.copy(slideshow = PhotoSlideshow.Paused, slideRemainingMs = remaining) }
        }
        pauseLivePhoto()
    }

    private fun stopSlideshow() {
        cancelPhotoTimer()
        if (_state.value.current is FolderMedia.Photo) finishLivePhoto()
        _state.update { it.copy(slideshow = PhotoSlideshow.Off, slideRemainingMs = null) }
    }

    private fun cancelPhotoTimer() {
        photoTimer?.cancel()
        photoTimer = null
        photoDeadlineMs = null
    }

    override fun onCleared() {
        finishLivePhoto()
    }

    private companion object {
        const val TAG = "Photos"
    }
}
