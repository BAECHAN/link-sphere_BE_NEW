Create a complete new domain called "$ARGUMENTS" in the Link-Sphere BE project.

## Project context

- Package root: `com.example.linksphere`
- Domain 패키지: `domain/<도메인명>/` — 평면 구조 (서브패키지 없음)
- 모든 파일은 하나의 디렉토리에 위치

Parse "$ARGUMENTS":

- Domain name (kebab-case): **$ARGUMENTS**
- Entity name (PascalCase): derive from domain name (e.g. "bookmark-folder" → "BookmarkFolder", "member-setting" → "MemberSetting")
- Table name (snake_case): derive from domain name (e.g. "bookmark-folder" → "bookmark_folders")

---

## Step 1: 기존 패턴 파악

Before creating any files, read `docs/BE-ARCHITECTURE.md`(§3 레이어 규칙·함수 이름·역할 접미사, §4 예외, §6 트랜잭션, §7 패턴, §10 체크리스트)
and these reference files to match the exact style:

- `src/main/kotlin/com/example/linksphere/domain/interaction/TableBookmarkFolder.kt` — Entity 패턴(앱에서 만든 UUID PK)
- `src/main/kotlin/com/example/linksphere/domain/post/PostDTO.kt` — DTO 패턴
- `src/main/kotlin/com/example/linksphere/domain/post/PostRepository.kt` — Repository 패턴
- `src/main/kotlin/com/example/linksphere/domain/post/PostService.kt` — Service 패턴
- `src/main/kotlin/com/example/linksphere/domain/post/PostController.kt` — Controller 패턴
- `src/main/kotlin/com/example/linksphere/global/common/ApiResponse.kt` — 응답 포맷

---

## Step 2: 파일 생성 순서

### 1. `domain/<domain>/Table<Entity>.kt` — JPA 엔티티

```kotlin
package com.example.linksphere.domain.<domain>

import jakarta.persistence.*
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "<table_name>")
class Table<Entity>(
    @Id
    @Column(name = "id", updatable = false, nullable = false)
    val id: UUID = UUID.randomUUID(), // DB에 @GeneratedValue 없음 - 애플리케이션에서 직접 생성(BE-ARCHITECTURE §7-13)

    @Column(name = "user_id", nullable = false)
    val userId: UUID,

    // TODO: 도메인에 맞는 필드 추가

    @Column(name = "created_at", updatable = false)
    val createdAt: Instant = Instant.now(),

    @Column(name = "updated_at")
    var updatedAt: Instant = Instant.now(),
)
```

### 2. `domain/<domain>/<Entity>Repository.kt` — Spring Data JPA

```kotlin
package com.example.linksphere.domain.<domain>

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface <Entity>Repository : JpaRepository<Table<Entity>, UUID> {
    // TODO: 도메인에 맞는 쿼리 메서드 추가
    fun findByUserId(userId: UUID): List<Table<Entity>>

    // 삭제는 일괄 DELETE로만 만든다 - 상속받은 delete(entity)는 동시 삭제와 부딪히면 StaleObjectStateException을
    // 낸다(RepositoryDeleteRulesTest, BE-ARCHITECTURE §7-4).
    @Modifying
    @Query("DELETE FROM Table<Entity> e WHERE e.id = :id")
    fun deleteByIdInBulk(@Param("id") id: UUID): Int
}
```

### 3. `domain/<domain>/<Entity>DTO.kt` — Request/Response

```kotlin
package com.example.linksphere.domain.<domain>

import java.time.Instant
import java.util.UUID

data class Create<Entity>Request(
    // TODO: 생성에 필요한 필드(data class라 하나도 없으면 컴파일되지 않는다)
)

data class Update<Entity>Request(
    // TODO: 수정에 필요한 필드(위와 같다)
)

data class <Entity>Response(
    val id: UUID,
    // TODO: 응답에 포함할 필드
    val createdAt: Instant,
)
```

### 4. `domain/<domain>/<Entity>Service.kt` — 비즈니스 로직

import는 이름순으로 둔다(ktlint가 막는다).

```kotlin
package com.example.linksphere.domain.<domain>

import com.example.linksphere.global.exception.ForbiddenException
import com.example.linksphere.global.exception.<Entity>NotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true) // 새 코드는 클래스 readOnly + 쓰기 메서드만 @Transactional(BE-ARCHITECTURE §6)
class <Entity>Service(
    private val <entity>Repository: <Entity>Repository,
) {
    fun get<Entity>s(userId: UUID): List<<Entity>Response> = <entity>Repository.findByUserId(userId).map { it.toResponse() }

    @Transactional
    fun create<Entity>(userId: UUID, request: Create<Entity>Request): <Entity>Response {
        val entity = Table<Entity>(
            userId = userId,
            // TODO: request 필드 매핑
        )
        return <entity>Repository.save(entity).toResponse()
    }

    @Transactional
    fun update<Entity>(id: UUID, userId: UUID, request: Update<Entity>Request): <Entity>Response {
        val entity = <entity>Repository.findById(id).orElseThrow {
            <Entity>NotFoundException(id)
        }
        if (entity.userId != userId) throw ForbiddenException("Access denied")
        // TODO: 필드 업데이트
        return <entity>Repository.save(entity).toResponse()
    }

    @Transactional
    fun delete<Entity>(id: UUID, userId: UUID) {
        val entity = <entity>Repository.findById(id).orElseThrow {
            <Entity>NotFoundException(id)
        }
        if (entity.userId != userId) throw ForbiddenException("Access denied")
        <entity>Repository.deleteByIdInBulk(id)
    }

    private fun Table<Entity>.toResponse() = <Entity>Response(
        id = id,
        // TODO: 필드 매핑
        createdAt = createdAt,
    )
}
```

