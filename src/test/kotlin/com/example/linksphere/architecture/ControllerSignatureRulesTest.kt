package com.example.linksphere.architecture

import com.example.linksphere.global.common.ApiResponse
import com.tngtech.archunit.core.domain.JavaMethod
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import io.swagger.v3.oas.annotations.security.SecurityRequirements
import jakarta.validation.Constraint
import jakarta.validation.Valid
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider
import org.springframework.core.annotation.AnnotatedElementUtils
import org.springframework.core.type.filter.AnnotationTypeFilter
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.Authentication
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.lang.reflect.AnnotatedElement
import java.lang.reflect.Method
import java.lang.reflect.ParameterizedType
import java.security.Principal
import kotlin.reflect.jvm.kotlinFunction

/**
 * 컨트롤러 엔드포인트의 시그니처 규칙(docs/BE-ARCHITECTURE.md §4·§5). Kotlin nullability와 제네릭 반환형을 봐야 해서
 * ArchUnit 대신 리플렉션으로 검사한다 - SwaggerDocsCoverageTest처럼 Spring 컨텍스트 없이 클래스패스만 스캔한다.
 *
 * - 사용자는 `Authentication`으로 받고 SecurityUtils의 `getUserId()`로 꺼낸다(`Principal`·`@AuthenticationPrincipal` 금지)
 * - `Authentication?`(비로그인 허용)는 `@SecurityRequirements`로 공개 엔드포인트임을 밝힌 곳에만 쓴다 - 인증 필수
 *   엔드포인트는 Security가 인증을 보장하므로 non-null이다
 * - 응답은 `ApiResponse`로 감싼다. data에 이름 없는 `Map`을 쓰지 않는다(OpenAPI 스키마 이름이 생기지 않는다)
 * - `ResponseEntity<ApiResponse<…>>`는 응답 헤더(쿠키·캐시)를 붙이는 엔드포인트만 쓴다
 * - `/admin`으로 시작하는 엔드포인트에는 `@PreAuthorize`를 붙인다. `ADMIN_` 권한을 요구하는 엔드포인트는 `/admin` 아래에 둔다
 * - 본문 status가 201이면 HTTP 상태도 201이다(`@ResponseStatus(HttpStatus.CREATED)`) - 반대도 같다
 * - 201을 주는 POST는 `Idempotency-Key`를 받거나, 받지 않아도 되는 이유를 `createsWithoutIdempotencyKey`에 적는다
 *
 * `ResponseEntity`와 201 상태 규칙은 메서드 본문(어떤 상수를 읽고 어떤 빌더 메서드를 부르는지)을 봐야 해서 ArchUnit 임포터로 바이트코드를 본다.
 */
class ControllerSignatureRulesTest {

    private val basePackage = "com.example.linksphere"

    // 스캔이 아무것도 못 찾아 조용히 통과하는 것을 막는 하한선 - 정확한 개수가 아니다(2026-10 기준 엔드포인트 50여 개).
    private val minimumEndpointCount = 40

    @Test
    fun `엔드포인트는 Principal이나 @AuthenticationPrincipal로 사용자를 받지 않는다`() {
        val violations =
            endpoints().flatMap { (controller, method) ->
                method.parameters
                    .filter { it.type == Principal::class.java || it.isAnnotationPresent(AuthenticationPrincipal::class.java) }
                    .map { "${controller.simpleName}.${method.name}(${it.type.simpleName})" }
            }

        assertNoViolations(violations, "Principal·@AuthenticationPrincipal 대신 Authentication + getUserId()를 쓴다")
    }

    @Test
    fun `Authentication 파라미터의 nullable은 @SecurityRequirements가 붙은 공개 엔드포인트에만 쓴다`() {
        val violations =
            endpoints().mapNotNull { (controller, method) ->
                val nullableAuthentication =
                    method.kotlinFunction?.parameters.orEmpty().any {
                        it.type.classifier == Authentication::class && it.type.isMarkedNullable
                    }
                val isPublic = AnnotatedElementUtils.findMergedAnnotation(method, SecurityRequirements::class.java) != null
                if (nullableAuthentication && !isPublic) "${controller.simpleName}.${method.name}" else null
            }

        assertNoViolations(
            violations,
            "인증 필수 엔드포인트는 authentication: Authentication(non-null)로 받는다. 비로그인을 허용한다면 " +
                "@SecurityRequirements를 붙이고 SecurityConfig 공개 경로에도 추가한다",
        )
    }

