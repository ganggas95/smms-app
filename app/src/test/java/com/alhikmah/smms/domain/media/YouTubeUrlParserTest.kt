package com.alhikmah.smms.domain.media

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class YouTubeUrlParserTest {
    @Test
    fun `normalizes watch short and live URLs`() {
        assertEquals(
            "https://www.youtube.com/embed/dQw4w9WgXcQ",
            YouTubeUrlParser.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ")?.canonicalUrl,
        )
        assertEquals(
            "https://www.youtube.com/embed/dQw4w9WgXcQ",
            YouTubeUrlParser.parse("https://youtu.be/dQw4w9WgXcQ?t=10")?.canonicalUrl,
        )
        assertEquals(
            "https://www.youtube.com/embed/dQw4w9WgXcQ",
            YouTubeUrlParser.parse("https://www.youtube.com/live/dQw4w9WgXcQ")?.canonicalUrl,
        )
        assertEquals(
            "https://www.youtube.com/embed/dQw4w9WgXcQ",
            YouTubeUrlParser.parse("https://www.youtube.com/embed/dQw4w9WgXcQ")?.canonicalUrl,
        )
    }

    @Test
    fun `accepts raw video and channel identifiers`() {
        assertEquals("dQw4w9WgXcQ", YouTubeUrlParser.parse("dQw4w9WgXcQ")?.videoId)
        val channel = "UC" + "a".repeat(22)
        assertEquals(
            "https://www.youtube.com/embed/live_stream?channel=$channel",
            YouTubeUrlParser.parse(channel)?.canonicalUrl,
        )
    }

    @Test
    fun `rejects non-YouTube and insecure URLs`() {
        assertNull(YouTubeUrlParser.parse("http://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(YouTubeUrlParser.parse("https://example.com/watch?v=dQw4w9WgXcQ"))
        assertNull(YouTubeUrlParser.parse("https://www.youtube.com/watch?v=bad"))
        assertNull(YouTubeUrlParser.parse("https://www.youtube.com/playlist?list=PL123"))
        assertNull(YouTubeUrlParser.parse(""))
    }
}
