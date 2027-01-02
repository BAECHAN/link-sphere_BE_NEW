package com.example.linksphere.domain.upload

import com.example.linksphere.global.common.ApiResponse
import com.example.linksphere.global.common.getUserId
import com.example.linksphere.global.exception.ErrorCode
import com.example.linksphere.global.exception.RateLimitExceededException
import com.example.linksphere.global.ratelimit.RateLimitService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Duration
import java.util.UUID

@Tag(name = "업로드", description = "이미지 업로드 시작, 검사 결과 확인, 등록하지 않은 이미지 삭제")
@RestController
class ImageUploadController(
    private val imageUploadService: ImageUploadService,
    private val rateLimitService: RateLimitService,
) {

    companion object {
        // 검사 함수는 API와 동시 실행 자리 10개를 나눠 쓴다. 한 사람이 자리를 다 차지하지 못하게 1분 한도를 따로 둔다.
        // FE는 안내 문구에 두 숫자를 적는다(FE src/shared/config/texts.ts). 바꾸면 함께 고친다.
        private val BURST_WINDOW = Duration.ofMinutes(1)
        private const val BURST_LIMIT = 10
        private val HOURLY_WINDOW = Duration.ofHours(1)
        private const val HOURLY_LIMIT = 30
    }

    @Operation(
        summary = "이미지 업로드 시작",
        description = "파일을 직접 올릴 주소를 준다(10분 유효, 한 번만). 올릴 때 받은 형식의 Content-Type과 If-None-Match: *를 함께 보낸다. " +
            "실패: 400 INVALID_IMAGE · 400 IMAGE_TOO_LARGE · " +
            "429 UPLOAD_LIMIT_PER_MINUTE(회원당 1분 10장) · 429 UPLOAD_LIMIT_PER_HOUR(회원당 1시간 30장)",
    )
    @PostMapping("/upload/image")
    @ResponseStatus(HttpStatus.CREATED)
    fun createUpload(@RequestBody request: ImageUploadRequest, authentication: Authentication): ApiResponse<ImageUploadResponse> {
        val memberId = memberIdOf(authentication)
        // 1분 한도를 먼저 센다. 거꾸로 하면 1분 한도에 막힌 시도도 한 시간 몫을 쓴다.
        consume("upload-burst:member:$memberId", BURST_LIMIT, BURST_WINDOW, ErrorCode.UPLOAD_LIMIT_PER_MINUTE)
        consume("upload:member:$memberId", HOURLY_LIMIT, HOURLY_WINDOW, ErrorCode.UPLOAD_LIMIT_PER_HOUR)
        return ApiResponse(HttpStatus.CREATED.value(), "이미지 업로드 주소 발급 성공", imageUploadService.createUpload(memberId, request))
    }

    @Operation(
        summary = "이미지 검사 결과 확인",
        description = "READY가 될 때까지 반복해서 부른다. 실패: 400 INVALID_IMAGE · 400 IMAGE_TOO_LARGE · 400 IMAGE_TOO_COMPLEX · " +
            "400 IMAGE_TOO_MANY_FRAMES · 404 UPLOADED_IMAGE_NOT_FOUND",
    )
    @PostMapping("/upload/image/{uploadId}/complete")
    fun complete(@PathVariable uploadId: UUID, authentication: Authentication): ApiResponse<ImageUploadStatusResponse> = ApiResponse(HttpStatus.OK.value(), "이미지 검사 상태 조회 성공", imageUploadService.complete(memberIdOf(authentication), uploadId))

    @Operation(
        summary = "등록하지 않은 이미지 삭제",
        description = "올린 뒤 댓글·프로필에 쓰지 않기로 한 이미지를 지운다. 검사 중이거나 거절됐거나 쓰이고 있으면 지우지 않고 200으로 답한다. " +
            "실패: 404 UPLOADED_IMAGE_NOT_FOUND",
    )
    @DeleteMapping("/upload/image/{uploadId}")
    fun delete(@PathVariable uploadId: UUID, authentication: Authentication): ApiResponse<Unit> {
        imageUploadService.delete(memberIdOf(authentication), uploadId)
        return ApiResponse(HttpStatus.OK.value(), "이미지 삭제 성공", Unit)
    }

    // 화면이 "1분에 10장"과 "한 시간에 30장"을 구분해 안내하도록 한도마다 다른 code로 바꾼다.
    private fun consume(bucketKey: String, limit: Int, window: Duration, code: ErrorCode) {
        try {
            rateLimitService.consume(bucketKey, limit, window)
        } catch (e: RateLimitExceededException) {
            throw RateLimitExceededException(e.message.orEmpty(), e.retryAfterSeconds, code)
        }
    }

    private fun memberIdOf(authentication: Authentication): UUID = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
}
