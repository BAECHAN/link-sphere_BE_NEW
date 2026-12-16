package com.example.linksphere.global.common

import java.time.Instant

data class ApiResponse<T>(
    val status: Int,
    val message: String,
    val data: T,
    val timestamp: String = Instant.now().toString(),
)