    // 메신저 미리보기 봇은 JSON을 읽지 않고 HTML의 <meta property="og:*">만 읽는다 - 이 엔드포인트만 HTML을 그대로 돌려준다
    // (docs/plans/2026-11-19-post-link-in-app-and-og.md Phase 2-1, FE 레포)
    private val htmlEndpoints = setOf("PostOGController.getPostOgHtml")

    @Test
    fun `엔드포인트는 ApiResponse 또는 ResponseEntity로 감싼 ApiResponse를 반환한다`() {
        val violations =
            endpoints()
                .filterNot { (controller, method) -> "${controller.simpleName}.${method.name}" in htmlEndpoints }
                .mapNotNull { (controller, method) ->
                    if (returnsApiResponse(method)) null else "${controller.simpleName}.${method.name}: ${method.genericReturnType.typeName}"
                }

        assertNoViolations(violations, "ApiResponse(HttpStatus.X.value(), 메시지, data)로 감싼다(본문이 없으면 Unit)")
    }

    @Test
    fun `응답 데이터에 이름 없는 Map을 쓰지 않는다`() {
        val violations =
            endpoints().mapNotNull { (controller, method) ->
                val data = apiResponseDataType(method)
                val raw = (data as? ParameterizedType)?.rawType ?: data
                if (raw is Class<*> && Map::class.java.isAssignableFrom(raw)) "${controller.simpleName}.${method.name}" else null
            }

        assertNoViolations(violations, "data는 *DTO.kt의 이름 있는 *Response로 감싼다(예: CommentLikeResponse)")
    }

    // 2026-10-26 전에는 생성 5곳이 본문만 201이고 HTTP는 200이었다 - RFC 9110 §9.3.3은 자원을 만든 POST에 201을 권한다
    @Test
    fun `본문 status가 201인 엔드포인트는 HTTP 상태도 201이다`() {
        val violations =
            endpointMethodsInBytecode().mapNotNull { method ->
                val bodyIsCreated =
                    method.fieldAccesses.any { it.target.owner.isEquivalentTo(HttpStatus::class.java) && it.target.name == HttpStatus.CREATED.name }
                val statusIsCreated =
                    AnnotatedElementUtils.findMergedAnnotation(method.reflect(), ResponseStatus::class.java)?.code == HttpStatus.CREATED
                if (bodyIsCreated == statusIsCreated) null else "${method.owner.simpleName}.${method.name}"
            }

        assertNoViolations(violations, "본문에 HttpStatus.CREATED를 쓰면 @ResponseStatus(HttpStatus.CREATED)를 붙인다(반대도 같다)")
    }

    private val createsWithoutIdempotencyKey =
        mapOf(
            "AuthController.signup" to "같은 이메일·닉네임으로 또 만들면 유니크 인덱스(members_email_lower_key·members_nickname_lower_key)가 거절한다",
            "BookmarkFolderController.createBookmarkFolder" to "같은 회원이 같은 이름으로 또 만들면 유니크 제약(uk_bookmark_folders_user_name)이 거절한다",
            "FeedAdminController.createSource" to "같은 주소로 또 만들면 유니크 제약(uk_feed_sources_url)이 거절한다",
            "ImageUploadController.createUpload" to "업로드 주소는 요청마다 새로 주는 것이 맞고, 회원마다 횟수 제한이 있다",
        )

    // 두 번 누르거나 응답이 끊겨 다시 보낸 등록이 같은 것을 두 개 만들지 않게 한다(docs/BE-ARCHITECTURE.md §7-14)
    @Test
    fun `201을 주는 POST는 Idempotency-Key를 받거나 받지 않는 이유가 적혀 있다`() {
        val withoutKey =
            endpoints()
                .filter { (_, method) -> AnnotatedElementUtils.hasAnnotation(method, PostMapping::class.java) }
                .filter { (_, method) -> AnnotatedElementUtils.findMergedAnnotation(method, ResponseStatus::class.java)?.code == HttpStatus.CREATED }
                .filterNot { (_, method) -> method.parameters.any { it.getAnnotation(RequestHeader::class.java)?.value == "Idempotency-Key" } }
                .map { (controller, method) -> "${controller.simpleName}.${method.name}" }
        val stale = createsWithoutIdempotencyKey.keys - withoutKey.toSet()
        val violations = (withoutKey - createsWithoutIdempotencyKey.keys) + stale.map { "$it (이유 표에만 있다)" }

        assertNoViolations(
            violations,
            "같은 요청이 두 번 오면 둘이 만들어지는 등록은 Idempotency-Key를 받는다. 받지 않아도 되면 createsWithoutIdempotencyKey에 이유를 " +
                "적고, 없어졌거나 키를 받게 된 엔드포인트는 그 표에서 뺀다(docs/BE-ARCHITECTURE.md §7-14)",
        )
    }

