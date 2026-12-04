package com.alhikmah.smms.server.security

import com.alhikmah.smms.security.TokenGenerator
import io.ktor.server.application.ApplicationCall

class CsrfService {
    fun newToken(): String = TokenGenerator.newToken(24)

    fun validate(call: ApplicationCall): Boolean {
        val cookie = call.request.cookies[CSRF_COOKIE] ?: return false
        val header = call.request.headers[CSRF_HEADER] ?: return false
        return TokenGenerator.constantTimeEquals(cookie, header)
    }

    companion object {
        const val CSRF_COOKIE = "smms_csrf"
        const val CSRF_HEADER = "X-CSRF-Token"
    }
}
