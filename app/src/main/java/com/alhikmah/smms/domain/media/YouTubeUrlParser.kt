package com.alhikmah.smms.domain.media

import java.net.URI

data class YouTubeEmbed(
    val canonicalUrl: String,
    val videoId: String? = null,
    val channelId: String? = null,
)

/**
 * Accepts only official YouTube watch/live/embed URLs and normalizes them to an embed URL. It never
 * extracts or resolves a media stream; playback is done by the official WebView embed.
 */
object YouTubeUrlParser {
    private val HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be")
    private val VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")
    private val CHANNEL_ID = Regex("^UC[A-Za-z0-9_-]{20,}$")

    fun parse(input: String): YouTubeEmbed? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        if (VIDEO_ID.matches(trimmed)) {
            return YouTubeEmbed("https://www.youtube.com/embed/$trimmed", videoId = trimmed)
        }
        if (CHANNEL_ID.matches(trimmed)) {
            return YouTubeEmbed(
                "https://www.youtube.com/embed/live_stream?channel=$trimmed",
                channelId = trimmed,
            )
        }
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (uri.scheme?.lowercase() != "https") return null
        val host = uri.host?.lowercase() ?: return null
        if (host !in HOSTS) return null

        if (host == "youtu.be") {
            val id = uri.path.trim('/').substringBefore('/')
            return video(id)
        }
        val segments = uri.path.trim('/').split('/').filter { it.isNotBlank() }
        if (segments.isEmpty()) return null
        return when (segments[0].lowercase()) {
            "watch" -> video(queryParam(uri.rawQuery, "v"))
            "embed" -> {
                if (segments.size >= 2 && segments[1] == "live_stream") {
                    val channel = queryParam(uri.rawQuery, "channel")
                    if (channel != null && CHANNEL_ID.matches(channel)) {
                        YouTubeEmbed(
                            "https://www.youtube.com/embed/live_stream?channel=$channel",
                            channelId = channel,
                        )
                    } else {
                        null
                    }
                } else {
                    video(segments.getOrNull(1))
                }
            }
            "live" -> video(segments.getOrNull(1))
            "shorts" -> video(segments.getOrNull(1))
            else -> null
        }
    }

    private fun video(id: String?): YouTubeEmbed? {
        if (id == null || !VIDEO_ID.matches(id)) return null
        return YouTubeEmbed("https://www.youtube.com/embed/$id", videoId = id)
    }

    private fun queryParam(query: String?, name: String): String? =
        query.orEmpty()
            .split('&')
            .mapNotNull { part ->
                val pieces = part.split('=', limit = 2)
                if (pieces.size == 2 && pieces[0] == name) pieces[1] else null
            }
            .firstOrNull()
}
