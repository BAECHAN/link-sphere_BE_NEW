package com.example.linksphere.domain.upload

import com.example.linksphere.domain.auth.MemberSessionService
import com.example.linksphere.global.exception.InvalidImageException
import com.example.linksphere.global.exception.RateLimitExceededException
import com.example.linksphere.global.exception.UploadedImageNotFoundException
import com.example.linksphere.global.ratelimit.RateLimitService
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.context.annotation.ComponentScan
import org.springframework.context.annotation.FilterType
import org.springframework.http.MediaType
import org.springframework.security.test.context.support.WithMockUser
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.security.web.SecurityFilterChain
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.Duration
import java.util.UUID

@WebMvcTest(
    controllers = [ImageUploadController::class],
    excludeFilters =
    [
        ComponentScan.Filter(
            type = FilterType.ASSIGNABLE_TYPE,
            classes = [SecurityFilterChain::class],
        ),
    ],
)
class ImageUploadControllerTest {

    @Autowired private lateinit var mockMvc: MockMvc

    @MockitoBean private lateinit var imageUploadService: ImageUploadService

    @MockitoBean private lateinit var rateLimitService: RateLimitService

    @MockitoBean private lateinit var memberSessionService: MemberSessionService

    @Test
    @WithMockUser(username = MEMBER_ID)
    fun `업로드를 시작하면 id와 올릴 주소를 201로 준다`() {
        `when`(imageUploadService.createUpload(UUID.fromString(MEMBER_ID), ImageUploadRequest("image/png", 123)))
            .thenReturn(ImageUploadResponse(UPLOAD_ID, "https://quarantine.example/put"))

        start()
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.data.uploadId").value(UPLOAD_ID.toString()))
            .andExpect(jsonPath("$.data.uploadUrl").value("https://quarantine.example/put"))
    }

    @ParameterizedTest
    @CsvSource(
        "upload-burst:member:$MEMBER_ID, 10, PT1M, UPLOAD_LIMIT_PER_MINUTE",
        "upload:member:$MEMBER_ID, 30, PT1H, UPLOAD_LIMIT_PER_HOUR",
    )
    @WithMockUser(username = MEMBER_ID)
    fun `한도마다 다른 code와 남은 시간을 429로 준다`(bucketKey: String, limit: Int, window: Duration, code: String) {
        doThrow(RateLimitExceededException("Too many requests", retryAfterSeconds = 40))
            .`when`(rateLimitService).consume(bucketKey, limit, window)

        start()
            .andExpect(status().isTooManyRequests)
            .andExpect(jsonPath("$.code").value(code))
            .andExpect(header().string("Retry-After", "40"))

        verifyNoInteractions(imageUploadService)
    }

    @ParameterizedTest
    @CsvSource(
        "NOT_IMAGE, INVALID_IMAGE",
        "TOO_LARGE, IMAGE_TOO_LARGE",
        "TOO_MANY_PIXELS, IMAGE_TOO_COMPLEX",
        "TOO_SLOW, IMAGE_TOO_COMPLEX",
        "TOO_MANY_FRAMES, IMAGE_TOO_MANY_FRAMES",
        // 검사 함수가 먼저 바뀌어 모르는 이유가 와도 500이 되지 않는다
        "SOMETHING_NEW, INVALID_IMAGE",
    )
    @WithMockUser(username = MEMBER_ID)
    fun `거절 이유마다 다른 code를 400으로 준다`(reason: String, code: String) {
        `when`(imageUploadService.complete(UUID.fromString(MEMBER_ID), UPLOAD_ID)).thenThrow(InvalidImageException(reason))

        complete().andExpect(status().isBadRequest).andExpect(jsonPath("$.code").value(code))
    }

    @Test
    @WithMockUser(username = MEMBER_ID)
    fun `내 것이 아닌 업로드는 404다`() {
        `when`(imageUploadService.complete(UUID.fromString(MEMBER_ID), UPLOAD_ID)).thenThrow(UploadedImageNotFoundException())

        complete().andExpect(status().isNotFound).andExpect(jsonPath("$.code").value("UPLOADED_IMAGE_NOT_FOUND"))
    }

    @Test
    @WithMockUser(username = MEMBER_ID)
    fun `등록하지 않은 이미지를 지우면 200이고 남의 것이면 404다`() {
        val member = UUID.fromString(MEMBER_ID)

        mockMvc.perform(delete("/upload/image/$UPLOAD_ID").with(csrf())).andExpect(status().isOk)
        verify(imageUploadService).delete(member, UPLOAD_ID)

        doThrow(UploadedImageNotFoundException()).`when`(imageUploadService).delete(member, UPLOAD_ID)
        mockMvc.perform(delete("/upload/image/$UPLOAD_ID").with(csrf()))
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.code").value("UPLOADED_IMAGE_NOT_FOUND"))
    }

    private fun start(): ResultActions = mockMvc.perform(
        post("/upload/image").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""{"contentType":"image/png","size":123}"""),
    )

    private fun complete(): ResultActions = mockMvc.perform(post("/upload/image/$UPLOAD_ID/complete").with(csrf()))

    companion object {
        private const val MEMBER_ID = "11111111-1111-1111-1111-111111111111"
        private val UPLOAD_ID = UUID.fromString("22222222-2222-2222-2222-222222222222")
    }
}
