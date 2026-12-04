package com.alhikmah.smms.server.security

import io.ktor.http.Cookie
import io.ktor.server.application.ApplicationCall

object AuthCookies {
    const val SESSION_COOKIE = "smms_session"
    const val CSRF_COOKIE = CsrfService.CSRF_COOKIE
    const val CSRF_HEADER = CsrfService.CSRF_HEADER

    fun setSession(call: ApplicationCall, token: String, maxAgeSeconds: Int) {
        call.response.cookies.append(
            Cookie(
                name = SESSION_COOKIE,
                value = token,
                maxAge = maxAgeSeconds,
                path = "/",
                httpOnly = true,
                secure = false,
                extensions = mapOf("SameSite" to "Strict"),
            ),
        )
    }

    fun setCsrf(call: ApplicationCall, token: String, maxAgeSeconds: Int) {
        call.response.cookies.append(
            Cookie(
                name = CSRF_COOKIE,
                value = token,
                maxAge = maxAgeSeconds,
                path = "/",
                httpOnly = false,
                secure = false,
                extensions = mapOf("SameSite" to "Strict"),
            ),
        )
    }

    fun clear(call: ApplicationCall) {
        call.response.cookies.append(
            Cookie(
                name = SESSION_COOKIE,
                value = "",
                maxAge = 0,
                path = "/",
                httpOnly = true,
                extensions = mapOf("SameSite" to "Strict"),
            ),
        )
        call.response.cookies.append(
            Cookie(
                name = CSRF_COOKIE,
                value = "",
                maxAge = 0,
                path = "/",
                httpOnly = false,
                extensions = mapOf("SameSite" to "Strict"),
            ),
        )
    }
}
