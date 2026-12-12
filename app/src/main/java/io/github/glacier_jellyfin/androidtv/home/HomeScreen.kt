package io.github.glacier_jellyfin.androidtv.home

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.tv.material3.Text
import io.github.glacier_jellyfin.androidtv.R
import io.github.glacier_jellyfin.androidtv.activity.ActivityCard
import io.github.glacier_jellyfin.androidtv.activity.watchedBy
import io.github.glacier_jellyfin.androidtv.core.data.media.ItemKind
import io.github.glacier_jellyfin.androidtv.core.data.media.Library
import io.github.glacier_jellyfin.androidtv.core.data.media.LibraryKind
import io.github.glacier_jellyfin.androidtv.core.data.media.MediaItem
import io.github.glacier_jellyfin.androidtv.core.data.media.selectHomeRecommendations
import io.github.glacier_jellyfin.androidtv.core.data.settings.HomeRow
import io.github.glacier_jellyfin.androidtv.core.data.settings.arranged
import io.github.glacier_jellyfin.androidtv.core.designsystem.GlacierColors
import io.github.glacier_jellyfin.androidtv.core.designsystem.GlacierText
import io.github.glacier_jellyfin.androidtv.core.designsystem.ModalSheet
import io.github.glacier_jellyfin.androidtv.core.designsystem.PillButton
import io.github.glacier_jellyfin.androidtv.core.designsystem.SpinningDiamond
import io.github.glacier_jellyfin.androidtv.core.designsystem.blockKeysWhile
import io.github.glacier_jellyfin.androidtv.core.designsystem.endKey
import io.github.glacier_jellyfin.androidtv.core.designsystem.rememberPinnedRowSpec
import io.github.glacier_jellyfin.androidtv.core.designsystem.rememberRowFocus
import io.github.glacier_jellyfin.androidtv.core.designsystem.rememberRowPivotSpec
import io.github.glacier_jellyfin.androidtv.core.designsystem.startKey
import io.github.glacier_jellyfin.androidtv.core.log.ignoreErrors
import io.github.glacier_jellyfin.androidtv.core.updater.UpdateCandidate
import io.github.glacier_jellyfin.androidtv.core.updater.WhatsNewPrompt
import io.github.glacier_jellyfin.androidtv.library.libraryTitle
import io.github.glacier_jellyfin.androidtv.navigation.LocalLibraryKinds
import io.github.glacier_jellyfin.androidtv.navigation.NavTarget
import io.github.glacier_jellyfin.androidtv.navigation.TopNav
import io.github.glacier_jellyfin.androidtv.parental.PinDialog
import io.github.glacier_jellyfin.androidtv.parental.showsLock
import io.github.glacier_jellyfin.androidtv.settings.RestoreOfferDialog
import io.github.glacier_jellyfin.androidtv.settings.RestoreViewModel
import io.github.glacier_jellyfin.androidtv.ui.CollectEvents
import io.github.glacier_jellyfin.androidtv.ui.ContinueCard
import io.github.glacier_jellyfin.androidtv.ui.ImagePageGround
import io.github.glacier_jellyfin.androidtv.ui.LibraryCard
import io.github.glacier_jellyfin.androidtv.ui.LocalCardSizes
import io.github.glacier_jellyfin.androidtv.ui.LocalToaster
import io.github.glacier_jellyfin.androidtv.ui.MediaRow
import io.github.glacier_jellyfin.androidtv.ui.PosterCard
import io.github.glacier_jellyfin.androidtv.ui.RecordingCard
import io.github.glacier_jellyfin.androidtv.ui.UiEvent
import io.github.glacier_jellyfin.androidtv.ui.requestFocusUntilHeld
import io.github.glacier_jellyfin.androidtv.ui.yearText
import io.github.glacier_jellyfin.androidtv.update.UpdateDialog
import io.github.glacier_jellyfin.androidtv.update.UpdateViewModel
import io.github.glacier_jellyfin.androidtv.update.WhatsNewDialog
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class) // LocalBringIntoViewSpec
@Composable
fun HomeScreen(
    onNavigate: (UiEvent.Navigate) -> Unit,
    /** True once when the screen was opened through the navigation: the focus then stays on its bar. */
    takeFocusNav: () -> Boolean = { false },
    viewModel: HomeViewModel = hiltViewModel(),
    updates: UpdateViewModel = hiltViewModel(),
    restore: RestoreViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    val pinPrompt by viewModel.pin.prompt.collectAsStateWithLifecycle()
    val playFocus = remember { FocusRequester() }
    // Saved: coming back from a detail page shows the same title again.
    var spotIndex by rememberSaveable { mutableIntStateOf(0) }
    val listFocus = remember { FocusRequester() }
    val spotlight = state.spotlight
    val latestLibraries = state.content?.latestLibraries.orEmpty()
    val rows = state.settings
    val homeRows = remember(rows, latestLibraries) {
        rows.homeRows(latestLibraries.map { it.id.toString() })
    }
    val recommendations = remember(state.recommendations, homeRows) {
        selectHomeRecommendations(state.recommendations, homeRows)
    }
    val previews = rememberHomePreviews(state, recommendations, viewModel)
    var cardKey by rememberSaveable { mutableStateOf<String?>(null) }
    var browsing by rememberSaveable { mutableStateOf(false) }
    // Keep cardKey as the Down destination after the header has moved to a Spotlight title.
    var showingSpotlight by rememberSaveable { mutableStateOf(false) }
    var previewKey by remember { mutableStateOf(cardKey) }
    LaunchedEffect(cardKey, browsing) {
        if (browsing) delay(240)
        previewKey = cardKey
    }
    val displayedKey = when {
        browsing -> previewKey
        showingSpotlight -> null
        else -> cardKey
    }
    val currentPreview = previews[displayedKey]
    // Removing the current favorite can delete its shelf card while its header actions hold focus.
    var lastPreview by remember(displayedKey) { mutableStateOf(currentPreview) }
    LaunchedEffect(currentPreview) {
        if (currentPreview != null) lastPreview = currentPreview
    }
    val preview = currentPreview ?: lastPreview
    val headerEnabled = state.settings.spotlightSources.isNotEmpty()
    val hasHeader = headerEnabled && (spotlight.isNotEmpty() || preview != null)
    // Up opens the shelf title's actions, even when it isn't one of the configured slides.
    // After leaving that title, the carousel runs through just the configured Spotlight.
    val shelfTitle = (preview as? HomeHeaderPreview.Title)?.item
    val configuredIndex = spotlight.indexOfFirst { it.id == shelfTitle?.id }
    val slides = remember(spotlight, shelfTitle) {
        when {
            shelfTitle == null -> spotlight
            configuredIndex < 0 -> listOf(shelfTitle) + spotlight
            else -> spotlight.toMutableList().apply { set(configuredIndex, shelfTitle) }
        }
    }
    val slideIndex = if (shelfTitle != null) {
        configuredIndex.coerceAtLeast(0)
    } else {
        spotIndex.coerceIn(0, slides.lastIndex.coerceAtLeast(0))
    }
    // The spotlight moves on by itself, also while "Play" has the focus: it pauses only on
    // "More info" and the favorite button, and after the user picked a title with Left/Right
    // (until the focus leaves the spotlight). Any key in it starts the time anew.
    var spotlightButton by remember { mutableStateOf<String?>(null) }
    var pickedByHand by remember { mutableStateOf(false) }
    // A card's Open and Spotlight's Play are different focus nodes, unlike two Spotlight titles.
    var transferringCardFocus by remember { mutableStateOf(false) }
    val cardSlide = preview is HomeHeaderPreview.Card
    fun selectSlide(index: Int, byHand: Boolean = false) {
        val next = spotlight.indexOfFirst { it.id == slides[index].id }
        if (next < 0) return
        if (cardSlide && spotlightButton == "play") {
            transferringCardFocus = true
            spotlightButton = null
        }
        spotIndex = next
        pickedByHand = byHand
        showingSpotlight = true
    }
    var timerStart by remember { mutableIntStateOf(0) }
    var switchedAt by remember { mutableLongStateOf(0L) }
    val seconds = state.settings.spotlightRotation.seconds
    val canStep = if (cardSlide) slides.isNotEmpty() else slides.size > 1
    val rotates = hasHeader && !browsing && canStep && seconds > 0
    val paused = pickedByHand || spotlightButton == "info" || spotlightButton == "favorite"
    val timer = remember { Animatable(0f) }
    // Which timerStart the timer was last reset for: a pause keeps the time run so far.
    val timerResetFor = remember { intArrayOf(-1) }
    LaunchedEffect(rotates, paused, seconds, timerStart, slides, slideIndex, cardSlide) {
        if (timerResetFor[0] != timerStart || !rotates) {
            timerResetFor[0] = timerStart
            timer.snapTo(0f)
        }
        if (!rotates || paused) return@LaunchedEffect
        timer.animateTo(1f, tween(((1f - timer.value) * seconds * 1000).roundToInt(), easing = LinearEasing))
        switchedAt = SystemClock.uptimeMillis()
        selectSlide(if (cardSlide) 0 else (slideIndex + 1) % slides.size)
        timerStart++
    }
    // Arrived through the navigation (Back from a page, OK on "Home"): the focus stays on the bar's entry, also
    // when the content comes later, so no jump into the page meets a key the user already pressed. Down goes in.
    var navArrival by rememberSaveable { mutableStateOf(takeFocusNav()) }
    val navFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Focus "Play" once, when the spotlight first appears (not when returning later). Not on a navigation arrival.
    var initialFocusDone by rememberSaveable { mutableStateOf(navArrival) }
    // Back from another page the screen is composed anew; focus goes back to the element the
    // user left from (the lists keep their scroll), not to the nav on top.
    var lastFocus by rememberSaveable { mutableStateOf<String?>(null) }
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    // The card that holds the focus right now, and whether the way back to the page has landed. Until it has,
    // a card the focus system picks on its own (the first one composed) is not where the user left from, and
    // must not overwrite the place to return to.
    var focusedNow by remember { mutableStateOf<String?>(null) }
    var landed by remember { mutableStateOf(false) }
    val resumed = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value.isAtLeast(Lifecycle.State.RESUMED)
    val rowStates = remember { mutableMapOf<String, LazyListState>() }
    val currentPreviews by rememberUpdatedState(previews)
    var departureKey by rememberSaveable { mutableStateOf<String?>(null) }
    var scrollAnchor by rememberSaveable { mutableStateOf<IntArray?>(null) }
    CollectEvents(viewModel.events) { event ->
        // Home can still gain transient focus during the outgoing navigation animation.
        landed = false
        departureKey = lastFocus
        val row = currentPreviews[lastFocus]?.row?.let(rowStates::get)
        scrollAnchor = row?.let {
            intArrayOf(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
                it.firstVisibleItemIndex,
                it.firstVisibleItemScrollOffset,
            )
        }
        onNavigate(event)
    }

    @Composable
    fun rowState(key: String, state: LazyListState = rememberLazyListState()): LazyListState {
        DisposableEffect(key, state) {
            rowStates[key] = state
            onDispose { rowStates.remove(key, state) }
        }
        return state
    }
    fun Modifier.remembered(key: String, restoreTo: String = key): Modifier = this
        .focusRequester(requesters.getOrPut(key) { FocusRequester() })
        .onFocusChanged {
            if (it.isFocused) {
                focusedNow = key
                // A shelf can briefly gain focus before the initial request for Spotlight's Play.
                val acceptFocus = key == "spotlight-play" ||
                    (!transferringCardFocus && (initialFocusDone || spotlight.isEmpty()))
                if (landed && acceptFocus) lastFocus = restoreTo
                val restoringThisCard = lastFocus == null || key == lastFocus
                val isPreviewCard = headerEnabled && key in previews
                if (isPreviewCard && acceptFocus && restoringThisCard) {
                    cardKey = key
                    browsing = true
                    showingSpotlight = false
                }
            } else if (focusedNow == key) {
                focusedNow = null
            }
        }
    // "Continue watching" changed (back from the player, marked watched): the row starts at its
    // left end again, where the title just watched now sits, and a focus in it goes along.
    val continueRow = rememberLazyListState()
    val continueFocus = rememberRowFocus()
    var continueIds by rememberSaveable { mutableStateOf<String?>(null) }
    var inContinue by remember { mutableStateOf(false) }
    val continueItems = state.content?.continueWatching
    LaunchedEffect(continueItems?.joinToString(",") { it.id.toString() }) {
        val ids = continueItems?.joinToString(",") { it.id.toString() } ?: return@LaunchedEffect
        val before = continueIds
        continueIds = ids
        if (before == null || before == ids) return@LaunchedEffect
        val first = continueItems.firstOrNull()?.let { "continue-${it.id}" }
        if (lastFocus?.startsWith("continue-") == true) lastFocus = first
        continueFocus.reset()
        continueRow.scrollToItem(0)
        if (inContinue && first != null) {
            withFrameNanos { }
            requesters[first]?.let { ignoreErrors { it.requestFocus() } }
        }
    }
    val hasContent = state.content != null
    LaunchedEffect(hasContent, resumed) {
        if (!hasContent || !resumed) {
            landed = false
            return@LaunchedEffect
        }
        try {
            if (navArrival) {
                // The loader's key block is gone with the content; the focus goes to the bar's entry for this page.
                withFrameNanos { }
                ignoreErrors { navFocus.requestFocus() }
                return@LaunchedEffect
            }
            if (!initialFocusDone) return@LaunchedEffect
            // Back from another page: the cards exist a few frames late, so ask until the card holds the focus.
            val target = lastFocus
            val restored = if (target == null) {
                withFrameNanos { }
                false
            } else {
                val anchor = scrollAnchor.takeIf { departureKey == target }
                val row = currentPreviews[target]?.row
                if (anchor != null && row != null) {
                    listState.scrollToItem(anchor[0], anchor[1])
                    withFrameNanos { }
                    rowStates[row]?.scrollToItem(anchor[2], anchor[3])
                }
                requestFocusUntilHeld(
                    holds = { focusedNow == target },
                    request = { requesters[target]?.let { ignoreErrors { it.requestFocus() } } },
                )
            }
            if (!restored) ignoreErrors { listFocus.requestFocus() }
        } finally {
            landed = true
        }
    }
    // A dismissed PIN dialog gives focus back to the card that asked for it.
    var pinWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(pinPrompt == null) {
        if (pinPrompt == null && pinWasOpen) {
            withFrameNanos { }
            lastFocus?.let { requesters[it] }?.let { ignoreErrors { it.requestFocus() } }
        }
        pinWasOpen = pinPrompt != null
    }

    // A profile new on this device: the settings of another device first, before any update news.
    val restoreOffer by restore.offer.collectAsStateWithLifecycle()
    val restoreShown = restoreOffer?.takeIf { hasContent && pinPrompt == null }

    // A new version found at start: shown once, a moment after the home screen has settled.
    val updatePrompt by updates.updates.prompt.collectAsStateWithLifecycle()
    var updateShown by remember { mutableStateOf<UpdateCandidate?>(null) }
    val toaster = LocalToaster.current
    val laterText = stringResource(R.string.update_later_toast)
    LaunchedEffect(updatePrompt, hasContent, pinPrompt == null, restoreOffer == null) {
        val candidate = updatePrompt ?: return@LaunchedEffect
        if (!hasContent || pinPrompt != null || restoreOffer != null) return@LaunchedEffect
        delay(1200)
        updateShown = candidate
        updates.updates.promptShown()
    }
    // The store builds' counterpart: the changes of a version the store installed, shown the same way.
    val whatsNewPrompt by updates.whatsNew.prompt.collectAsStateWithLifecycle()
    var whatsNewShown by remember { mutableStateOf<WhatsNewPrompt?>(null) }
    LaunchedEffect(whatsNewPrompt, hasContent, pinPrompt == null, restoreOffer == null) {
        val prompt = whatsNewPrompt ?: return@LaunchedEffect
        if (!hasContent || pinPrompt != null || restoreOffer != null) return@LaunchedEffect
        delay(1200)
        whatsNewShown = prompt
        updates.whatsNew.promptShown()
    }
    val dialogOpen = updateShown != null || whatsNewShown != null || restoreShown != null
    var updateWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(dialogOpen) {
        if (!dialogOpen && updateWasOpen) {
            withFrameNanos { }
            val restored = lastFocus?.let { requesters[it] }?.let {
                runCatching { it.requestFocus() }.getOrDefault(false)
            } == true
            if (!restored) ignoreErrors { listFocus.requestFocus() }
        }
        updateWasOpen = dialogOpen
    }

    // Home is the bottom of the stack: Back asks before it closes the app.
    var exitAsked by remember { mutableStateOf(false) }
    BackHandler(enabled = !exitAsked) { exitAsked = true }
    // Back among the rows scrolls to the top and goes up to the navigation bar, so the page shows where it is.
    var inList by remember { mutableStateOf(false) }
    // Set by that Back: Down from the bar then starts at the top, not at the card left in the rows.
    var toTop by remember { mutableStateOf(false) }
    BackHandler(enabled = !exitAsked && inList) {
        toTop = true
        cardKey = null
        browsing = false
        continueFocus.reset()
        ignoreErrors { navFocus.requestFocus() }
        scope.launch {
            listState.scrollToItem(0)
            // The first row would stay shifted sideways otherwise.
            continueRow.scrollToItem(0)
        }
    }
    var exitWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(exitAsked) {
        if (!exitAsked && exitWasOpen) {
            withFrameNanos { }
            val restored =
                !toTop && lastFocus?.let { requesters[it] }?.let {
                    runCatching { it.requestFocus() }.getOrDefault(false)
                } == true
            if (!restored) ignoreErrors { navFocus.requestFocus() }
        }
        exitWasOpen = exitAsked
    }

    // The spotlight fades into the solid ground, so the page below it keeps that ground too.
    // A loader covers the page: the remote must not reach the navigation or anything else behind it.
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .blockKeysWhile(state.loading && state.content == null, takeFocus = true)
            .then(if (hasHeader) Modifier.background(ImagePageGround) else Modifier),
    ) {
        val content = state.content
        when {
            state.loading && content == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                SpinningDiamond(110)
            }

            state.failed && content == null -> ErrorState(onRetry = viewModel::load)

            content != null -> {
                val pinned = rows.spotlightPinned && hasHeader
                val headerHeight = maxHeight * 0.55f
                val direction = LocalLayoutDirection.current
                val buttonModifier: (String) -> Modifier = { key ->
                    Modifier.remembered("spotlight-$key", restoreTo = "spotlight-play")
                        .onFocusChanged { if (it.isFocused) spotlightButton = key }
                }
                val header: @Composable () -> Unit = {
                    val headerModifier = Modifier
                        .onFocusChanged {
                            if (!it.hasFocus && !transferringCardFocus) {
                                spotlightButton = null
                                pickedByHand = false
                            }
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.key == Key.DirectionUp && event.type == KeyEventType.KeyDown &&
                                navFocus.requestFocus()
                            ) {
                                toTop = true
                                cardKey = null
                                return@onPreviewKeyEvent true
                            }
                            if (event.key == Key.DirectionDown && !browsing && event.type == KeyEventType.KeyDown) {
                                val requester = cardKey?.let(requesters::get)
                                if (requester != null && runCatching { requester.requestFocus() }.getOrDefault(false)) {
                                    return@onPreviewKeyEvent true
                                }
                            }
                            val justSwitched = SystemClock.uptimeMillis() - switchedAt < SWITCH_GRACE_MS
                            if (justSwitched && event.key in ConfirmKeys) return@onPreviewKeyEvent true
                            if (event.type == KeyEventType.KeyDown) timerStart++
                            false
                        }
                    if (preview is HomeHeaderPreview.Card) {
                        HomeCardHeader(
                            preview,
                            headerHeight,
                            !browsing,
                            playFocus,
                            modifier = headerModifier,
                            buttonModifier = buttonModifier("play").onPreviewKeyEvent { event ->
                                if (slides.isEmpty()) return@onPreviewKeyEvent false
                                val index = when (event.key) {
                                    direction.startKey -> slides.lastIndex
                                    direction.endKey -> 0
                                    else -> return@onPreviewKeyEvent false
                                }
                                if (event.type == KeyEventType.KeyDown) selectSlide(index, byHand = true)
                                true
                            },
                        )
                    } else {
                        if (slides.isNotEmpty()) {
                            Spotlight(
                                items = slides,
                                index = slideIndex,
                                onSelect = { selectSlide(it, byHand = true) },
                                onPlay = viewModel::play,
                                onInfo = viewModel::openDetails,
                                onFavorite = viewModel::toggleFavorite,
                                playFocus = playFocus,
                                progress = { if (rotates) timer.value else null },
                                showActions = !browsing,
                                height = headerHeight,
                                modifier = headerModifier,
                                buttonModifier = buttonModifier,
                            )
                        }
                    }
                }
                LaunchedEffect(transferringCardFocus) {
                    if (transferringCardFocus) {
                        requestFocusUntilHeld(
                            holds = { spotlightButton == "play" },
                            request = { ignoreErrors { playFocus.requestFocus() } },
                        )
                        transferringCardFocus = false
                    }
                }
                LaunchedEffect(hasHeader, resumed) {
                    if (!initialFocusDone && resumed) {
                        withFrameNanos { }
                        val target = if (hasHeader && !browsing) playFocus else listFocus
                        initialFocusDone = runCatching { target.requestFocus() }.getOrDefault(false)
                    }
                }
                val pivot = if (pinned) {
                    rememberPinnedRowSpec(listState)
                } else {
                    rememberRowPivotSpec(listState, headerHeight.value.roundToInt())
                }
                Column(
                    Modifier.fillMaxSize()
                        .onFocusChanged {
                            inList = it.hasFocus
                            if (it.hasFocus) {
                                toTop = false
                                navArrival = false
                            }
                        }
                        .focusRequester(listFocus)
                        .then(if (toTop) Modifier else Modifier.focusRestorer())
                        .focusGroup(),
                ) {
                    if (pinned) header()
                    val shelves: LazyListScope.() -> Unit = {
                        item(key = "spotlight") {
                            when {
                                !hasHeader -> Spacer(Modifier.height(160.dp))
                                !pinned -> header()
                            }
                        }
                        homeRows.forEach { choice ->
                            if (choice.shown) {
                                when (val row = choice.row) {
                                    HomeRow.ContinueWatching -> if (content.continueWatching.isNotEmpty()) {
                                        item(key = "continue") {
                                            MediaRow(
                                                title = stringResource(R.string.home_continue_watching),
                                                state = rowState("continue", continueRow),
                                                focus = continueFocus,
                                                modifier = Modifier.onFocusChanged { inContinue = it.hasFocus },
                                            ) {
                                                items(content.continueWatching, key = { it.id }) { item ->
                                                    ContinueCard(
                                                        title = if (item.kind == ItemKind.Episode) {
                                                            item.parentTitle ?: item.title
                                                        } else {
                                                            item.title
                                                        },
                                                        subtitle = continueSubtitle(item),
                                                        // The show's art unless the user asked for episode images.
                                                        imageModel = continueImage(item, rows.episodeImages),
                                                        progress = item.progress,
                                                        onClick = { viewModel.openContinueWatching(item) },
                                                        modifier = Modifier.remembered("continue-${item.id}"),
                                                        locked = item.showsLock(),
                                                        watchers = item.watchedBy(),
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HomeRow.Favorites -> if (content.favorites.isNotEmpty()) {
                                        item(key = "favorites") {
                                            MediaRow(
                                                title = stringResource(R.string.home_favorites),
                                                state = rowState("favorites"),
                                            ) {
                                                items(content.favorites, key = { it.id }) { item ->
                                                    PosterFor(
                                                        item,
                                                        onClick = { viewModel.openDetails(item) },
                                                        modifier = Modifier.remembered("favorites-${item.id}"),
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HomeRow.Activity -> if (state.activity.isNotEmpty()) {
                                        item(key = "activity") {
                                            MediaRow(
                                                title = stringResource(R.string.home_activity),
                                                state = rowState("activity"),
                                            ) {
                                                items(state.activity, key = { it.key }) { title ->
                                                    ActivityCard(
                                                        title,
                                                        avatars = state.activityAvatars,
                                                        onClick = { viewModel.openActivity(title) },
                                                        modifier = Modifier.remembered("activity-${title.key}"),
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HomeRow.Latest -> content.latest.firstOrNull {
                                        it.first.id.toString() == choice.library
                                    }?.let { (library, items) ->
                                        item(key = "latest-${library.id}") {
                                            MediaRow(
                                                title = stringResource(
                                                    R.string.home_new_in,
                                                    libraryTitle(library, content.libraries),
                                                ),
                                                subtitle = libraryCount(library),
                                                state = rowState("latest-${library.id}"),
                                            ) {
                                                items(items, key = { it.id }) { item ->
                                                    PosterFor(
                                                        item,
                                                        onClick = { viewModel.openDetails(item) },
                                                        modifier = Modifier
                                                            .remembered("latest-${library.id}-${item.id}"),
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HomeRow.RecentAlbums -> if (content.recentAlbums.isNotEmpty()) {
                                        item(key = "recent-albums") {
                                            MediaRow(
                                                title = stringResource(R.string.home_recent_albums),
                                                state = rowState("recent-albums"),
                                            ) {
                                                items(content.recentAlbums, key = { it.id }) { album ->
                                                    PosterFor(
                                                        album,
                                                        onClick = { viewModel.openDetails(album) },
                                                        modifier = Modifier.remembered("recent-${album.id}"),
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HomeRow.FavoriteSongs -> if (content.favoriteSongs.isNotEmpty()) {
                                        item(key = "favorite-songs") {
                                            val favoritesTitle = stringResource(R.string.home_favorite_songs)
                                            MediaRow(title = favoritesTitle, state = rowState("favorite-songs")) {
                                                items(content.favoriteSongs, key = { it.id }) { track ->
                                                    PosterCard(
                                                        imageUrl = track.coverUrl,
                                                        caption = track.artist.orEmpty(),
                                                        title = track.title,
                                                        square = true,
                                                        onClick = { viewModel.playFavorite(track, favoritesTitle) },
                                                        modifier = Modifier.remembered("favorite-${track.id}"),
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HomeRow.Libraries -> {
                                        val cards = rows.libraryCards.arranged(
                                            content.libraries.map { it.id.toString() },
                                        )
                                            .filter { it.shown }
                                            .mapNotNull { card ->
                                                content.libraries.firstOrNull {
                                                    it.id.toString() == card.id
                                                }
                                            }
                                        if (cards.isNotEmpty()) {
                                            item(key = "libraries") {
                                                MediaRow(
                                                    title = stringResource(R.string.home_my_media),
                                                    state = rowState("libraries"),
                                                ) {
                                                    items(cards, key = { it.id }) { library ->
                                                        // Jellyfin's generated library images carry the name already;
                                                        // a backdrop from the library reads like the design's photo.
                                                        val newest = content.latest.firstOrNull {
                                                            it.first.id == library.id
                                                        }?.second?.firstOrNull()
                                                        LibraryCard(
                                                            name = libraryTitle(library, content.libraries),
                                                            count = libraryCount(library),
                                                            imageUrl =
                                                                newest?.backdropUrl ?: newest?.posterUrl
                                                                    ?: library.imageUrl,
                                                            onClick = { viewModel.openLibrary(library) },
                                                            modifier = Modifier.remembered("library-${library.id}"),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    HomeRow.LiveTvOnNow -> {
                                        val airing = content.liveChannels.filter { it.now != null }
                                        if (airing.isNotEmpty()) {
                                            item(key = "live-now") {
                                                val nowMs = rememberLiveClock()
                                                MediaRow(
                                                    title = stringResource(R.string.home_live_now),
                                                    state = rowState("live-now"),
                                                ) {
                                                    items(airing, key = { it.id }) { channel ->
                                                        OnNowCard(
                                                            channel = channel,
                                                            nowMs = nowMs,
                                                            onClick = { viewModel.playChannel(channel) },
                                                            modifier = Modifier.remembered("live-now-${channel.id}"),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    HomeRow.LiveTvChannels -> if (content.liveChannels.isNotEmpty()) {
                                        item(key = "live-channels") {
                                            MediaRow(
                                                title = stringResource(R.string.home_live_channels),
                                                state = rowState("live-channels"),
                                            ) {
                                                items(content.liveChannels, key = { it.id }) { channel ->
                                                    ChannelCard(
                                                        channel = channel,
                                                        onClick = { viewModel.playChannel(channel) },
                                                        modifier = Modifier.remembered("live-channel-${channel.id}"),
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HomeRow.Recordings -> if (content.recordings.isNotEmpty()) {
                                        item(key = "recordings") {
                                            MediaRow(
                                                title = stringResource(R.string.livetv_recordings),
                                                state = rowState("recordings"),
                                            ) {
                                                items(content.recordings, key = { it.id }) { recording ->
                                                    RecordingCard(
                                                        recording,
                                                        // As under Live TV: a recording plays.
                                                        onClick = { viewModel.play(recording) },
                                                        modifier = Modifier.remembered("recording-${recording.id}"),
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HomeRow.HistoryRecommendations,
                                    HomeRow.FavoriteRecommendations,
                                    HomeRow.GenreRecommendations,
                                    -> recommendations[row].orEmpty().forEach { recommendation ->
                                        val key = recommendation.rowKey
                                        val title = when (row) {
                                            HomeRow.HistoryRecommendations -> R.string.home_because_watched
                                            HomeRow.FavoriteRecommendations -> R.string.home_because_favorited
                                            else -> R.string.home_explore_genre
                                        }
                                        item(key = key) {
                                            MediaRow(
                                                title = stringResource(title, recommendation.subject),
                                                state = rowState(key),
                                            ) {
                                                items(recommendation.movies, key = { it.id }) { movie ->
                                                    PosterFor(
                                                        movie,
                                                        onClick = { viewModel.openDetails(movie) },
                                                        modifier = Modifier.remembered("$key-${movie.id}"),
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    null -> Unit
                                }
                            }
                        }
                        // Room below the last row, whichever it is.
                        item(key = "end") {
                            Spacer(
                                Modifier.height(
                                    (LAST_ROW_BOTTOM - LocalCardSizes.current.rowBottom)
                                        .coerceAtLeast(0).dp,
                                ),
                            )
                        }
                    }
                    CompositionLocalProvider(LocalBringIntoViewSpec provides pivot) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize().onPreviewKeyEvent { event ->
                                // With the row focused the buttons don't exist. Recompose them before moving Up.
                                if (!hasHeader || !browsing) return@onPreviewKeyEvent false
                                if (event.key != Key.DirectionUp || event.type != KeyEventType.KeyDown) {
                                    return@onPreviewKeyEvent false
                                }
                                val first = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 1 }
                                if (first == null || first.key != previews[cardKey]?.row) return@onPreviewKeyEvent false
                                browsing = false
                                scope.launch {
                                    if (!pinned) listState.scrollToItem(0)
                                    requestFocusUntilHeld(
                                        holds = { spotlightButton == "play" },
                                        request = { ignoreErrors { playFocus.requestFocus() } },
                                    )
                                }
                                true
                            },
                            content = shelves,
                        )
                    }
                }
            }
        }

        val enterAtTop = toTop || navArrival
        TopNav(
            active = NavTarget.Home,
            kinds = LocalLibraryKinds.current,
            userName = state.userName,
            onSelect = viewModel::onNav,
            down = if (hasHeader && !browsing && enterAtTop) playFocus else listFocus,
            focusRequester = navFocus,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 34.dp),
        )

        if (exitAsked) {
            val activity = LocalActivity.current
            ExitDialog(onCancel = { exitAsked = false }, onQuit = { activity?.finish() })
        }

        pinPrompt?.let { PinDialog(it, onKey = viewModel.pin::key, onDismiss = viewModel.pin::dismiss) }

        val installed = updates.updates.installed
        if (installed != null) {
            updateShown?.let { candidate ->
                UpdateDialog(
                    candidate,
                    installed,
                    onNow = {
                        updateShown = null
                        updates.updates.download(install = true)
                    },
                    onLater = {
                        updateShown = null
                        toaster.show(laterText)
                    },
                )
            }
        }
        whatsNewShown?.let { WhatsNewDialog(it, onClose = { whatsNewShown = null }) }
        restoreShown?.let { RestoreOfferDialog(it, onAnswer = restore::answer) }
    }
}

/** How long OK is ignored after the spotlight moved on by itself. */
private const val SWITCH_GRACE_MS = 700L

/** Space below the last row, as the bottom padding of a [MediaRow]. */
private const val LAST_ROW_BOTTOM = 90

private val ConfirmKeys = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter)

@Composable
private fun PosterFor(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    if (item.kind == ItemKind.Album) {
        PosterCard(
            imageUrl = item.posterUrl,
            caption = item.parentTitle.orEmpty(),
            title = item.title,
            square = true,
            onClick = onClick,
            modifier = modifier,
        )
    } else {
        PosterCard(
            imageUrl = item.posterUrl,
            // Title above year and genre, like the album cards.
            caption = listOfNotNull(yearText(item), item.genres.firstOrNull()).joinToString(" · "),
            title = item.title,
            badge = item.unwatchedCount,
            locked = item.showsLock(),
            watchers = item.watchedBy(),
            onClick = onClick,
            modifier = modifier,
        )
    }
}

@Composable
private fun continueSubtitle(item: MediaItem): String {
    val season = item.seasonNumber
    val episode = item.episodeNumber
    val left = item.remainingMinutes
    return when {
        item.kind == ItemKind.Episode && season != null && episode != null && left != null ->
            stringResource(R.string.episode_minutes_left, season, episode, left)

        item.kind == ItemKind.Episode && season != null && episode != null ->
            listOfNotNull(stringResource(R.string.episode_short, season, episode), item.title).joinToString(" · ")

        left != null -> stringResource(R.string.minutes_left, left)

        else -> yearText(item).orEmpty()
    }
}

@Composable
private fun libraryCount(library: Library): String? {
    val count = library.itemCount ?: return null
    return when (library.kind) {
        LibraryKind.Music -> pluralStringResource(R.plurals.count_albums, count, count)
        LibraryKind.HomeVideos -> pluralStringResource(R.plurals.count_videos, count, count)
        else -> pluralStringResource(R.plurals.count_titles, count, count)
    }
}

@Composable
private fun ErrorState(onRetry: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { ignoreErrors { focus.requestFocus() } }
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
    ) {
        Text(stringResource(R.string.home_error), style = GlacierText.display(30), color = GlacierColors.Ice)
        PillButton(
            stringResource(R.string.action_retry),
            onClick = onRetry,
            primary = true,
            modifier = Modifier.focusRequester(focus),
        )
    }
}

/**
 * "Quit Glacier?" on Back from the home screen. Quit is the primary action and has the
 * focus, so Back then OK leaves; a second Back closes the dialog instead.
 */
@Composable
private fun ExitDialog(onCancel: () -> Unit, onQuit: () -> Unit) {
    ModalSheet(onDismiss = onCancel) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.home_exit_title), style = GlacierText.display(28), color = GlacierColors.Ice)
            Text(stringResource(R.string.home_exit_body), style = GlacierText.body(19), color = GlacierColors.Mist)
        }
        val quitFocus = remember { FocusRequester() }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            PillButton(stringResource(R.string.action_cancel), onClick = onCancel)
            PillButton(
                stringResource(R.string.home_exit_confirm),
                onClick = onQuit,
                primary = true,
                modifier = Modifier.focusRequester(quitFocus),
            )
        }
        LaunchedEffect(Unit) {
            withFrameNanos { }
            ignoreErrors { quitFocus.requestFocus() }
        }
    }
}
