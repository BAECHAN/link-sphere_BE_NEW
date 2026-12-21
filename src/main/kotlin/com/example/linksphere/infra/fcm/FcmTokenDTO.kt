package com.example.linksphere.infra.fcm

import jakarta.validation.constraints.NotBlank

data class RegisterFcmTokenRequest(
    @field:NotBlank val token: String, // Firebase 등록 토큰이 아니라 FID(Firebase Installation ID)다(TableFcmToken.token)
    val platform: String = "WEB", // WEB, ANDROID, IOS
)

data class DeleteFcmTokenRequest(
    @field:NotBlank val token: String,
)
