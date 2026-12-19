# BE 이름 규칙을 정하고 테스트로 막기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #277 · 2026-12-19 대조 · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현". Phase 1만 담았고 Phase 2(반복문 정리)는 별도 PR
>
> #278 · 2026-12-19 대조 · 이탈 0 · 미구현 0 — Phase 2(반복문 정리)

- 미구현 → 보완함: 옛 이름 검색에서 테스트 함수 이름 6개에 `checkNotExceeded`·`getTokensByUserId`가 남아 있어 새 이름으로 고침
- 계획에 없던 변경(필수): 컴파일러가 만든 익명 클래스를 함수 이름 검사에서 뺌 — 리플렉션이 이 클래스를 읽다 멈춰 검사를 끝낼 수 없었음
- 계획에 없던 변경(보강): 문서 동기화 — `docs/TRAFFIC-MANAGEMENT.md`의 "마지막 검토" 줄, `MemberService.getProfile` 주석이 가리키는 함수를 분명히 적음
- Phase 2: 이탈·미구현·계획에 없던 변경 없음. 계획의 검증 방법 5번대로 쪽 크기 경계 테스트를 더함 — `hasMore`의 `>`를 `>=`로 바꾸면 북마크 cursor·cursor 페이지네이션 통합 테스트의 기존 38개는 모두 통과하고 새 테스트만 실패함

<!-- plan-result:end -->

> BE 함수·클래스 이름 규칙을 `docs/BE-ARCHITECTURE.md`에 적고, 검사할 수 있는 것은 테스트로 막고, 어긋난 이름 15개를 고친다. `BookmarkedPostFinder`의 `for`문은 별도 PR에서 `filter`로 바꾼다.

## Context

사용자 요청(2026-12-19): BE 코드를 AI에게 맡겨 왔는데, 사용자가 패턴과 함수 이름 규칙을 먼저 정하고 코드가 그 규칙에 맞는지 관리하고 싶다.

의존 방향 같은 구조 규칙은 이미 `docs/BE-ARCHITECTURE.md` §2·§3과 `src/test/.../architecture/`의 테스트가 막는다. 이름 쪽은 비어 있다.

- 함수 이름 규칙은 문서에도 테스트에도 없다.
- "역할 접미사" 표(§3)는 있지만 지키는지 보는 테스트가 없다. `Finder`·`Flow`·`Storage` 등 이미 쓰는 접미사도 표에 없다.
- 그래서 같은 뜻에 다른 이름이 섞였다. 예: 없으면 예외인데 `find…`, Boolean이 아닌데 `is…`.

```mermaid
flowchart LR
  A["사용자가 규칙을 정함"] --> B["BE-ARCHITECTURE §3<br/>이름 규칙·접미사 표"]
  B --> C["NamingRulesTest<br/>(접미사는 표를 읽어 비교)"]
  C -->|"어기면 실패"| D["PR CI"]
  B --> E["CLAUDE.md·/new-domain<br/>AI가 코드를 쓰기 전에 읽음"]
```

**완료 조건**: 아래 규칙이 문서에 있고, 규칙마다 일부러 어긴 코드가 테스트를 실패시키며, 지금 코드는 통과한다. API 스펙, DB, 화면 동작은 바뀌지 않는다.

## 정하는 규칙

| 이름 | 약속 | 테스트 |
|---|---|---|
| `find…` | 없을 수 있다. null이나 빈 목록을 돌려준다 | null 불가인 단건 반환을 막음 |
| `get…` | 반드시 있다. 없으면 예외. 목록은 응답(`*Response`)일 때만 쓴다 | nullable 반환, `*Response`가 아닌 목록 반환을 막음 |
| `is…`·`has…` | Boolean만 돌려준다 | 다른 반환형을 막음 |
| `require…` | 권한·상태·한도가 안 맞으면 예외를 던진다 | 못 막음(리뷰) |
| `validate…` | 입력값이 틀리면 예외를 던진다 | 못 막음(리뷰) |
| `check…` | 확인한 결과를 값으로 돌려준다 | 반환값이 없으면 막음 |
| `assert…` | 쓰지 않는다. 위 `require…`를 쓴다 | 이름 자체를 막음 |
| 빈(`@Component`·`@Service`) 접미사 | "역할 접미사" 표에 있는 것만 쓴다. 새 접미사는 표에 먼저 더한다 | 표에 없는 접미사를 막음 |

## 판단이 필요했던 항목