### 5. `domain/<domain>/<Entity>Controller.kt` — HTTP 엔드포인트

```kotlin
package com.example.linksphere.domain.<domain>

import com.example.linksphere.global.common.ApiResponse
import com.example.linksphere.global.common.getUserId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import java.util.UUID

@Tag(name = "<Entity>", description = "TODO: 이 API 묶음이 하는 일")
@RestController
@RequestMapping("/<domain-path>")
class <Entity>Controller(private val <entity>Service: <Entity>Service) {

    @Operation(summary = "<Entity> 목록 조회")
    @GetMapping
    fun get<Entity>s(authentication: Authentication): ApiResponse<List<<Entity>Response>> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        return ApiResponse(HttpStatus.OK.value(), "<Entity> 목록 조회 성공", <entity>Service.get<Entity>s(userId))
    }

    // TODO: 두 번 오면 둘이 만들어지는 등록이면 Idempotency-Key를 받는다(아래 "등록을 두 번 보냈을 때")
    @Operation(summary = "<Entity> 생성", description = "HTTP 상태와 본문 status 모두 201 이다.")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create<Entity>(
        @RequestBody request: Create<Entity>Request,
        authentication: Authentication,
    ): ApiResponse<<Entity>Response> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        return ApiResponse(HttpStatus.CREATED.value(), "<Entity> 생성 성공", <entity>Service.create<Entity>(userId, request))
    }

    @Operation(summary = "<Entity> 수정", description = "실패: 404 <ENTITY>_NOT_FOUND · 403 FORBIDDEN(남의 것)")
    @PatchMapping("/{id}")
    fun update<Entity>(
        @PathVariable id: UUID,
        @RequestBody request: Update<Entity>Request,
        authentication: Authentication,
    ): ApiResponse<<Entity>Response> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        return ApiResponse(HttpStatus.OK.value(), "<Entity> 수정 성공", <entity>Service.update<Entity>(id, userId, request))
    }

    @Operation(summary = "<Entity> 삭제", description = "실패: 404 <ENTITY>_NOT_FOUND · 403 FORBIDDEN(남의 것)")
    @DeleteMapping("/{id}")
    fun delete<Entity>(
        @PathVariable id: UUID,
        authentication: Authentication,
    ): ApiResponse<Unit> {
        val userId = authentication.getUserId() ?: throw IllegalStateException("User not authenticated")
        <entity>Service.delete<Entity>(id, userId)
        return ApiResponse(HttpStatus.OK.value(), "<Entity> 삭제 성공", Unit)
    }
}
```

**등록을 두 번 보냈을 때** — 201을 주는 POST는 다음 중 하나를 고른다. 고르지 않으면 `ControllerSignatureRulesTest`가 실패한다(BE-ARCHITECTURE §7-14).

- 둘이 만들어지면 안 되는데 막는 것이 없으면 `Idempotency-Key` 헤더를 받는다. 선례는 `PostController.createPost`다.
- 유니크 제약 등이 이미 막으면 그 테스트의 `createsWithoutIdempotencyKey`에 이유를 적는다.

### 6. `global/exception/<Entity>NotFoundException.kt`

```kotlin
package com.example.linksphere.global.exception

import java.util.UUID

class <Entity>NotFoundException(id: UUID) : RuntimeException("<Entity> not found: $id")
```

### 7. `global/exception/` 의 `ErrorCode.kt` 와 `GlobalExceptionHandler.kt` 에 추가

`ErrorCode.kt`의 404 묶음에 더하고, `docs/BE-ARCHITECTURE.md` §4 code 표에도 같은 줄을 적는다(`ErrorCodeDocTest`가 대조한다).

```kotlin
<ENTITY>_NOT_FOUND(HttpStatus.NOT_FOUND),
```

핸들러:

```kotlin
@ExceptionHandler(<Entity>NotFoundException::class)
fun handle<Entity>NotFoundException(e: <Entity>NotFoundException): ResponseEntity<ErrorResponse> = toResponse(ErrorCode.<ENTITY>_NOT_FOUND, e.message ?: "<Entity> not found")
```

---

## Step 3: 완료 후 안내

생성 완료 후 사용자에게 알려줄 것:

1. `Table<Entity>.kt`의 TODO 필드를 실제 도메인 필드로 채워야 함
2. `<Entity>Service.kt`의 toResponse() 매핑을 완성해야 함
3. 인증 없이 접근 가능한 엔드포인트가 있으면 `SecurityConfig.kt`에 경로를 하나씩 추가하고(로그인 여부로 응답이 달라지는
   GET은 `.access{}`), 컨트롤러 파라미터는 `Authentication?` + `@SecurityRequirements`로 바꿔야 함(BE-ARCHITECTURE §5)
4. DB 테이블 생성 SQL이 필요하면 `src/main/resources/db/migration/`에 다음 번호(`V<번호>__<설명>.sql`)로 추가하고 표 이름은 `public.<표>`로 적음(`docs/DEPLOY.md` 16장)
5. `docs/BE-ARCHITECTURE.md` §10 "새 엔드포인트"·"새 도메인"·"새 예외" 체크리스트를 항목마다 확인하고, 아직 하지 않은 것(표의 RLS·외래 키 인덱스,
   `OtherMemberAccessIntegrationTest`의 표, 탈퇴 때 지우는 리스너, `breaking-api` 라벨 등)을 알려 준다
