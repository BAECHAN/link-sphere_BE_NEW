package com.example.linksphere.global.exception

import com.fasterxml.jackson.annotation.JsonInclude
import io.swagger.v3.oas.annotations.media.Schema
import java.time.Instant

data class ErrorResponse(
    val status: Int,
    // 대부분 ErrorCode의 이름이고, Spring이 상태를 정하는 405·415 등은 목록에 없는 상태 이름이다
    @get:Schema(anyOf = [ErrorCode::class, String::class])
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
) {
    companion object {
        // 보조 생성자로 두지 않는다 - 생성자가 둘이면 Jackson이 선언 순서 대신 알파벳순으로 필드를 내보낸다
        fun from(
            code: ErrorCode,
            message: String,
            failedAttempts: Int? = null,
            maxAttempts: Int? = null,
            clientNetwork: String? = null,
        ): ErrorResponse = ErrorResponse(
            status = code.status.value(),
            code = code.name,
            message = message,
            failedAttempts = failedAttempts,
            maxAttempts = maxAttempts,
            clientNetwork = clientNetwork,
        )
    }
}
