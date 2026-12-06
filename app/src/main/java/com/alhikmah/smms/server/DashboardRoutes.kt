package com.alhikmah.smms.server

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.request.path
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing

private val PLACEHOLDER_HTML = """
<!doctype html>
<html lang="id">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>SMMS</title>
  <style>
    body { background:#06131a; color:#e5f4f7; font-family:system-ui,sans-serif;
           display:flex; min-height:100vh; align-items:center; justify-content:center; margin:0; }
    main { max-width:520px; padding:32px; }
    h1 { margin:0 0 8px; color:#2dd4bf; }
    p { line-height:1.6; color:#b8ced4; }
    code { background:#0b2230; padding:2px 6px; border-radius:6px; }
  </style>
</head>
<body>
  <main>
    <h1>SMMS</h1>
    <p>Server lokal berjalan, tetapi bundle dashboard belum tersedia di perangkat.</p>
    <p>Build dashboard lalu pasang ulang APK. API kesehatan tersedia di
       <code>/api/v1/health</code>.</p>
  </main>
</body>
</html>
""".trimIndent()

/**
 * Serves the Vite dashboard from Android assets, with an SPA fallback for client-side routes.
 * [readAsset] returns null when the asset is missing.
 */
fun Application.dashboardRoutes(readAsset: (String) -> ByteArray?) {
    routing {
        get("/") {
            respondAsset(call, readAsset, "index.html")
        }
        get("/assets/{path...}") {
            val path = call.request.path().removePrefix("/").trimStart('/')
            respondAsset(call, readAsset, path)
        }
        get("/fonts/{path...}") {
            val path = call.request.path().removePrefix("/").trimStart('/')
            respondAsset(call, readAsset, path)
        }
        get("/{path...}") {
            val path = call.request.path().removePrefix("/").trimStart('/')
            if (path.startsWith("api/")) {
                call.respond(HttpStatusCode.NotFound)
            } else {
                respondAsset(call, readAsset, "index.html")
            }
        }
    }
}

private suspend fun respondAsset(
    call: ApplicationCall,
    readAsset: (String) -> ByteArray?,
    assetPath: String,
) {
    val safePath = assetPath.replace('\\', '/').removePrefix("/")
    if (safePath.contains("..")) {
        call.respond(HttpStatusCode.NotFound)
        return
    }
    if (safePath == "index.html") {
        val bytes = readAsset(safePath)
        call.response.header(HttpHeaders.CacheControl, "no-store")
        if (bytes == null) {
            call.respondText(PLACEHOLDER_HTML, ContentType.Text.Html, HttpStatusCode.OK)
        } else {
            call.respondBytes(bytes, ContentType.Text.Html.withParameter("charset", "utf-8"))
        }
        return
    }

    val bytes = readAsset(safePath)
    if (bytes == null) {
        call.respond(HttpStatusCode.NotFound)
        return
    }
    call.response.header(HttpHeaders.CacheControl, "public, max-age=31536000, immutable")
    call.respondBytes(bytes, contentTypeFor(safePath))
}

private fun contentTypeFor(path: String): ContentType =
    when (path.substringAfterLast('.', "").lowercase()) {
        "html" -> ContentType.Text.Html
        "js", "mjs" -> ContentType.parse("application/javascript; charset=utf-8")
        "css" -> ContentType.parse("text/css; charset=utf-8")
        "json" -> ContentType.parse("application/json; charset=utf-8")
        "svg" -> ContentType.parse("image/svg+xml")
        "png" -> ContentType.Image.PNG
        "webp" -> ContentType.parse("image/webp")
        "jpg", "jpeg" -> ContentType.Image.JPEG
        "ico" -> ContentType.parse("image/x-icon")
        "woff2" -> ContentType.parse("font/woff2")
        "ttf" -> ContentType.parse("font/ttf")
        "txt" -> ContentType.Text.Plain.withParameter("charset", "utf-8")
        else -> ContentType.Application.OctetStream
    }
