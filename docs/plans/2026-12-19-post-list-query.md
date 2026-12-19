# 피드 조회의 인자 묶기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #282 · 2026-12-19 대조 · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 계획에 없던 변경(보강): `docs/BE-ARCHITECTURE.md`에 함께 켤 수 있는 조건은 이름 붙은 칸으로 둔다는 문장도 적음
- 계획에 없던 변경(보강): 문서 동기화 — 고친 문서 네 개의 "마지막 검토" 줄
- 대조 뒤 보완함: 처음 한 SQL 비교는 추출 스크립트가 큰따옴표에서 문장을 잘라 검색 문장의 뒷부분을 보지 못했다. 줄 끝까지 다시 떠서 같은 것을 확인했다
- 참고: 화면이 `isPrivate,isMyPosts` 순서로 보내면 WHERE의 두 조건 순서가 예전과 다르다. 예전에는 보낸 순서를 따랐고 지금은 항상 내 글, 비공개 순서다. 결과는 같다
- 참고: `docs/TRAFFIC-MANAGEMENT.md`는 가리키던 줄이 그대로 맞아 고치지 않았다

<!-- plan-result:end -->

> `PostRepository.findPostsAfter`의 인자 12개를 5개로 줄인다. 찾는 조건은 `PostListQuery` 하나로 묶고, 정렬·cursor·개수는 밖에 둔다. 글자로 넘기던 필터는 `onlyMine`, `onlyPrivate` 두 값으로 바꾼다. 화면과 API의 동작은 바뀌지 않는다.

## Context

