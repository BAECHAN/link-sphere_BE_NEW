package com.example.linksphere

import org.junit.jupiter.api.Test
import software.amazon.awssdk.services.ssm.SsmClient
import software.amazon.awssdk.services.ssm.model.GetParametersRequest
import software.amazon.awssdk.services.ssm.model.GetParametersResponse
import software.amazon.awssdk.services.ssm.model.Parameter
import software.amazon.awssdk.services.ssm.model.SsmException
import java.time.Duration
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 운영 비밀값을 Parameter Store에서 읽어 Spring 속성으로 넣는 규칙을 고정한다. 이름은 `/<함수 이름>/<Spring 속성 이름>`이고,
 * DB 비밀번호만 끝에 접속 계정이 붙는다(docs/SECRETS-AND-CONFIG.md §5, docs/plans/2027-01-02-app-db-role.md).
 */
class LambdaParametersTest {

    private val values =
        mapOf(
            "spring.datasource.password.link_sphere_app" to "value-db",
            "gemini.api.key" to "value-gemini",
            "youtube.api.key" to "value-youtube",
            "supabase.key" to "value-supabase",
        )

    private val expectedProperties =
        mapOf(
            "spring.datasource.password" to "value-db",
            "gemini.api.key" to "value-gemini",
            "youtube.api.key" to "value-youtube",
            "supabase.key" to "value-supabase",
        )

    private class FakeSsm(private val answer: (GetParametersRequest) -> GetParametersResponse) : SsmClient {
        val requests = mutableListOf<GetParametersRequest>()

        override fun serviceName() = "ssm"

        override fun close() = Unit

        override fun getParameters(request: GetParametersRequest): GetParametersResponse {
            requests += request

            return answer(request)
        }
    }

    private fun response(present: Map<String, String>, missing: List<String> = emptyList()): GetParametersResponse = GetParametersResponse.builder()
        .parameters(present.map { (name, value) -> Parameter.builder().name("/link-sphere-api/$name").value(value).build() })
        .invalidParameters(missing.map { "/link-sphere-api/$it" })
        .build()

    @Test
    fun `비밀값 네 개를 한 번의 조회로 읽어 Spring 속성 이름으로 넣는다`() {
        val client = FakeSsm { response(values) }
        val properties = mutableMapOf<String, String>()

        LambdaParameters.load("link-sphere-api", client, properties::set)

        assertEquals(expectedProperties, properties)
        assertEquals(1, client.requests.size)
        assertEquals(values.keys.map { "/link-sphere-api/$it" }.toSet(), client.requests.single().names().toSet())
        assertTrue(client.requests.single().withDecryption(), "암호화된 값이라 풀어 달라고 요청해야 한다")
    }

    @Test
    fun `하나라도 없으면 그 이름만 적고 실패하며 아무 값도 넣지 않는다`() {
        val client = FakeSsm { response(values - "gemini.api.key", missing = listOf("gemini.api.key")) }
        val properties = mutableMapOf<String, String>()

        val error = assertFailsWith<IllegalStateException> { LambdaParameters.load("link-sphere-api", client, properties::set) }

        assertContains(error.message.orEmpty(), "/link-sphere-api/gemini.api.key")
        assertFalse(error.message.orEmpty().contains("value-"), "예외 문구에 값이 들어가면 로그에 남는다")
        assertFalse(error.message.orEmpty().contains("supabase.key"), "있는 값의 이름은 적지 않는다")
        assertTrue(properties.isEmpty())
    }

    @Test
    fun `조회가 실패하면 다른 값으로 대신하지 않고 그대로 실패한다`() {
        val client = FakeSsm { throw SsmException.builder().message("denied").build() }
        val properties = mutableMapOf<String, String>()

        assertFailsWith<SsmException> { LambdaParameters.load("link-sphere-api", client, properties::set) }

        assertTrue(properties.isEmpty())
    }

    @Test
    fun `운영 클라이언트는 세 번까지 시도하고 조회 전체를 10초로 끊는다`() {
        LambdaParameters.client("ap-northeast-1").use { client ->
            val configuration = client.serviceClientConfiguration().overrideConfiguration()

            assertEquals(3, configuration.retryStrategy().get().maxAttempts())
            assertEquals(Duration.ofSeconds(10), configuration.apiCallTimeout().get())
            assertEquals(Duration.ofSeconds(3), configuration.apiCallAttemptTimeout().get())
        }
    }
}
