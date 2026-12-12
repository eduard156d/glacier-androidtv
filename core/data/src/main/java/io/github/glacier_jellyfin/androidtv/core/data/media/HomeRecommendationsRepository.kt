package io.github.glacier_jellyfin.androidtv.core.data.media

import io.github.glacier_jellyfin.androidtv.core.data.Session
import io.github.glacier_jellyfin.androidtv.core.data.SessionManager
import io.github.glacier_jellyfin.androidtv.core.data.settings.HomeRecommendationLimits
import io.github.glacier_jellyfin.androidtv.core.data.settings.HomeRow
import io.github.glacier_jellyfin.androidtv.core.data.settings.HomeRowChoice
import io.github.glacier_jellyfin.androidtv.core.jellyfin.runSuspendCatching
import io.github.glacier_jellyfin.androidtv.core.log.Log
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.extensions.genreApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.movieApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.RecommendationType
import org.jellyfin.sdk.model.api.SortOrder

data class HomeRecommendation(
    val block: HomeRow,
    val id: UUID,
    val subject: String,
    val movies: List<MediaItem>,
)

@Singleton
class HomeRecommendationsRepository @Inject constructor(
    private val sessions: SessionManager,
    private val ageFilter: AgeFilter,
) {
    suspend fun load(
        libraries: List<Library>,
        limits: Map<HomeRow, HomeRecommendationLimits>,
    ): List<HomeRecommendation> = withContext(Dispatchers.IO) {
        val movieLibraries = libraries.filter { it.kind == LibraryKind.Movies }.map { KindLibrary(it.id, it.kind) }
        if (limits.isEmpty() || movieLibraries.isEmpty()) return@withContext emptyList()
        val session = sessions.session.value ?: return@withContext emptyList()
        val mapper = MediaMapper(session.api)
        val genres = async {
            limits[HomeRow.GenreRecommendations]?.let { limit ->
                runSuspendCatching { genreRows(session, mapper, movieLibraries, limit) }
                    .onFailure { Log.w(TAG, "Loading home genres failed", it) }
                    .getOrDefault(emptyList())
            }.orEmpty()
        }
        val personal = runSuspendCatching { personalRows(session, mapper, movieLibraries, limits) }
            .onFailure { Log.w(TAG, "Loading personal movie recommendations failed", it) }
            .getOrDefault(emptyList())
        personal + genres.await()
    }

    private suspend fun personalRows(
        session: Session,
        mapper: MediaMapper,
        libraries: List<KindLibrary>,
        limits: Map<HomeRow, HomeRecommendationLimits>,
    ): List<HomeRecommendation> {
        val movieLimit = PersonalBlocks.values.mapNotNull { limits[it]?.movies }.maxOrNull() ?: return emptyList()
        val response = session.api.movieApi.getMovieRecommendations(
            userId = session.userId,
            parentId = libraries.singleOrNull()?.id,
            fields = MovieFields,
            // Ask for spare candidates because some categories and films are filtered out below.
            categoryLimit = PERSONAL_CATEGORY_LIMIT,
            itemLimit = movieLimit * 2,
        ).content
        val categories = response.filter { PersonalBlocks[it.recommendationType]?.let(limits::containsKey) == true }
        val movies = screenMovies(mapper, categories.flatMap { it.items.orEmpty() }).associateBy { it.id }
        return categories.mapNotNull { category ->
            val block = PersonalBlocks.getValue(category.recommendationType)
            val title = category.baselineItemName?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val candidates = category.items.orEmpty().mapNotNull { movies[it.id] }
            if (candidates.isEmpty() || (ageFilter.hides && ageFilter.isLocked(category.categoryId))) {
                return@mapNotNull null
            }
            HomeRecommendation(block, category.categoryId, title, candidates)
        }
    }

    private suspend fun genreRows(
        session: Session,
        mapper: MediaMapper,
        libraries: List<KindLibrary>,
        limits: HomeRecommendationLimits,
    ): List<HomeRecommendation> = coroutineScope {
        val history = async { playedMovies(session, libraries) }
        val catalog = perLibrary(libraries) { library ->
            session.api.genreApi.getGenres(
                userId = session.userId,
                parentId = library.id,
                includeItemTypes = listOf(BaseItemKind.MOVIE),
                fields = listOf(ItemFields.ITEM_COUNTS),
                enableImages = false,
                enableTotalRecordCount = false,
            ).content.items
        }
        val scores = scoreHomeGenres(history.await())
        val ordered = mergeGenres(catalog.flatten())
            .filter { (it.movieCount ?: MIN_GENRE_MOVIES) >= MIN_GENRE_MOVIES }
            .sortedWith(
                compareByDescending<BaseItemDto> { scores[it.id] ?: 0 }
                    .thenByDescending { it.movieCount ?: 0 }
                    .thenBy { it.name }
                    .thenBy { it.id },
            )
        val shortlistSize = limits.rows + 1
        val shortlist = mutableListOf<HomeRecommendation>()
        val ages = ageFilter.limits()
        // Check a few genres in parallel. Eligibility uses the actual unwatched, accessible movies.
        for (batch in ordered.chunked(shortlistSize)) {
            val eligible = batch.map { genre ->
                async { genreRow(session, mapper, libraries, genre, limits.movies, ages) }
            }.awaitAll().filterNotNull()
            shortlist.addAll(eligible.take(shortlistSize - shortlist.size))
            if (shortlist.size == shortlistSize) break
        }
        rotateHomeGenres(shortlist, limits.rows, LocalDate.now())
    }

    private suspend fun playedMovies(session: Session, libraries: List<KindLibrary>): List<BaseItemDto> {
        val pages = perLibrary(libraries) { library ->
            session.api.libraryApi.getItems(
                userId = session.userId,
                parentId = library.id,
                recursive = true,
                includeItemTypes = listOf(BaseItemKind.MOVIE),
                filters = listOf(ItemFilter.IS_PLAYED),
                sortBy = listOf(ItemSortBy.DATE_PLAYED),
                sortOrder = listOf(SortOrder.DESCENDING),
                fields = listOf(ItemFields.GENRES),
                limit = HISTORY_LIMIT,
                enableUserData = true,
                enableImages = false,
                enableTotalRecordCount = false,
            ).content.items
        }
        return mergeLimited(pages, HISTORY_LIMIT, compareByDescending { it.userData?.lastPlayedDate })
    }

    private suspend fun genreRow(
        session: Session,
        mapper: MediaMapper,
        libraries: List<KindLibrary>,
        genre: BaseItemDto,
        movieLimit: Int,
        ages: AgeLimits?,
    ): HomeRecommendation? {
        val name = genre.name?.takeIf { it.isNotBlank() } ?: return null
        val pages = perLibrary(libraries) { library ->
            session.api.libraryApi.getItems(
                userId = session.userId,
                parentId = library.id,
                recursive = true,
                includeItemTypes = listOf(BaseItemKind.MOVIE),
                genreIds = listOf(genre.id),
                filters = listOf(ItemFilter.IS_UNPLAYED),
                maxOfficialRating = ages?.maxOfficialRating,
                hasOfficialRating = ages?.hasOfficialRating,
                sortBy = listOf(ItemSortBy.DATE_CREATED, ItemSortBy.SORT_NAME),
                sortOrder = listOf(SortOrder.DESCENDING, SortOrder.ASCENDING),
                fields = MovieFields + ItemFields.DATE_CREATED,
                limit = (movieLimit * 2).coerceAtLeast(MIN_GENRE_MOVIES),
                enableUserData = true,
                enableTotalRecordCount = false,
            ).content.items
        }
        val movies = screenMovies(mapper, pages.flatten().sortedWith(byDateCreatedDesc))
        return HomeRecommendation(HomeRow.GenreRecommendations, genre.id, name, movies)
            .takeIf { movies.size >= MIN_GENRE_MOVIES }
    }

    private suspend fun screenMovies(mapper: MediaMapper, movies: List<BaseItemDto>): List<MediaItem> =
        ageFilter.screen(
            movies.filter { it.type == BaseItemKind.MOVIE && it.userData?.played != true }
                .distinctBy { it.id }
                .map(mapper::homeItem),
        )

    private val Session.userId: UUID get() = UUID.fromString(user.userId)

    private companion object {
        const val TAG = "HomeRecommendations"
        const val HISTORY_LIMIT = 20
        const val MIN_GENRE_MOVIES = 6
        const val PERSONAL_CATEGORY_LIMIT = 32
        val MovieFields = listOf(ItemFields.OVERVIEW, ItemFields.GENRES, ItemFields.MEDIA_STREAMS)
        val PersonalBlocks = mapOf(
            RecommendationType.SIMILAR_TO_RECENTLY_PLAYED to HomeRow.HistoryRecommendations,
            RecommendationType.SIMILAR_TO_LIKED_ITEM to HomeRow.FavoriteRecommendations,
        )
    }
}