| 항목 | 결정 | 근거·기각한 대안 | 정한 사람 |
|---|---|---|---|
| 목록의 `get`/`find` | 응답은 `get`, 내부용은 `find` | 모두 `find`로 하면 컨트롤러와 짝인 `getComments`까지 바뀐다. 자유로 두면 계속 섞인다 | 사용자 |
| `getUserId()`·`getSessionFamilyId()` | nullable이지만 예외 목록에 적고 유지 | `getUserId`는 main에 55번 나온다. null 처리를 빠뜨리면 컴파일러가 잡는다 | 사용자 |
| 예외를 던지는 확인 | `require`(권한·상태·한도)와 `validate`(입력값) | 모두 `require`로 하면 `validateContent`·`SafeUrlValidator.validate`까지 바뀐다 | 사용자 |
| `for`문 정리 | 별도 PR | 이름 변경과 섞이면 동작 변경 여부를 검토하기 어렵다 | 사용자 |
| 검사 제외 | 컨트롤러, 저장소(`*Repository`·`Custom`·`Impl`), `tools/`, `global/config`, 루트(`LambdaHandler` 등) | 컨트롤러 함수 이름은 공개 스펙에 실릴 수 있고, 저장소 이름은 Spring Data 문법을 따르며, 나머지는 프레임워크가 이름을 정하거나 1회성 도구다 | Claude |
| 이미 쓰는 접미사 | 이름을 바꾸지 않고 표에 더한다 | 뜻이 분명하고, 이번 목적은 새 이름이 멋대로 늘지 않게 하는 것이다 | Claude |
| 접미사 검사 범위 | Spring 빈만 | `object`·`data class`(`PostVisibility`, `LikePattern`)는 이름이 역할보다 개념을 가리킨다 | Claude |
| `findCredentialsByEmailOrNull` | 유지 | 규칙에 맞고, `OrNull`을 붙인 이유가 주석과 문서 두 곳에 있다 | Claude |

## 세부 계획

### Phase 1 — 이름 규칙 (PR 1, `refactor(common)`)

워크트리에서 작업한다. 테스트를 먼저 만들어 지금 코드에서 실패하는 출력을 남기고, 그다음 이름을 고친다.

**테스트**

| 위치 | 변경 내용 |
|---|---|
| `src/test/kotlin/com/example/linksphere/architecture/NamingRulesTest.kt` (신규) | 위 표의 검사. `ControllerSignatureRulesTest.kt`처럼 ArchUnit 임포터로 클래스를 모으고 `Method.kotlinFunction`으로 nullable과 반환형을 본다. private 함수와 파일 최상위 함수도 포함한다 |
| 같은 파일 | 접미사 검사는 `PackageGraphDocTest.kt`처럼 문서의 "역할 접미사" 표를 읽어 비교한다 |
| 같은 파일 | 예외 목록: nullable `get` 2개(`getUserId`·`getSessionFamilyId`), `find`가 돌려줘도 되는 묶음 타입 2개(`KeysetSlice`·`LikedPostIds`). 쓰이지 않는 예외가 남으면 실패한다 |
| 같은 파일 | 검사한 함수·빈 수에 하한선을 둔다. 대상을 못 찾아 조용히 통과하는 것을 막는다 |

**이름 변경** — 호출부, 테스트의 호출, 주석의 이름도 함께 바꾼다.

| 위치 | 기존 | 신규 |
|---|---|---|
| `MemberService` (private) | `findById` | `getMember` |
| `PostWriteProcessor` | `findUrlForUpdate` | `getUrlForUpdate` |
| `PostInteractionPort`·`PostInteractionAdapter` | `findSummary` | `getSummary` |
| `FcmTokenService` | `getTokensByUserId` | `findTokensByUserId` |
| `CategoryService` | `getCategoryInfosByIds` | `findCategoryInfosByIds` |
| `CategoryService` | `getAllCategoryInfos` | `findAllCategoryInfos` |
| `AuthService` | `isEmailAvailable` | `checkEmailAvailability` |
| `PostVisibility` | `assertVisible` | `requireVisible` |
| `InteractionService` (private) | `assertPostVisible` | `requirePostVisible` |
| `CommentService` (private) | `assertCommentLikeable` | `requireCommentLikeable` |
| `MemberSessionService` (private) | `assertSameMember` | `requireSameMember` |
| `BookmarkQuota.kt` | `assertCanAdd` | `requireCanAdd` |
| `BookmarkQuota.kt` | `assertCanAddAll` | `requireCanAddAll` |
| `RateLimitService` | `checkNotExceeded` | `requireNotExceeded` |
| `PasswordStrengthPolicy` | `check` | `validate` |

- 비슷한 이름 확인: `AuthService.checkEmailAvailability`는 컨트롤러 함수, `MemberService.checkNicknameAvailability`와 짝이 된다. Boolean을 주는 `MemberService.isEmailAvailable`은 그대로 둔다. `PostVisibility.requireVisible`은 `PostLookupService.requireVisible`과 같은 규칙을 검사한다.
- 테스트가 위 표에 없는 위반을 찾으면 같은 규칙으로 고치고 바로 알린다. 새 예외가 필요하면 멈추고 묻는다.

