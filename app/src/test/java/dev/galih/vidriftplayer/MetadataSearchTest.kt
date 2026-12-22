package dev.galih.vidriftplayer

import dev.galih.vidriftplayer.data.EmbedParseResult
import dev.galih.vidriftplayer.data.EmbedUrlParser
import dev.galih.vidriftplayer.data.MetadataSearch
import dev.galih.vidriftplayer.data.SearchItem
import dev.galih.vidriftplayer.data.SearchOutcome
import dev.galih.vidriftplayer.data.mergeSearchResults
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataSearchTest {

    @Test
    fun parsesTmdbMoviesAndTvIntoPlayableTargets() {
        val json = JSONObject(
            """
            {
              "page": 1,
              "results": [
                {
                  "media_type": "movie",
                  "id": 157336,
                  "title": "Interstellar",
                  "release_date": "2014-11-04",
                  "backdrop_path": "/8sNiAPPYU14PUepFNeSNGUTiHW.jpg",
                  "poster_path": "/yQvGrMoipbRoddT0ZR8tPoR7NfX.jpg"
                },
                {
                  "media_type": "person",
                  "id": 123,
                  "name": "Some Actor"
                },
                {
                  "media_type": "tv",
                  "id": 66732,
                  "name": "Stranger Things",
                  "first_air_date": "2016-07-15",
                  "backdrop_path": null,
                  "poster_path": "/uOOtwVbSr4QDjAGIifLDwpb2Pdl.jpg"
                }
              ]
            }
            """.trimIndent()
        )
        val items = MetadataSearch.parseTmdbResults(json)
        assertEquals(2, items.size)

        val movie = items[0]
        assertEquals("tmdb:movie:157336", movie.key)
        assertEquals("Interstellar", movie.title)
        assertEquals("Film · 2014", movie.meta)
        assertEquals("https://image.tmdb.org/t/p/w780/8sNiAPPYU14PUepFNeSNGUTiHW.jpg", movie.imageUrl)
        assertNull(movie.backdropRes)
        assertEquals("https://embed.vidrift.net/embed/movie/157336", movie.target.baseUrl)
        assertEquals("Interstellar", movie.target.title)
        assertEquals("Movie", movie.target.subtitle)
        assertEquals("tmdb:157336", movie.initialKey)

        val tv = items[1]
        assertEquals("tmdb:tv:66732", tv.key)
        assertEquals("Stranger Things", tv.title)
        assertEquals("Series · 2016", tv.meta)
        assertEquals("https://image.tmdb.org/t/p/w500/uOOtwVbSr4QDjAGIifLDwpb2Pdl.jpg", tv.imageUrl)
        assertEquals("https://embed.vidrift.net/embed/tv/66732/1/1", tv.target.baseUrl)
        assertEquals("Season 1 · Episode 1", tv.target.subtitle)
        assertEquals("tmdb:66732:1:1", tv.initialKey)
    }

    @Test
    fun parsesAniListTvAndAnimeFilmsAndSkipsAdultEntries() {
        val json = JSONObject(
            """
            {
              "data": {
                "Page": {
                  "media": [
                    {
                      "id": 101922,
                      "title": {"romaji": "Kimetsu no Yaiba", "english": "Demon Slayer: Kimetsu no Yaiba", "native": null},
                      "seasonYear": 2019,
                      "format": "TV",
                      "isAdult": false,
                      "coverImage": {"large": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx101922.jpg"},
                      "bannerImage": null
                    },
                    {
                      "id": 112151,
                      "title": {"romaji": "Mugen Train", "english": null, "native": null},
                      "seasonYear": 2020,
                      "format": "MOVIE",
                      "isAdult": false,
                      "coverImage": {"large": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx112151.jpg"},
                      "bannerImage": null
                    },
                    {
                      "id": 999,
                      "title": {"romaji": "Adult Show", "english": "Adult Show"},
                      "seasonYear": 2020,
                      "format": "TV",
                      "isAdult": true,
                      "coverImage": {"large": "https://example.invalid/x.jpg"}
                    }
                  ]
                }
              }
            }
            """.trimIndent()
        )
        val items = MetadataSearch.parseAniListResults(json)
        assertEquals(2, items.size)

        val tv = items[0]
        assertEquals("anilist:101922", tv.key)
        assertEquals("Demon Slayer: Kimetsu no Yaiba", tv.title)
        assertEquals("Anime · 2019", tv.meta)
        assertEquals("https://embed.vidrift.net/embed/anilist/101922/1", tv.target.baseUrl)
        assertEquals("Anime · Episode 1", tv.target.subtitle)
        assertNull(tv.initialKey)
        assertNotNull(tv.imageUrl)

        val film = items[1]
        assertEquals("anilist:112151", film.key)
        assertEquals("Mugen Train", film.title)
        assertEquals("Anime film · 2020", film.meta)
        assertEquals("https://embed.vidrift.net/embed/anilist/112151", film.target.baseUrl)
        assertEquals("Anime film", film.target.subtitle)
        assertNull(film.initialKey)
    }

    @Test
    fun mergeKeepsLocalFirstAndRemovesSameTitleAndYearDuplicates() {
        fun local(title: String, meta: String, url: String): SearchItem {
            val target = (EmbedUrlParser.parse(url) as EmbedParseResult.Success).target
            return SearchItem("catalog:${title.lowercase()}", title, meta, null, 1, target, target.knownKey, 0.0)
        }
        val localItems = listOf(
            local("Attack on Titan", "Series · 2013", "https://embed.vidrift.net/embed/tv/1429/1/1"),
            local("Demon Slayer", "Anime · 2019", "https://embed.vidrift.net/embed/tv/85937/1/1")
        )
        val tmdbDup = localItems[0].copy(key = "tmdb:tv:1429", meta = "Series · 2013", initialKey = "tmdb:1429:1:1")
        val tmdbNew = local("Interstellar", "Film · 2014", "https://embed.vidrift.net/embed/movie/157336").copy(key = "tmdb:movie:157336")
        val anilistDup = localItems[1].copy(key = "anilist:101922", meta = "Anime · 2019")
        val anilistNew = local("One Piece", "Anime · 1999", "https://embed.vidrift.net/embed/anilist/21/150").copy(key = "anilist:21")

        val merged = mergeSearchResults(
            localItems,
            SearchOutcome(
                tmdbItems = listOf(tmdbDup, tmdbNew),
                aniListItems = listOf(anilistDup, anilistNew),
                tmdbSucceeded = true,
                aniListSucceeded = true
            )
        )
        assertEquals(
            listOf("catalog:attack on titan", "catalog:demon slayer", "tmdb:movie:157336", "anilist:21"),
            merged.map { it.key }
        )
        assertTrue(mergeSearchResults(localItems, null).size == 2)
    }
}
