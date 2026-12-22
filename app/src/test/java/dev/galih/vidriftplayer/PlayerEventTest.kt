package dev.galih.vidriftplayer

import dev.galih.vidriftplayer.data.PlayerEvent
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerEventTest {

    @Test
    fun parsesFullStatePayload() {
        val json = JSONObject(
            """
            {
              "type": "vidrift:state",
              "tmdbId": "27205",
              "mediaType": "movie",
              "season": null,
              "episode": null,
              "paused": false,
              "currentTime": 812.4,
              "duration": 2884.1,
              "server": "vela",
              "subtitles": [{"value": "en", "label": "English"}]
            }
            """.trimIndent()
        )
        val event = PlayerEvent.fromJson(json)!!
        assertEquals("vidrift:state", event.type)
        assertEquals("27205", event.tmdbId)
        assertEquals("movie", event.mediaType)
        assertNull(event.season)
        assertNull(event.episode)
        assertEquals(812.4, event.currentTime!!, 0.0)
        assertEquals(2884.1, event.duration!!, 0.0)
        assertEquals(false, event.paused)
    }

    @Test
    fun acceptsNumericIdsAndStringNumbersFromEpisodeMessages() {
        val event = PlayerEvent.fromJson(
            JSONObject(
                """{"type":"vidrift:episode","tmdbId":84773,"mediaType":"TV","season":1,"episode":2,"currentTime":"17.5","paused":"true"}"""
            )
        )!!
        assertEquals("vidrift:episode", event.type)
        assertEquals("84773", event.tmdbId)
        assertEquals("tv", event.mediaType)
        assertEquals(1, event.season)
        assertEquals(2, event.episode)
        assertEquals(17.5, event.currentTime!!, 0.0)
        assertEquals(true, event.paused)
    }

    @Test
    fun omittedOrNullFieldsStayNull() {
        val event = PlayerEvent.fromJson(JSONObject("""{"type":"vidrift:paused","tmdbId":null,"currentTime":12.5}"""))!!
        assertEquals("vidrift:paused", event.type)
        assertNull(event.tmdbId)
        assertNull(event.mediaType)
        assertNull(event.season)
        assertNull(event.episode)
        assertNull(event.duration)
        assertNull(event.paused)
        assertEquals(12.5, event.currentTime!!, 0.0)
    }

    @Test
    fun ignoresObjectsWithoutUsableValues() {
        assertNull(PlayerEvent.fromJson(JSONObject("{}")))
        assertNull(PlayerEvent.fromJson(JSONObject("""{"type":"  "}""")))
        assertNull(PlayerEvent.fromJson(JSONObject("""{"type":123}""")))
    }

    @Test
    fun numericFieldsRejectGarbageWithoutThrowing() {
        val event = PlayerEvent.fromJson(
            JSONObject("""{"type":"vidrift:progress","tmdbId":"","season":"x","episode":1.9,"currentTime":"nope","duration":null,"paused":"maybe"}""")
        )!!
        assertNull(event.tmdbId)
        assertNull(event.season)
        assertEquals(1, event.episode)
        assertNull(event.currentTime)
        assertNull(event.duration)
        assertNull(event.paused)
    }

    @Test
    fun unknownMessageTypesStillParseForForwardCompatibility() {
        val event = PlayerEvent.fromJson(
            JSONObject("""{"type":"vidrift:providers","providers":[{"value":"vela","state":"ready"}]}""")
        )!!
        assertEquals("vidrift:providers", event.type)
        assertFalse(event.type == "vidrift:progress")
        assertTrue(event.type.startsWith("vidrift:"))
    }
}
