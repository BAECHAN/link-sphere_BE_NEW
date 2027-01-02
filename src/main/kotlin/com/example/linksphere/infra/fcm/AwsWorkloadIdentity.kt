package com.example.linksphere.infra.fcm

import com.google.auth.http.HttpTransportFactory
import com.google.auth.oauth2.AwsSecurityCredentials
import com.google.auth.oauth2.AwsSecurityCredentialsSupplier
import com.google.auth.oauth2.ExternalAccountCredentials.SubjectTokenTypes
import com.google.auth.oauth2.ExternalAccountSupplierContext
import com.google.auth.oauth2.GoogleCredentials
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider
import software.amazon.awssdk.auth.credentials.AwsSessionCredentials
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider
import com.google.auth.oauth2.AwsCredentials as GoogleAwsCredentials

/**
 * 서비스 계정 키 없이 AWS 역할의 신분으로 Google에 인증하는 자격증명을 만든다(Workload Identity Federation).
 *
 * 토큰이 필요할 때마다 세 단계를 거친다. ① AWS 자격증명으로 "나는 이 역할이다"라는 요청(GetCallerIdentity)에 서명한다 ② 서명한 요청을
 * Google에 내고 짧은 토큰으로 바꾼다 ③ 그 토큰으로 Firebase 서비스 계정을 빌려 쓴 토큰을 받는다. FCM은 ②의 토큰에 직접
 * 권한을 줄 수 있는 서비스 목록에서 찾지 못해 ③을 거친다(계획 "Google 연결 방식", 확인한 범위는 docs/SECRETS-AND-CONFIG.md §7).
 *
 * - AWS 자격증명은 SDK의 기본 순서로 읽는다. Google 라이브러리의 기본 경로는 환경변수와 EC2 메타데이터만 봐서 직접 넘긴다
 *   (google-auth-library-oauth2-http 1.57.0 `AwsCredentials.Builder.setAwsSecurityCredentialsSupplier`).
 * - 자격증명은 만들 때 읽어 두지 않고 토큰을 받을 때마다 SDK에 다시 묻는다. Lambda의 자격증명은 임시라, SnapStart 스냅샷에 담긴 값은
 *   복원 뒤에 만료돼 있다. 복원 뒤에도 인증되는 것을 운영에서 봤다(docs/SECRETS-AND-CONFIG.md §10).
 * - Google 쪽 주소는 라이브러리 기본값(`sts.googleapis.com`)을 쓰고, 빌려 쓸 서비스 계정만 주소로 지정한다.
 *
 * 계획: docs/plans/2026-12-19-secrets-config-placement.md
 */
internal object AwsWorkloadIdentity {
    fun credentials(
        audience: String,
        serviceAccountEmail: String,
        region: String = System.getenv("AWS_REGION") ?: "ap-northeast-1",
        awsCredentials: AwsCredentialsProvider = DefaultCredentialsProvider.builder().build(),
        transportFactory: HttpTransportFactory? = null,
    ): GoogleCredentials {
        val builder = GoogleAwsCredentials.newBuilder()
            .setAudience(audience)
            .setSubjectTokenType(SubjectTokenTypes.AWS4)
            .setServiceAccountImpersonationUrl("https://iamcredentials.googleapis.com/v1/projects/-/serviceAccounts/$serviceAccountEmail:generateAccessToken")
            .setAwsSecurityCredentialsSupplier(SdkCredentialsSupplier(region, awsCredentials))

        transportFactory?.let(builder::setHttpTransportFactory)

        return builder.build()
    }

    private class SdkCredentialsSupplier(
        private val region: String,
        private val provider: AwsCredentialsProvider,
    ) : AwsSecurityCredentialsSupplier {
        override fun getRegion(context: ExternalAccountSupplierContext): String = region

        override fun getCredentials(context: ExternalAccountSupplierContext): AwsSecurityCredentials {
            val credentials = provider.resolveCredentials()

            return AwsSecurityCredentials(credentials.accessKeyId(), credentials.secretAccessKey(), (credentials as? AwsSessionCredentials)?.sessionToken())
        }
    }
}