    @Test
    fun `ResponseEntity는 응답 헤더를 붙이는 엔드포인트만 반환한다`() {
        val violations =
            endpointMethodsInBytecode()
                .filter { it.rawReturnType.isEquivalentTo(ResponseEntity::class.java) }
                .filterNot { setsResponseHeader(it) || it.callsSameClassMethodThat(::setsResponseHeader) }
                .map { "${it.owner.simpleName}.${it.name}" }

        assertNoViolations(violations, "헤더를 붙이지 않으면 ApiResponse를 그대로 반환한다(상태는 @ResponseStatus)")
    }

    // DTO 필드에 제약(@NotBlank·@Size 등)을 달았는데 @Valid를 빼면 제약이 조용히 무시된다. 지금은 Auth·FCM의 10곳이 제약 + @Valid,
    // 나머지 13곳은 제약 없이 Service에서 검증한다(BE-ARCHITECTURE "남은 것" — 통일 안 함, 2026-10-26 사용자 결정). 제약을 단
    // DTO는 반드시 @Valid로 받게만 고정한다.
    @Test
    fun `제약 어노테이션이 있는 요청 본문은 @Valid로 받는다`() {
        val violations =
            endpoints().flatMap { (controller, method) ->
                method.parameters
                    .filter { it.isAnnotationPresent(RequestBody::class.java) && hasConstraints(it.type) && !it.isAnnotationPresent(Valid::class.java) }
                    .map { "${controller.simpleName}.${method.name}(${it.type.simpleName})" }
            }

        assertNoViolations(violations, "요청 DTO에 제약을 달았으면 파라미터에 @Valid를 붙인다(없으면 제약이 검사되지 않는다)")
    }

    // 2026-11-02 운영에서 본문 있는 DELETE(회원 탈퇴)가 CloudFront OAC 서명 단계에서 403으로 막혀 Lambda에 닿지 못했다 - 본문 없는
    // DELETE와 본문 있는 POST·PATCH는 통과한다(docs/DEPLOY.md 5-1). RFC 9110 §9.3.5도 DELETE 본문에는 정의된 의미가 없다고 한다
    // (https://www.rfc-editor.org/rfc/rfc9110#section-9.3.5).
    @Test
    fun `DELETE 엔드포인트는 요청 본문을 받지 않는다`() {
        val violations =
            endpoints()
                .filter { (_, method) -> AnnotatedElementUtils.hasAnnotation(method, DeleteMapping::class.java) }
                .filter { (_, method) -> method.parameters.any { it.isAnnotationPresent(RequestBody::class.java) } }
                .map { (controller, method) -> "${controller.simpleName}.${method.name}" }

        assertNoViolations(violations, "본문이 필요한 삭제는 POST /<자원>/deletion으로 만든다(예: POST /auth/account/deletion)")
    }

    // SecurityConfig는 로그인했는지만 본다. 빠뜨리면 모든 회원이 관리자 API를 부를 수 있다
    @Test
    fun `admin으로 시작하는 엔드포인트에는 @PreAuthorize가 있다`() {
        val adminEndpoints = endpoints().filter { (controller, method) -> pathsOf(controller, method).any { it.startsWith("/admin") } }
        val violations =
            adminEndpoints
                .filterNot { (controller, method) ->
                    method.isAnnotationPresent(PreAuthorize::class.java) || controller.isAnnotationPresent(PreAuthorize::class.java)
                }.map { (controller, method) -> "${controller.simpleName}.${method.name}" }

        assertTrue(adminEndpoints.isNotEmpty(), "/admin 엔드포인트를 하나도 찾지 못했다 - 경로를 읽는 방법을 확인한다.")
        assertNoViolations(violations, "@PreAuthorize(\"hasAuthority('ADMIN_…')\")를 붙인다(docs/BE-ARCHITECTURE.md §5 \"역할·권한\")")
    }

    // SecurityConfig는 경로로 허용 출처를 나눈다. 다른 경로에 두면 회원 사이트의 출처가 허용된다
    @Test
    fun `ADMIN_ 권한을 요구하는 엔드포인트는 admin으로 시작한다`() {
        val adminEndpoints =
            endpoints().filter { (controller, method) ->
                listOfNotNull(method.getAnnotation(PreAuthorize::class.java), controller.getAnnotation(PreAuthorize::class.java))
                    .any { "'ADMIN_" in it.value }
            }
        val violations =
            adminEndpoints
                .filterNot { (controller, method) -> pathsOf(controller, method).all { it.startsWith("/admin/") } }
                .map { (controller, method) -> "${controller.simpleName}.${method.name}" }

        assertTrue(adminEndpoints.isNotEmpty(), "ADMIN_ 권한을 요구하는 엔드포인트를 하나도 찾지 못했다 - 권한 이름을 읽는 방법을 확인한다.")
        assertNoViolations(violations, "경로를 /admin/ 아래로 옮긴다(docs/BE-ARCHITECTURE.md §5 \"역할·권한\")")
    }

