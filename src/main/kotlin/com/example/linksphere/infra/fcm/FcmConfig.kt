package com.example.linksphere.infra.fcm

import com.google.auth.oauth2.GoogleCredentials
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import jakarta.annotation.PostConstruct
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Configuration
import org.springframework.core.io.ResourceLoader

@Configuration
class FcmConfig(
    private val resourceLoader: ResourceLoader,
    @Value("\${firebase.service-account-key-path:}") private val keyPath: String,
    @Value("\${firebase.project-id:}") private val projectId: String,
    @Value("\${firebase.workload-identity.audience:}") private val workloadIdentityAudience: String,
    @Value("\${firebase.workload-identity.service-account-email:}") private val workloadIdentityServiceAccountEmail: String,
) {
    private val logger = LoggerFactory.getLogger(FcmConfig::class.java)

    @PostConstruct
    fun initialize() {
        if (FirebaseApp.getApps().isNotEmpty()) {
            logger.info("[FCM] Firebase already initialized")
            return
        }

        val options = firebaseOptions()
        if (options == null) {
            logger.warn("[FCM] Firebase credentials unavailable — FCM disabled")
            return
        }

        FirebaseApp.initializeApp(options)
        logger.info("[FCM] Firebase initialized successfully")
    }

    // 연결 대상이 있으면 키 파일이 있어도 읽지 않는다. 키 없는 인증이 실패해도 키로 돌아가지 않는다 - 조용히 돌아가면 운영에서
    // 무엇으로 인증하는지 알 수 없다(계획 "키 없는 인증을 시험하는 동안").
    internal fun firebaseOptions(): FirebaseOptions? {
        if (workloadIdentityAudience.isNotBlank()) return workloadIdentityOptions()

        val credentials = loadFromFile() ?: return null

        return optionsBuilder().setCredentials(credentials).build()
    }

    // 정하지 않으면 0이고, 0은 무한정 기다린다는 뜻이다(firebase-admin 9.12.0 FirebaseOptions.getConnectTimeout·getReadTimeout). Google이 답하지
    // 않으면 Lambda 제한인 120초까지 멈출 수 있고, 그러면 알림 다음에 하는 댓글 링크 미리보기도 채우지 못한다. 시간이 넘은 요청은 라이브러리가 다시
    // 보내지 않아 알림이 두 번 가지 않는다(다시 보내는 것은 503 응답뿐이다, 같은 버전 ApiClientUtils.DEFAULT_RETRY_CONFIG).
    private fun optionsBuilder(): FirebaseOptions.Builder = FirebaseOptions.builder()
        .setConnectTimeout(CONNECT_TIMEOUT_MILLIS)
        .setReadTimeout(READ_TIMEOUT_MILLIS)

    // 프로젝트 ID는 지금까지 Firebase가 키 파일에서 읽었다(firebase-admin 9.12.0 FirebaseApp.getProjectId). 키가 없으면 직접 준다.
    private fun workloadIdentityOptions(): FirebaseOptions {
        val missing = listOfNotNull(
            "firebase.project-id".takeIf { projectId.isBlank() },
            "firebase.workload-identity.service-account-email".takeIf { workloadIdentityServiceAccountEmail.isBlank() },
        )

        check(missing.isEmpty()) { "firebase.workload-identity.audience와 함께 있어야 하는 설정이 없다: ${missing.joinToString()}" }

        logger.info("[FCM] Using workload identity federation (no service account key)")

        return optionsBuilder()
            .setCredentials(AwsWorkloadIdentity.credentials(workloadIdentityAudience, workloadIdentityServiceAccountEmail))
            .setProjectId(projectId)
            .build()
    }

    private fun loadFromFile(): GoogleCredentials? {
        if (keyPath.isBlank()) return null
        val resource = resourceLoader.getResource(keyPath)
        if (!resource.exists()) {
            logger.warn("[FCM] firebase-service-account.json not found at: $keyPath")
            return null
        }
        logger.info("[FCM] Loaded credentials from file: $keyPath")
        return GoogleCredentials.fromStream(resource.inputStream)
    }

    private companion object {
        const val CONNECT_TIMEOUT_MILLIS = 3_000
        const val READ_TIMEOUT_MILLIS = 10_000
    }
}