internal fun scoreHomeGenres(history: List<BaseItemDto>): Map<UUID, Int> = buildMap {
    for (movie in history) {
        val points = if (movie.userData?.isFavorite == true) 2 else 1
        for (genre in movie.genreItems.orEmpty().distinctBy { it.id }) put(genre.id, (get(genre.id) ?: 0) + points)
    }
}

private val GenreRotationStart = LocalDate.of(1970, 1, 5)

internal fun <T> rotateHomeGenres(
    shortlist: List<T>,
    visible: Int,
    date: LocalDate,
): List<T> {
    if (shortlist.size <= visible) return shortlist
    val week = ChronoUnit.WEEKS.between(GenreRotationStart, date)
    val offset = Math.floorMod(week, shortlist.size.toLong()).toInt()
    return shortlist.drop(offset) + shortlist.take(offset)
}

/** Limits each block in home order and reserves only the movies that a row actually displays. */
fun selectHomeRecommendations(
    candidates: List<HomeRecommendation>,
    rows: List<HomeRowChoice>,
): Map<HomeRow, List<HomeRecommendation>> = buildMap {
    val byBlock = candidates.groupBy { it.block }
    val used = HashSet<UUID>()
    for (choice in rows) {
        val block = choice.row
        val limits = choice.activeRecommendationLimits
        if (block == null || limits == null) continue
        val selected = mutableListOf<HomeRecommendation>()
        for (candidate in byBlock[block].orEmpty()) {
            val movies = candidate.movies.asSequence().filterNot { it.id in used }.distinctBy { it.id }
                .take(limits.movies).toList()
            if (movies.isNotEmpty()) {
                movies.mapTo(used) { it.id }
                selected += candidate.copy(movies = movies)
                if (selected.size == limits.rows) break
            }
        }
        if (selected.isNotEmpty()) put(block, selected)
    }
}