북마크 목록 조회를 정리하면서(#281) 남긴 "피드 조회의 인자 12개"를 같은 기준으로 정리한다(사용자 요청, 2026-12-19). 기준은 `docs/BE-ARCHITECTURE.md` §3 "조회 함수의 인자를 묶을 때"다.

```kotlin
// 지금: 무엇이 무엇인지 알 수 없다
findPostsAfter(null, "spring", emptySet(), null, null, emptySet(), null, PostListSort.RELEVANCE, null, 10, embedding, true)

// 바꾼 뒤
findPostsAfter(PostListQuery(currentUserId = null, search = "spring", queryEmbedding = embedding), PostListSort.RELEVANCE, null, 10, withTotal = true)
```

- 안쪽 함수 `buildPredicates`도 인자가 11개다.
- `filters`는 화면이 보낸 글자를 저장소까지 그대로 넘긴다. 저장소는 다섯 값 중 `isMyPosts`·`isPrivate`만 알아듣고 나머지는 조용히 무시한다. `setOf("isBookmarked")`만 넘기면 전체 글이 나온다. 지금 Service는 북마크 글 id를 함께 넘겨 실제 버그는 아니다.
- 이 두 필터를 실제 DB로 확인하는 테스트가 없다. `PostServiceTest`는 글자를 넘기는지만 본다.

```mermaid
flowchart LR
  C["화면<br/>filter=isMyPosts,isBookmarked"] --> S["PostService<br/>글자를 값과 id로 바꿈"]
  S -->|"PostListQuery<br/>+ 정렬·cursor·개수"| R["PostRepository.findPostsAfter"]
  R --> D[("posts")]
```

**완료 조건**: `findPostsAfter`의 인자가 5개이고, 저장소 코드에 화면의 필터 글자(`"isMyPosts"`, 필터 값 `"isPrivate"`)가 없다. 화면, API, DB, SQL, cursor 값은 바뀌지 않는다.

## 바꾼 뒤 모양

```kotlin
/** 글 목록에서 찾는 조건. 쪽을 넘겨도 바뀌지 않는 값만 담는다. PostSearchQuery는 검색 SQL을 만드는 도구라 다르다 */
data class PostListQuery(
    // 보는 사람 - null이면 비로그인이라 공개 글만 보인다
    val currentUserId: UUID?,
    // null이면 거르지 않고, 빈 집합이면 결과가 없다(아래 categoryIds·authorIds·postIds가 같다)
    val categoryIds: Set<Long>? = null,
    val authorIds: Set<UUID>? = null,
    val postIds: Set<UUID>? = null,
    // 빈 집합이면 조건을 걸지 않는다
    val excludedAuthorIds: Set<UUID> = emptySet(),
    val onlyMine: Boolean = false,
    val onlyPrivate: Boolean = false,
    val search: String? = null,
    val queryEmbedding: FloatArray? = null,
)

fun findPostsAfter(
    query: PostListQuery,
    sort: PostListSort,
    after: List<Comparable<*>>?,
    size: Int,
    withTotal: Boolean = false,
): KeysetSlice<TablePost>
```

## 판단이 필요했던 항목

| 항목 | 결정 | 근거·기각한 대안 | 정한 사람 |
|---|---|---|---|
| 묶는 방식 | #281과 같다. 찾는 조건만 묶는다 | 이미 정한 기준이다. Mastodon의 공개 피드도 조건은 묶고 쪽 나누기는 따로 받는다 | 사용자 |
| 이름 | `PostListQuery` | `PostListSort`, `BookmarkListQuery`와 짝이다. 같은 폴더의 `PostSearchQuery`(검색 SQL을 만드는 도구)와 헷갈릴 수 있지만, `PostListCondition`으로 하면 이름 규칙이 둘이 된다 | 사용자 |
| 필터의 모양 | 참·거짓 두 칸(`onlyMine`, `onlyPrivate`) | 함께 켤 수 있는 스위치 두 개다. enum 묶음은 스위치가 많을 때 낫고 지금은 타입만 는다. 글자 그대로 두면 모르는 글자가 조용히 무시된다 | 사용자 |
| 글자를 값으로 바꾸는 곳 | `PostService` | 나머지 세 필터를 이미 여기서 id로 바꾼다 | Claude |
| `currentUserId`의 기본값 | 두지 않는다 | 빠뜨리면 비로그인으로 조회되므로 부를 때마다 적게 한다 | Claude |
| 비로그인인데 두 값이 켜진 경우 | 지금 조건을 그대로 옮긴다 | Service가 먼저 401로 거절해 실제로는 오지 않는다. 동작을 바꾸지 않는 작업이라 손대지 않는다 | Claude |

### 근거

- [Mastodon `PublicFeed`](https://github.com/mastodon/mastodon/blob/main/app/models/public_feed.rb), [Gitea `SearchRepoOptions`](https://github.com/go-gitea/gitea/blob/main/models/repo/repo_list.go): 요청 값을 웹 쪽에서 참·거짓으로 바꾸고, 조건마다 이름 붙은 칸에 담아 넘긴다. Gitea는 정렬과 쪽 나누기도 같은 묶음에 넣는 점이 우리와 다르다.
- [Kotlin enum 문서](https://kotlinlang.org/docs/enum-classes.html): enum은 여러 값 중 하나를 고를 때 쓰라고 한다.
- [Kotlin 라이브러리 작성 지침](https://kotlinlang.org/docs/api-guidelines-readability.html): Boolean을 함수 인자로 쓰지 말라고 한다. 부르는 줄에서 뜻이 안 보이기 때문이라, 묶음을 만들 때 이름을 적어 푼다.
- 공식 문서에서 "필터 글자를 저장소에 넘기지 말라"고 직접 적은 규칙은 찾지 못했다.

## 세부 계획

PR 하나로 한다. 제목은 `refactor(post)`다.

**1단계: 테스트 먼저** — 코드를 바꾸기 전에 더하고, 지금 코드에서 통과하는 것을 확인한다.

| 위치 | 변경 내용 |
|---|---|
| `src/test/.../post/PostAuthorFilterIntegrationTest.kt` | 실제 DB에서 세 경우를 본다: 내 글만, 비공개만, 둘 다. 남의 비공개 글은 어느 경우에도 나오지 않는다. `PostService.getPostsByCursor`를 부르므로 코드를 바꿔도 테스트는 그대로다 |

**2단계: 코드** (`src/main/kotlin/com/example/linksphere/domain/post/`)

| 위치 | 변경 내용 |
|---|---|
| `PostRepositoryCustom.kt` | `PostListQuery`를 더하고 `findPostsAfter`가 이것을 받는다(12 → 5). 인자마다 있던 설명은 묶음의 칸으로 옮긴다 |
| `PostRepositoryImpl.kt` `findPostsAfter`, `buildPredicates` | `PostListQuery`를 받는다(`buildPredicates` 11 → 5). 글자를 도는 `for`·`when`을 `if` 두 개로 바꾼다. 조건을 붙이는 순서와 SQL은 그대로다 |
| `PostService.kt` `getPostsByCursor` | `PostListQuery`를 만들어 넘긴다. `isMyPosts`·`isPrivate` 글자는 다른 필터처럼 상수로 둔다. 카테고리·글 id·작성자·봇을 묻는 순서와, 임베딩을 먼저 부르는 순서를 지킨다 |

`rankVisibleAmong`, `PostSearchFlow`, `PostController`는 바꾸지 않는다.

**3단계: 기존 테스트**

| 위치 | 변경 내용 |
|---|---|
| `PostServiceTest.kt` | mock에 넘기는 인자 모양을 바꾼다. 저장소에 글자 묶음이 가는지 보던 곳은 `onlyMine`·`onlyPrivate`로 바뀐다. 다른 필터와 모르는 글자는 저장소에 가지 않는 것이 새 기대값이다 |
| `PostSearchIntegrationTest.kt`, `PostRepositoryIntegrationTest.kt`, `CursorPaginationIntegrationTest.kt` | 인자 모양만 바꾼다. 결과에 대한 기대값은 그대로다 |

**4단계: 문서**

| 위치 | 변경 내용 |
|---|---|
| `docs/BE-ARCHITECTURE.md` §3 "조회 함수의 인자를 묶을 때" | 예에 `PostListQuery`를 더하고, "화면이 보낸 글자는 Service가 값으로 바꿔 넘긴다"를 한 줄 더한다 |
| `docs/PAGINATION.md`, `docs/OG-THUMBNAIL.md`, `docs/TRAFFIC-MANAGEMENT.md` | 바뀐 파일을 가리키는 줄 번호를 맞춘다 |
| `docs/ACCOUNT-DELETION.md` "닉네임 검색에서 제외" 행 | 이미 어긋나 있던 줄이다. 글 저장소의 닉네임 조건은 없어졌으므로 지금 그 일을 하는 member 쪽 조회로 고친다 |
| `docs/plans/2026-12-19-post-list-query.md` (신규) | 이 계획 사본과 구현 결과 블록 |

`CHANGELOG.md`는 고치지 않는다. 동작이 그대로인 `refactor`다.

## 영향 범위

- **화면·API·DB·FE**: 바뀌지 않는다. 이미 받은 cursor도 그대로 쓸 수 있다. 모르는 필터 글자를 무시하는 것도 그대로다.
- **배포**: `src/**`가 바뀌어 병합하면 운영에 배포된다. 순서를 맞출 다른 저장소는 없다.
- **깨질 수 있는 것**
  - 두 필터가 서로 바뀌거나 빠지는 것. 남의 비공개 글을 막는 조건은 따로 있고 손대지 않는다.
  - "거르지 않음"(null)과 "결과 없음"(빈 집합)이 뒤바뀌어 전체 글이 나오는 것.
  - 같은 타입인 `authorIds`, `postIds`, `excludedAuthorIds`가 서로 바뀌는 것. 묶음을 만들 때 이름을 모두 적어 막는다.

## 검증 방법

1. **새 테스트**: 바꾸기 전 코드와 바꾼 뒤 코드에서 모두 통과한다.
2. **SQL이 같은지**: 바꾸기 전과 후에 필터 종류별(없음, 내 글만, 비공개만, 카테고리, 닉네임, 봇 제외, 북마크, 검색) SQL 로그를 떠서 비교한다. `QueryCountBaselineIntegrationTest`도 그대로 통과한다.
3. **테스트가 실제로 잡는지**: ① 두 필터를 서로 바꾸고 ② 저장소에서 `onlyMine` 조건을 빼고 ③ 빈 작성자 집합을 null로 바꿔, 각각 실패하는지 보고 되돌린다.
4. **규칙**: `NamingRulesTest`, `ModuleBoundaryRulesTest`, `PackageGraphDocTest`가 통과한다.
5. **전체 검사**: PR CI와 같은 `./gradlew ktlintCheck test integrationTest shadowJar`.
6. **마무리**: `plan-verifier` 대조 → PR → CI → 사용자의 병합 확인 → 배포 성공 확인 → 피드에서 "내 글" 필터를 한 번 눌러 달라고 부탁 → 워크트리 정리.

## 남은 것

이번에 하지 않는 것:

- `rankVisibleAmong`·`rankVisible`(인자 6개)과 `PostSearchFlow.run`(5개).
- `PostService.getPostsByCursor` 자체의 인자 8개. 화면이 보낸 값을 하나씩 받는 자리라 이번 기준(조회 함수)과 다르다.
- 모르는 필터 글자를 오류로 돌려주는 것. 구글 API 지침([AIP-160](https://google.aip.dev/160))은 오류를 권하지만, 화면에 보이는 동작이 바뀌는 일이다.
