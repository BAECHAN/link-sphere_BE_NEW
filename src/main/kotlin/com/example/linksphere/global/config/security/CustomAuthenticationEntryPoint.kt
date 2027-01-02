package com.example.linksphere.global.config.security

import com.example.linksphere.global.exception.ErrorCode
import com.example.linksphere.global.exception.ErrorResponse
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.MediaType
import org.springframework.security.core.AuthenticationException
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

@Component
class CustomAuthenticationEntryPoint(private val objectMapper: ObjectMapper) : AuthenticationEntryPoint {

    override fun commence(
        request: HttpServletRequest,
        response: HttpServletResponse,
        authException: AuthenticationException,
    ) {
        val exception = request.getAttribute("exception") as? String
        val errorCode =
            when (exception) {
                "TOKEN_EXPIRED" -> ErrorCode.TOKEN_EXPIRED
                "INVALID_TOKEN" -> ErrorCode.INVALID_TOKEN
                else -> ErrorCode.NOT_LOGGED_IN
            }

        val errorMessage =
            when (errorCode) {
                ErrorCode.TOKEN_EXPIRED -> "Access token has expired"
                ErrorCode.INVALID_TOKEN -> "Invalid access token"
                else -> "Authentication required"
            }

        val errorResponse = ErrorResponse.from(errorCode, errorMessage)

        response.status = errorCode.status.value()
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        response.characterEncoding = "UTF-8"
        response.writer.write(objectMapper.writeValueAsString(errorResponse))
        response.writer.flush()
        response.writer.close()
    }
}
