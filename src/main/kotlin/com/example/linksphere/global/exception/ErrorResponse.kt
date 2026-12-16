package com.example.linksphere.global.exception

import java.time.Instant

data class ErrorResponse(
    val status: Int,
    val code: String,
    val message: String,
    val timestamp: String = Instant.now().toString(),
)