    private fun pathsOf(controller: Class<*>, method: Method): List<String> {
        fun paths(element: AnnotatedElement) = AnnotatedElementUtils.findMergedAnnotation(element, RequestMapping::class.java)?.path?.toList().orEmpty().ifEmpty { listOf("") }

        return paths(controller).flatMap { base -> paths(method).map { "/" + (base + it).trimStart('/') } }
    }

    private fun hasConstraints(type: Class<*>): Boolean = type.declaredFields.any { field ->
        field.annotations.any { it.annotationClass.java.isAnnotationPresent(Constraint::class.java) }
    }

    private fun setsResponseHeader(method: JavaMethod): Boolean = method.methodCallsFromSelf.any {
        it.target.owner.isAssignableTo(ResponseEntity.HeadersBuilder::class.java) && it.target.name in headerSettingMethods
    }

    // 쿠키를 붙이는 공통 private 함수(AuthController.createCookieResponse)를 거치는 경우 - 한 단계만 따라간다
    private fun JavaMethod.callsSameClassMethodThat(predicate: (JavaMethod) -> Boolean): Boolean = methodCallsFromSelf
        .filter { it.target.owner == owner }
        .mapNotNull { it.target.resolveMember().orElse(null) }
        .any(predicate)

    private val headerSettingMethods = setOf("header", "headers", "cacheControl")

    private fun endpointMethodsInBytecode(): List<JavaMethod> {
        val methods =
            ClassFileImporter().withImportOption(ImportOption.DoNotIncludeTests()).importPackages(basePackage)
                .filter { it.isAnnotatedWith(RestController::class.java) }
                .flatMap { controller -> controller.methods.filter { it.isMetaAnnotatedWith(RequestMapping::class.java) } }
                .sortedBy { it.fullName }

        assertTrue(
            methods.size >= minimumEndpointCount,
            "엔드포인트를 최소 $minimumEndpointCount 개 찾아야 하는데 ${methods.size}개만 찾았다(바이트코드 임포트).",
        )
        return methods
    }

    private fun apiResponseDataType(method: Method): java.lang.reflect.Type? {
        val type = method.genericReturnType as? ParameterizedType ?: return null
        val apiResponse =
            if (type.rawType == ResponseEntity::class.java) type.actualTypeArguments.first() as? ParameterizedType else type
        if (apiResponse?.rawType != ApiResponse::class.java) {
            return null
        }

        return apiResponse.actualTypeArguments.first()
    }

    private fun returnsApiResponse(method: Method): Boolean {
        val type = method.genericReturnType
        if (type == ApiResponse::class.java) return true
        if (type !is ParameterizedType) return false
        if (type.rawType == ApiResponse::class.java) return true
        if (type.rawType != ResponseEntity::class.java) return false
        val body = type.actualTypeArguments.first()
        return body == ApiResponse::class.java || (body is ParameterizedType && body.rawType == ApiResponse::class.java)
    }

    private fun assertNoViolations(violations: List<String>, howToFix: String) {
        assertTrue(
            violations.isEmpty(),
            buildString {
                appendLine("규칙을 어긴 엔드포인트가 ${violations.size}개 있다:")
                violations.forEach { appendLine("  - $it") }
                appendLine()
                appendLine(howToFix)
            },
        )
    }

    private fun endpoints(): List<Pair<Class<*>, Method>> {
        val scanner = ClassPathScanningCandidateComponentProvider(false)
        scanner.addIncludeFilter(AnnotationTypeFilter(RestController::class.java))
        val endpoints =
            scanner.findCandidateComponents(basePackage)
                .mapNotNull { it.beanClassName }
                .map { Class.forName(it) }
                .sortedBy { it.name }
                .flatMap { controller ->
                    controller.declaredMethods
                        .filter { !it.isSynthetic && AnnotatedElementUtils.hasAnnotation(it, RequestMapping::class.java) }
                        .sortedBy { it.name }
                        .map { controller to it }
                }

        assertTrue(
            endpoints.size >= minimumEndpointCount,
            "엔드포인트를 최소 $minimumEndpointCount 개 찾아야 하는데 ${endpoints.size}개만 찾았다. basePackage($basePackage)를 확인한다.",
        )
        return endpoints
    }
}
