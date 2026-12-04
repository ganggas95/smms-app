package com.alhikmah.smms.server.dto

import kotlinx.serialization.Serializable

@Serializable
data class HealthResponse(
    val status: String,
    val version: String,
    val serverTime: String,
)

@Serializable
data class ErrorResponse(
    val error: ApiError,
)

@Serializable
data class ApiError(
    val code: String,
    val message: String,
    val fields: Map<String, String>? = null,
)