**문서**

| 위치 | 변경 내용 |
|---|---|
| `docs/BE-ARCHITECTURE.md` §3 | "함수 이름" 표 추가. "역할 접미사" 표에 `Service`·`Finder`·`Flow`·`Limiter`·`Cleaner`·`Storage`·`Urls`·`Invoker`·`Runner`·`Lock`·`Filter`를 뜻과 예로 추가 |
| `docs/BE-ARCHITECTURE.md` §2·§7·§10, "마지막 검토" | 새 검사 행, 바뀐 이름, 새 클래스·함수 체크 항목 |
| `docs/TRAFFIC-MANAGEMENT.md` | 지금 구조를 설명하는 파일 표의 `checkNotExceeded`만 변경. 예전 방식을 설명하는 §5-3은 유지 |
| `.claude/CLAUDE.md` | 패턴 표에 이름 규칙 한 줄 추가, `PostVisibility.assertVisible` 변경 |
| `.claude/commands/new-domain.md` | Step 1의 읽을 절에 이름 규칙 추가 |
| `docs/plans/2026-12-19-be-naming-rules.md` (신규) | 이 계획 사본 |

`CHANGELOG.md`는 고치지 않는다. 동작이 그대로인 `refactor`는 기록 대상이 아니고, 과거 항목의 옛 이름은 그때의 기록이다.

### Phase 2 — 반복문 정리 (PR 2, `refactor(interaction)`)

PR 1이 병합된 뒤 시작한다.

| 위치 | 변경 내용 |
|---|---|
| `BookmarkedPostFinder.readInBookmarkOrder` | 안쪽 `for`문을 아래 네 줄로 바꾼다. 바깥 `while`과 다시 읽는 조건은 그대로 둔다 |

```kotlin
val visible = rows.filter { it.postId in visibleIds }
val room = size - page.size
page.addAll(visible.take(room))
hasMore = visible.size > room
```

`CommentService.getMyCommentsByCursor`의 비슷한 반복문은 건드리지 않는다. "마지막으로 읽은 댓글"도 함께 기억해야 해서 같은 식으로 줄일 수 없다.

## 영향 범위

- **API·DB·FE**: 바뀌지 않는다. 컨트롤러 함수, DTO, SQL을 건드리지 않는다.
- **배포**: 두 PR 모두 `src/**`를 바꿔 병합하면 운영에 배포된다. 순서를 맞출 다른 저장소는 없다.
- **기존 테스트**: 호출하는 이름만 바뀌고 기대값은 바꾸지 않는다.
- **깨질 수 있는 것**: 빠뜨린 호출은 컴파일이 잡는다. 주석과 문서의 옛 이름은 컴파일이 못 잡으므로 검색으로 확인한다.

## 검증 방법

1. **규칙이 실제로 막는지**: 이름을 고치기 전 `NamingRulesTest`의 실패 출력을 남긴다. 고친 뒤에는 검사마다 위반을 하나씩 넣어 실패하는지 보고 되돌린다.
2. **전체 검사**: PR CI와 같은 `./gradlew ktlintCheck test integrationTest shadowJar`가 통과한다(Docker 필요).
3. **옛 이름 검색**: `src`와 현재 동작을 설명하는 문서에 옛 이름이 남지 않는다. `CHANGELOG.md`, `docs/plans/`, `TRAFFIC-MANAGEMENT.md` §5-3은 제외한다.
4. **API 스펙**: PR CI의 `api-compat`가 통과한다.
5. **PR 2**: 기존 `BookmarkedPostsByCursorIntegrationTest`(비공개로 바뀐 글이 몰린 경우 포함)와 `CursorPaginationIntegrationTest`가 그대로 통과한다. `hasMore`의 `>`를 `>=`로 일부러 바꿔 실패하는지 보고, 잡는 테스트가 없으면 "보이는 글 수가 쪽 크기에 딱 맞는 경우"를 더한다.
6. **PR마다**: `plan-verifier`로 계획과 대조하고, 병합은 사용자 확인을 받으며, 배포 워크플로 성공까지 본 뒤 워크트리를 정리한다.

## 남은 것

이번에 하지 않는 것:

- 조회 로직을 언제 `*Finder`로 떼어 낼지의 기준. 북마크·내 댓글·피드가 서로 다른 곳에 있다. 구조를 정하는 일이라 따로 다룬다.
- `BookmarkedPostFinder`의 많은 인자(9~10개)와 위치로 꺼내는 cursor 값.
- `FeedItemProcessor`·`PostResponseAssembler`만 `@Component`가 아닌 `@Service`인 것.
- `FcmTokenService.getTokensByUserId`는 main에서 부르는 곳이 없다. 이번에는 이름만 바꾸고 지우지 않는다.
