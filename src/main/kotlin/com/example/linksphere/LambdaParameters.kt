package com.example.linksphere

import org.slf4j.LoggerFactory
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.retries.DefaultRetryStrategy
import software.amazon.awssdk.services.ssm.SsmClient
import java.time.Duration

/**
 * 운영 비밀값을 Parameter Store에서 읽어 Spring이 뜨기 전에 시스템 프로퍼티로 넣는다. Lambda에서만 쓴다(LambdaHandler init).
 *
 * 값은 암호화된 값(SecureString)이고 이름은 `/<함수 이름>/<Spring 속성 이름>`이다. DB 비밀번호만 끝에 접속 계정을 붙인다. 앱 역할은
 * 자기 함수 이름 아래만 읽을 수 있다(infra 저장소 `lib/baseline-stack.ts`의 정책 link-sphere-api-parameters). 시스템 프로퍼티는
 * 환경변수와 application.yml보다 우선한다.
 *
 * - 하나라도 없거나 읽지 못하면 던진다. init이 실패해 배포가 승격 전에 멈추고 prod는 이전 버전을 유지한다. 환경변수로 대신하지 않는다 -
 *   조용히 넘어가면 배포 검증이 빠진 값을 놓친다.
 * - 값은 시작할 때 한 번 읽고 SnapStart 스냅샷에 담긴다. 값을 바꾸려면 Parameter Store를 고친 뒤 다시 배포해야 한다.
 * - 예외와 로그에는 이름과 개수만 적는다.
 *
 * 계획: docs/plans/2026-12-19-secrets-config-placement.md, docs/plans/2027-01-02-app-db-role.md
 */
internal object LambdaParameters {
    private val logger = LoggerFactory.getLogger(LambdaParameters::class.java)

    // Spring 속성 → Parameter Store 이름의 끝부분. DB 비밀번호는 접속 계정마다 이름이 달라서, 계정을 바꿔도 이전 버전이 읽는 값이 그대로
    // 남는다. 계정 이름은 infra 저장소 `lib/config.ts`의 SPRING_DATASOURCE_USERNAME과 짝이라 하나만 바꾸면 DB에 붙지 못한다.
    private val PARAMETER_NAMES =
        mapOf(
            "spring.datasource.password" to "spring.datasource.password.link_sphere_app",
            "gemini.api.key" to "gemini.api.key",
            "youtube.api.key" to "youtube.api.key",
            "supabase.key" to "supabase.key",
        )

    private const val MAX_ATTEMPTS = 3
    private val ATTEMPT_TIMEOUT = Duration.ofSeconds(3)
    private val TOTAL_TIMEOUT = Duration.ofSeconds(10)

    fun load(functionName: String, client: SsmClient, setProperty: (String, String) -> Unit = System::setProperty) {
        val names = PARAMETER_NAMES.mapValues { (_, name) -> "/$functionName/$name" }
        val response = client.getParameters { it.names(names.values).withDecryption(true) }
        val values = response.parameters().associate { it.name() to it.value() }
        val missing = names.values.filterNot { it in values }

        check(missing.isEmpty()) { "Parameter Store에 값이 없다: ${missing.joinToString()}" }

        names.forEach { (property, name) -> setProperty(property, values.getValue(name)) }
        logger.info("Loaded {} parameters from Parameter Store", names.size)
    }

    // 시도 횟수와 시간은 SDK 기본값에 맡기지 않고 적는다(기본 재시도 방식은 SDK 버전에 따라 바뀐다). 한 번의 시도가 멈춰도 3초 뒤
    // 다시 시도하고, 재시도를 합쳐 10초를 넘기지 않는다. url-connection-client를 쓰는 이유는 build.gradle.kts의 lambda 클라이언트 주석과 같다.
    fun client(region: String): SsmClient = SsmClient.builder()
        .region(Region.of(region))
        .httpClientBuilder(UrlConnectionHttpClient.builder())
        .overrideConfiguration {
            it.retryStrategy(DefaultRetryStrategy.standardStrategyBuilder().maxAttempts(MAX_ATTEMPTS).build())
                .apiCallAttemptTimeout(ATTEMPT_TIMEOUT)
                .apiCallTimeout(TOTAL_TIMEOUT)
        }
        .build()
}
