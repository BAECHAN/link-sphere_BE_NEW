package com.example.linksphere.infra.fcm

import com.google.auth.oauth2.ExternalAccountCredentials
import com.google.auth.oauth2.ServiceAccountCredentials
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.ImplFirebaseTrampolines
import com.google.gson.JsonObject
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.beans.factory.annotation.Value
import org.springframework.core.env.StandardEnvironment
import org.springframework.core.env.SystemEnvironmentPropertySource
import org.springframework.core.io.DefaultResourceLoader
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyPairGenerator
import java.util.Base64
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Firebase에 무엇으로 인증할지 고르는 규칙을 고정한다. 연결 대상(`firebase.workload-identity.audience`)이 없으면 지금처럼 키 파일을
 * 읽고, 있으면 키 파일이 있어도 AWS 신분으로 인증한다(docs/plans/2026-12-19-secrets-config-placement.md Phase 3).
 */
class FcmConfigTest {

    @TempDir
    lateinit var tempDir: Path

    private val audience = "//iam.googleapis.com/projects/0/locations/global/workloadIdentityPools/test-pool/providers/test-aws"
    private val serviceAccountEmail = "sender@test-project.iam.gserviceaccount.com"

    private fun config(keyPath: String = "", projectId: String = "", audience: String = "", serviceAccountEmail: String = "") = FcmConfig(DefaultResourceLoader(), keyPath, projectId, audience, serviceAccountEmail)

    // 이름 있는 앱으로 띄워 무엇으로 인증하는지 본다 - 기본 앱은 다른 테스트와 나눠 쓰는 전역 상태라 건드리지 않는다
    private fun inspect(options: FirebaseOptions, block: (FirebaseApp) -> Unit) {
        val app = FirebaseApp.initializeApp(options, "fcm-config-test")

        try {
            block(app)
        } finally {
            app.delete()
        }
    }

    // 키 파일은 테스트가 돌 때 만든다 - 저장소에 키처럼 보이는 값을 두지 않는다
    private fun keyFile(): String {
        val privateKey = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair().private
        val pem = "-----BEGIN PRIVATE KEY-----\n${Base64.getMimeEncoder().encodeToString(privateKey.encoded)}\n-----END PRIVATE KEY-----\n"
        val json =
            JsonObject().apply {
                addProperty("type", "service_account")
                addProperty("project_id", "key-file-project")
                addProperty("private_key_id", "test")
                addProperty("private_key", pem)
                addProperty("client_email", "key@key-file-project.iam.gserviceaccount.com")
                addProperty("client_id", "0")
            }
        val file = Files.writeString(tempDir.resolve("service-account.json"), json.toString())

        return file.toUri().toString()
    }

    @Test
    fun `연결 대상이 없고 키 파일도 없으면 지금처럼 알림을 끈다`() {
        assertNull(config().firebaseOptions())
        assertNull(config(keyPath = tempDir.resolve("missing.json").toUri().toString()).firebaseOptions())
    }

    @Test
    fun `연결 대상이 없으면 지금처럼 키 파일로 인증한다`() {
        val options = assertNotNull(config(keyPath = keyFile()).firebaseOptions())

        inspect(options) { app ->
            assertIs<ServiceAccountCredentials>(ImplFirebaseTrampolines.getCredentials(app))
            assertEquals("key-file-project", ImplFirebaseTrampolines.getProjectId(app))
        }
    }

    @Test
    fun `연결 대상이 있으면 키 파일이 있어도 키 없이 인증하고 프로젝트 ID를 지정한다`() {
        val options =
            assertNotNull(
                config(keyPath = keyFile(), projectId = "configured-project", audience = audience, serviceAccountEmail = serviceAccountEmail)
                    .firebaseOptions(),
            )

        inspect(options) { app ->
            val credentials = assertIs<ExternalAccountCredentials>(ImplFirebaseTrampolines.getCredentials(app))

            assertEquals(audience, credentials.audience)
            assertEquals(serviceAccountEmail, credentials.serviceAccountEmail)
            // 키 파일이 없으면 Firebase가 프로젝트를 알아낼 곳이 없다
            assertEquals("configured-project", ImplFirebaseTrampolines.getProjectId(app))
        }
    }

    // 라이브러리의 기본값 0은 무한정 기다린다는 뜻이다. 인증 방식이 둘이라 한쪽만 빠뜨리지 않게 둘 다 본다
    @Test
    fun `어느 방식으로 인증하든 연결은 3초, 답은 10초까지만 기다린다`() {
        val byKeyFile = assertNotNull(config(keyPath = keyFile()).firebaseOptions())
        val byWorkloadIdentity = assertNotNull(config(projectId = "configured-project", audience = audience, serviceAccountEmail = serviceAccountEmail).firebaseOptions())

        listOf(byKeyFile, byWorkloadIdentity).forEach { options ->
            assertEquals(3_000, options.connectTimeout)
            assertEquals(10_000, options.readTimeout)
        }
    }

    @Test
    fun `연결 대상만 있고 함께 있어야 할 설정이 없으면 빠진 이름을 적고 실패한다`() {
        val both = assertFailsWith<IllegalStateException> { config(audience = audience).firebaseOptions() }

        assertContains(both.message.orEmpty(), "firebase.project-id")
        assertContains(both.message.orEmpty(), "firebase.workload-identity.service-account-email")

        val projectOnly = assertFailsWith<IllegalStateException> { config(audience = audience, serviceAccountEmail = serviceAccountEmail).firebaseOptions() }

        assertContains(projectOnly.message.orEmpty(), "firebase.project-id")
        assertFalse("service-account-email" in projectOnly.message.orEmpty(), "있는 설정은 적지 않는다")
    }

    @Test
    fun `인프라가 넣는 환경변수 이름이 설정에 닿는다`() {
        // infra 저장소 lib/config.ts가 선언할 이름이다. 바꾸면 두 저장소를 함께 고친다
        val fromInfra =
            mapOf<String, Any>(
                "FIREBASE_PROJECT_ID" to "project-from-env",
                "FIREBASE_WORKLOAD_IDENTITY_AUDIENCE" to "audience-from-env",
                "FIREBASE_WORKLOAD_IDENTITY_SERVICE_ACCOUNT_EMAIL" to "email-from-env",
            )
        val environment = StandardEnvironment().apply { propertySources.addFirst(SystemEnvironmentPropertySource("infra", fromInfra)) }

        val resolved =
            FcmConfig::class.java.constructors.single().parameters
                .mapNotNull { it.getAnnotation(Value::class.java)?.value }
                .map(environment::resolvePlaceholders)

        assertTrue(resolved.containsAll(fromInfra.values), "FcmConfig의 @Value가 읽은 값: $resolved")
    }
}
