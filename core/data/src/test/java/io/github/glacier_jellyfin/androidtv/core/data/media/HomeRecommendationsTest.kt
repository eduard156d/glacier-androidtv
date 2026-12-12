package io.github.glacier_jellyfin.androidtv.core.data.media

import io.github.glacier_jellyfin.androidtv.core.data.settings.HomeRecommendationLimits
import io.github.glacier_jellyfin.androidtv.core.data.settings.HomeRow
import io.github.glacier_jellyfin.androidtv.core.data.settings.HomeRowChoice
import java.time.LocalDate
import java.util.UUID
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.NameGuidPair
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HomeRecommendationsTest {

    @Test
    fun `the first visible block keeps shared movies and leaves unused movies for later blocks`() {
        val history = HomeRow.HistoryRecommendations
        val favorites = HomeRow.FavoriteRecommendations
        val genres = HomeRow.GenreRecommendations
        val a = movie(1)
        val b = movie(2)
        val c = movie(3)
        val candidates = listOf(
            HomeRecommendation(history, id(10), "Watched", listOf(a, b)),
            HomeRecommendation(favorites, id(11), "Favorite", listOf(a)),
            HomeRecommendation(genres, id(12), "Drama", listOf(b, c)),
        )
        val rows = listOf(
            HomeRowChoice(favorites, shown = false),
            HomeRowChoice(genres, recommendations = HomeRecommendationLimits(rows = 1, movies = 1)),
            HomeRowChoice(history),
        )

        val selected = selectHomeRecommendations(candidates, rows)
        assertEquals(listOf(genres, history), selected.keys.toList())
        assertEquals(listOf(a), selected.getValue(history).single().movies)
        assertEquals(listOf(b), selected.getValue(genres).single().movies)
        assertFalse(favorites in selected)

        val historyFirst = selectHomeRecommendations(candidates, rows.reversed())
        assertEquals(listOf(a, b), historyFirst.getValue(history).single().movies)
        assertEquals(listOf(c), historyFirst.getValue(genres).single().movies)
    }

    @Test
    fun `genre scores count each genre once per movie and give favorites two points`() {
        val drama = NameGuidPair(name = "Drama", id = id(4))
        val scienceFiction = NameGuidPair(name = "Science Fiction", id = id(5))
        val history = listOf(
            BaseItemDto(
                id = id(1),
                type = BaseItemKind.MOVIE,
                genreItems = listOf(drama, scienceFiction, scienceFiction),
                userData = UserItemDataDto(
                    playbackPositionTicks = 0,
                    playCount = 1,
                    isFavorite = true,
                    played = true,
                    key = "favorite",
                    itemId = id(1),
                ),
            ),
            BaseItemDto(id = id(2), type = BaseItemKind.MOVIE, genreItems = listOf(drama)),
        )
        assertEquals(mapOf(drama.id to 3, scienceFiction.id to 2), scoreHomeGenres(history))
    }

    @Test
    fun `the spare genre rotates only when a new week starts`() {
        val genres = listOf("Drama", "Crime", "Science Fiction", "Action", "Comedy")
        val monday = LocalDate.of(2026, 12, 7)
        val thisWeek = rotateHomeGenres(genres, visible = 4, date = monday)
        assertEquals(thisWeek, rotateHomeGenres(genres, visible = 4, date = monday.plusDays(6)))
        val nextWeek = rotateHomeGenres(genres, visible = 4, date = monday.plusWeeks(1))
        assertEquals(thisWeek.drop(1) + thisWeek.first(), nextWeek)
        assertEquals(genres, rotateHomeGenres(genres, visible = 5, date = monday.plusWeeks(1)))
    }

    private fun id(number: Int) = UUID(0, number.toLong())

    private fun movie(number: Int) = MediaItem(
        id = id(number),
        kind = ItemKind.Movie,
        title = "Movie $number",
        sortName = null,
        year = null,
        communityRating = null,
        officialRating = null,
        runtimeMinutes = null,
        genres = emptyList(),
        overview = null,
        parentTitle = null,
        seasonNumber = null,
        episodeNumber = null,
        progress = null,
        remainingMinutes = null,
        unwatchedCount = null,
        isFavorite = false,
        played = false,
        childCount = null,
        quality = null,
        posterUrl = null,
        thumbUrl = null,
        backdropUrl = null,
    )
}
