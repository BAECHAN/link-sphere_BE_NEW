package com.example.linksphere.global.exception

import com.fasterxml.jackson.annotation.JsonInclude
import java.time.Instant

data class ErrorResponse(
    val status: Int,
    val code: String,
    val message: String,
    val timestamp: String = Instant.now().toString(),
    // 비밀번호를 틀린 응답에만 있다(INVALID_CREDENTIALS, PASSWORD_LOCKED)
    @get:JsonInclude(JsonInclude.Include.NON_NULL)
    val failedAttempts: Int? = null,
    @get:JsonInclude(JsonInclude.Include.NON_NULL)
    val maxAttempts: Int? = null,
    // 관리자 사이트에 허용하지 않은 주소라는 응답에만 있다(ADMIN_NETWORK_NOT_ALLOWED). 목록에 넣을 요청자의 주소다
    @get:JsonInclude(JsonInclude.Include.NON_NULL)
    val clientNetwork: String? = null,
)
