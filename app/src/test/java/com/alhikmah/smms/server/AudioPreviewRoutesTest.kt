package com.alhikmah.smms.server

import com.alhikmah.smms.domain.media.AudioPreviewPlayer
import com.alhikmah.smms.domain.media.AudioPreviewStartResult
import com.alhikmah.smms.domain.media.AudioPreviewState
import com.alhikmah.smms.domain.model.MediaAsset
import com.alhikmah.smms.domain.model.MediaKind
import com.alhikmah.smms.domain.model.MediaSourceType
import com.alhikmah.smms.server.dto.AuthResponse
import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

class AudioPreviewRoutesTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `audio preview starts, reports status, and stops`() = testApplication {
        val player = FakeAudioPreviewPlayer()
        val fixture = TestFixture(audioPreview = player)
        runBlocking { fixture.seedAdmin() }
        fixture.media.seedAsset(audioAsset())
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val started = client.post("/api/v1/media/assets/audio-1/play-on-tv") {
            header("X-CSRF-Token", csrf)
        }
        assertEquals(HttpStatusCode.Accepted, started.status)
        assertTrue(started.bodyAsText().contains("\"state\":\"PLAYING\""))
        assertTrue(started.bodyAsText().contains("Tarhim Subuh"))
        assertEquals("audio-1", player.played.single().id)

        val status = client.get("/api/v1/media/audio-preview")
        assertEquals(HttpStatusCode.OK, status.status)
        assertTrue(status.bodyAsText().contains("\"assetId\":\"audio-1\""))

        val stopped = client.delete("/api/v1/media/audio-preview") {
            header("X-CSRF-Token", csrf)
        }
        assertEquals(HttpStatusCode.NoContent, stopped.status)
        assertEquals(1, player.stopCount)
        assertTrue(fixture.store.audit.any { it.action == "AUDIO_PREVIEW_TV_START" })
        assertTrue(fixture.store.audit.any { it.action == "AUDIO_PREVIEW_TV_STOP" })
    }

    @Test
    fun `scheduled audio blocks a tv preview`() = testApplication {
        val player = FakeAudioPreviewPlayer(
            result = AudioPreviewStartResult.SCHEDULED_AUDIO_ACTIVE,
        )
        val fixture = TestFixture(audioPreview = player)
        runBlocking { fixture.seedAdmin() }
        fixture.media.seedAsset(audioAsset())
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val response = client.post("/api/v1/media/assets/audio-1/play-on-tv") {
            header("X-CSRF-Token", csrf)
        }

        assertEquals(HttpStatusCode.Conflict, response.status)
        assertTrue(response.bodyAsText().contains("Audio terjadwal"))
        assertTrue(player.played.isEmpty())
    }

    @Test
    fun `invalid or missing assets are rejected`() = testApplication {
        val player = FakeAudioPreviewPlayer()
        val fixture = TestFixture(audioPreview = player)
        runBlocking { fixture.seedAdmin() }
        fixture.media.seedAsset(audioAsset())
        fixture.media.seedAsset(
            MediaAsset(
                id = "video-1",
                kind = MediaKind.VIDEO,
                title = "Video",
                sourceType = MediaSourceType.URL,
                url = "https://example.com/video.mp4",
            ),
        )
        fixture.media.seedAsset(
            MediaAsset(
                id = "empty-audio",
                kind = MediaKind.AUDIO,
                title = "Tanpa sumber",
                sourceType = MediaSourceType.FILE,
            ),
        )
        application { smmsApiModule(fixture.api) }
        val client = cookieClient()
        val csrf = login(client)

        val missing = client.post("/api/v1/media/assets/nope/play-on-tv") {
            header("X-CSRF-Token", csrf)
        }
        assertEquals(HttpStatusCode.NotFound, missing.status)

        val video = client.post("/api/v1/media/assets/video-1/play-on-tv") {
            header("X-CSRF-Token", csrf)
        }
        assertEquals(HttpStatusCode.BadRequest, video.status)

        val empty = client.post("/api/v1/media/assets/empty-audio/play-on-tv") {
            header("X-CSRF-Token", csrf)
        }
        assertEquals(HttpStatusCode.NotFound, empty.status)
        assertTrue(player.played.isEmpty())
    }

    @Test
    fun `audio preview endpoints require auth and csrf`() = testApplication {
        val fixture = TestFixture(audioPreview = FakeAudioPreviewPlayer())
        runBlocking { fixture.seedAdmin() }
        fixture.media.seedAsset(audioAsset())
        application { smmsApiModule(fixture.api) }

        val unauth = cookieClient()
        assertEquals(
            HttpStatusCode.Unauthorized,
            unauth.get("/api/v1/media/audio-preview").status,
        )

        login(unauth)
        val noCsrf = unauth.post("/api/v1/media/assets/audio-1/play-on-tv")
        assertEquals(HttpStatusCode.Forbidden, noCsrf.status)
    }

    private fun audioAsset(): MediaAsset = MediaAsset(
        id = "audio-1",
        kind = MediaKind.AUDIO,
        title = "Tarhim Subuh",
        sourceType = MediaSourceType.URL,
        url = "https://example.com/tarhim.mp3",
        mimeType = "audio/mpeg",
    )

    private fun ApplicationTestBuilder.cookieClient(): HttpClient = createClient {
        install(HttpCookies) { storage = AcceptAllCookiesStorage() }
    }

    private suspend fun login(client: HttpClient): String {
        val response = client.post("/api/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"username":"admin","password":"password123"}""")
        }
        assertEquals(HttpStatusCode.OK, response.status)
        return json.decodeFromString<AuthResponse>(response.bodyAsText()).csrfToken
    }
}

private class FakeAudioPreviewPlayer(
    var result: AudioPreviewStartResult = AudioPreviewStartResult.STARTED,
) : AudioPreviewPlayer {
    private val mutableState = MutableStateFlow(AudioPreviewState())
    override val state = mutableState.asStateFlow()
    val played = mutableListOf<MediaAsset>()
    var stopCount = 0

    override fun play(asset: MediaAsset): AudioPreviewStartResult {
        if (result == AudioPreviewStartResult.STARTED) {
            played += asset
            mutableState.value = AudioPreviewState(
                assetId = asset.id,
                title = asset.title,
                startedAt = 1L,
            )
        }
        return result
    }

    override fun stop() {
        stopCount += 1
        mutableState.value = AudioPreviewState()
    }
}
