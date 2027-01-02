package com.example.linksphere.global.exception

/** 올린 파일을 받지 않을 때. [reason]은 검사 함수의 값과 같다(infra `functions/image-processor/process.mjs`). 화면은 [code]로 안내를 고른다. */
class InvalidImageException(val reason: String) : RuntimeException("Invalid image: $reason") {
    val code: ErrorCode =
        when (reason) {
            "TOO_LARGE" -> ErrorCode.IMAGE_TOO_LARGE
            "TOO_MANY_PIXELS", "TOO_SLOW" -> ErrorCode.IMAGE_TOO_COMPLEX
            "TOO_MANY_FRAMES" -> ErrorCode.IMAGE_TOO_MANY_FRAMES
            else -> ErrorCode.INVALID_IMAGE
        }
}
