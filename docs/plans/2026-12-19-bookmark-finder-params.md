# 북마크 목록 조회의 인자 묶기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #281 · 2026-12-19 대조 · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 계획에 없던 변경(보강): `docs/BE-ARCHITECTURE.md`의 새 절에 Boolean 인자에 이름을 적는 경우도 적음
- 계획에 없던 변경(보강): 문서 동기화 — `docs/BE-ARCHITECTURE.md`·`docs/PAGINATION.md`의 "마지막 검토" 줄
- 구현 중 고친 것: 저장소에서 `when (folder)`에 세 경우를 모두 적으면 컴파일러가 예외를 만드는 코드를 넣어 `repositoriesMustNotConstructExceptions`가 실패했다. 규칙은 그대로 두고 `PostRepositoryImpl`처럼 `else`를 두었다. 그래서 폴더 종류를 새로 더해도 이곳은 컴파일러가 빠뜨린 것을 알려 주지 않는다

<!-- plan-result:end -->

> `BookmarkedPostFinder.findAfter`의 인자 9개를 5개로 줄인다. 찾는 조건은 `BookmarkListQuery` 하나로 묶고, 정렬·cursor·개수는 밖에 둔다. 폴더를 나타내던 두 값(`folderId`, `onlyUncategorized`)은 "셋 중 하나"인 타입으로 바꾼다. 동작은 바뀌지 않는다.

## Context

이름 규칙 작업(#277)에서 남긴 "`BookmarkedPostFinder`의 많은 인자"를 정리한다(사용자 요청, 2026-12-19). 지금은 부르는 줄만 보고 뜻을 알 수 없다.

```kotlin
findAfter(me, null, false, BookmarkListSort.TITLE, null, null, 1)
```

- 인자가 `findAfter` 9개, 안쪽 함수 `readInBookmarkOrder` 7개, `readInPostOrder` 10개다. `userId, folderId, onlyUncategorized`가 저장소까지 그대로 따라다닌다.
- `folderId = A`와 `onlyUncategorized = true`를 함께 넘기면 오류 없이 "A 폴더에 없는 북마크"가 나온다(`BookmarkRepositoryImpl.buildPredicates`). 지금 Service는 이렇게 부르지 않아 실제 버그는 아니다.

```mermaid
flowchart LR
  S["BookmarkFolderService<br/>폴더 확인·cursor 풀기"] -->|"BookmarkListQuery<br/>+ 정렬·cursor·개수"| F["BookmarkedPostFinder"]
  F -->|"회원·폴더·방향·cursor·개수"| R["BookmarkRepository"]
  F -->|"후보 id·검색어·정렬 키"| P["PostCandidateService<br/>(바뀌지 않음)"]
```

**완료 조건**: `findAfter`의 인자가 5개이고, 잘못된 폴더 조합은 만들 수 없다. 화면, API, DB, SQL, cursor 값은 바뀌지 않는다. 기존 테스트의 기대값은 하나도 고치지 않는다.

## 바꾼 뒤 모양

```kotlin
/** 북마크 목록에서 볼 폴더 */
sealed interface BookmarkFolderFilter {
    data object All : BookmarkFolderFilter
    data object Uncategorized : BookmarkFolderFilter
    data class InFolder(val folderId: UUID) : BookmarkFolderFilter
}

/** 북마크 목록에서 찾는 조건. 쪽을 넘겨도 바뀌지 않는 값만 담는다 */
data class BookmarkListQuery(
    val userId: UUID,
    val folder: BookmarkFolderFilter = BookmarkFolderFilter.All,
    val search: String? = null,
    val queryEmbedding: FloatArray? = null,
)

fun findAfter(
    query: BookmarkListQuery,
    sort: BookmarkListSort,
    after: List<Comparable<*>>?,
    size: Int,
    withTotal: Boolean = false,
): KeysetSlice<UUID>
```

## 판단이 필요했던 항목

| 항목 | 결정 | 근거·기각한 대안 | 정한 사람 |
|---|---|---|---|
| 묶는 방식 | 찾는 조건만 묶는다 | 전부 묶으면 성격이 다른 값이 섞인다. 폴더만 바꾸면 인자가 8개로 거의 그대로다 | 사용자 |
| 정렬의 자리 | 묶음 밖에 둔다 | Spring Data의 `findAll(spec, sort)`와 같은 나눔이다. 정렬을 바꿔도 찾는 북마크는 같고, 정렬은 cursor 값의 모양과 짝이다. 안에 넣으면 인자가 하나 줄지만 순서와 조건이 섞인다 | 사용자 |
| 폴더 두 값 | `sealed interface` 하나로 | 잘못된 조합을 컴파일러가 막는다. 이 레포의 `AccessTokenCheck`가 같은 방식이다 | 사용자(추천안에 포함) |
| `withTotal` | Boolean으로 두고 부를 때 이름을 적는다 | Kotlin 코딩 규칙이 Boolean 인자에 이름을 적으라고 한다. 값이 둘뿐이고 이름으로 뜻이 드러난다 | Claude |
| `FloatArray`가 든 `data class` | 그대로 쓴다 | 배열은 내용이 아니라 같은 객체인지로 비교된다. 운영 코드는 이 값을 비교하지 않고, 테스트는 같은 배열을 넘긴다. 주석으로 남긴다 | Claude |
| 문서에 남길 기준 | 조회 함수의 인자를 묶을 때는 이 모양을 따른다고만 적는다. 몇 개부터 묶을지는 정하지 않는다 | 한 곳에만 써 본 방식이라 숫자까지 정하기는 이르다 | Claude(이 승인으로 확정) |

비슷한 이름 확인: `BookmarkListQuery`는 `BookmarkListSort`와 한 가족이다. `PostSearchQuery`·`KeysetQuery`는 SQL을 만드는 `object`라 뜻이 다르지만 자리가 달라 헷갈릴 일은 적다.

### 공식 근거

- [`JpaSpecificationExecutor`](https://docs.spring.io/spring-data/jpa/docs/3.5.x/api/org/springframework/data/jpa/repository/JpaSpecificationExecutor.html): 찾는 조건은 객체 하나로, 정렬과 쪽은 따로 받는다.
- [Kotlin 코딩 규칙](https://kotlinlang.org/docs/coding-conventions.html), [Kotlin 라이브러리 작성 지침](https://kotlinlang.org/docs/api-guidelines-readability.html): Boolean 인자는 이름을 적거나 피한다.
- [Introduce Parameter Object](https://refactoring.com/catalog/introduceParameterObject.html): 함께 다니는 인자를 객체로 묶는다.
- Spring과 Kotlin 공식 문서에서 "인자가 많으면 이렇게 묶으라"고 직접 적은 규칙은 찾지 못했다. 나누는 방식은 Spring Data의 함수 모양을 보고 해석한 것이다.

## 세부 계획

PR 하나로 한다. 제목은 `refactor(interaction)`이다.

**코드** (`src/main/kotlin/com/example/linksphere/domain/interaction/`)

| 위치 | 변경 내용 |
|---|---|
| `BookmarkRepositoryCustom.kt` | `BookmarkFolderFilter`를 더한다. `findBookmarkKeysAfter`의 `folderId, onlyUncategorized`를 `folder` 하나로 바꾼다(인자 6 → 5). 조합 설명 주석은 타입 쪽으로 옮긴다 |
| `BookmarkRepositoryImpl.kt` `buildPredicates` | `when (folder)`로 조건을 고른다. 만들어지는 SQL은 지금과 같게 둔다 |
| `BookmarkedPostFinder.kt` | `BookmarkListQuery`를 더하고 `findAfter`와 안쪽 함수 두 개가 이것을 받는다. 방향(`descending`)은 `sort`에서 구한다. 읽고 줄 세우는 논리는 건드리지 않는다 |
| `BookmarkFolderService.kt` `resolveFolderKey`, `getBookmarkedPostsByCursor` | `Pair<UUID?, Boolean>` 대신 `BookmarkFolderFilter`를 돌려준다. 남의 폴더·없는 폴더를 막는 예외는 그대로다. `BookmarkListQuery`를 만들어 이름을 적어 넘긴다 |

`PostCandidateService`, `PostSearchFlow`, `PostRepository`는 바꾸지 않는다.

**테스트** (`src/test/kotlin/com/example/linksphere/domain/`)

| 위치 | 변경 내용 |
|---|---|
| `interaction/BookmarkFolderServiceTest.kt` | mock에 넘기는 인자 모양만 바꾼다 |
| `interaction/BookmarkedPostsQueryIntegrationTest.kt`, `post/CursorPaginationIntegrationTest.kt` | 도우미 함수와 직접 부르는 곳의 인자 모양만 바꾼다 |

**문서**

| 위치 | 변경 내용 |
|---|---|
| `docs/BE-ARCHITECTURE.md` §3 | "조회 함수의 인자를 묶을 때"를 짧게 더한다: 찾는 조건은 객체 하나, 정렬·cursor·개수는 밖. 함께 쓸 수 없는 값은 `sealed interface`로 |
| `docs/PAGINATION.md` | 북마크 관련 줄 번호. 이미 2줄 어긋나 있던 `BookmarkFolderService.kt:215`도 함께 맞춘다 |
| `docs/plans/2026-12-19-bookmark-finder-params.md` (신규) | 이 계획 사본과 구현 결과 블록 |

`CHANGELOG.md`는 고치지 않는다. 동작이 그대로인 `refactor`다.

## 영향 범위

- **화면·API·DB·FE**: 바뀌지 않는다. 이미 받은 cursor도 그대로 쓸 수 있다.
- **배포**: `src/**`가 바뀌어 병합하면 운영에 배포된다. 순서를 맞출 다른 저장소는 없다.
- **깨질 수 있는 것**: 폴더 조건을 옮기다 "미분류"와 "폴더 안"이 뒤바뀌는 것, 첫 쪽에서 전체 건수를 세지 않게 되는 것. 둘 다 아래 검증에서 일부러 깨 본다.

## 검증 방법

1. **동작이 같은지**: `BookmarkFolderServiceTest`, `BookmarkedPostsQueryIntegrationTest`, `BookmarkedPostsByCursorIntegrationTest`, `CursorPaginationIntegrationTest`가 기대값 변경 없이 통과한다.
2. **SQL이 같은지**: 바꾸기 전과 후에 전체·미분류·폴더 세 경우의 SQL 로그를 떠서 비교한다. 인덱스를 쓰는지 보는 기존 테스트와 `QueryCountBaselineIntegrationTest`도 그대로 통과한다.
3. **테스트가 실제로 잡는지**: 미분류와 폴더 조건을 서로 바꾸고, `withTotal`을 넘기지 않게 해서 각각 실패하는지 보고 되돌린다.
4. **규칙**: `NamingRulesTest`, `ModuleBoundaryRulesTest`, `PackageGraphDocTest`가 통과한다.
5. **전체 검사**: PR CI와 같은 `./gradlew ktlintCheck test integrationTest shadowJar`.
6. **마무리**: `plan-verifier` 대조 → PR → CI → 사용자의 병합 확인 → 배포 성공 확인 → 북마크 화면 확인(로그인이 필요해 사용자에게 한 번 열어 달라고 부탁) → 워크트리 정리.

## 남은 것

이번에 하지 않는 것:

- cursor 값을 위치로 꺼내는 부분(`after[0] as Instant`).
- 피드 조회 `PostRepository.findPostsAfter`(인자 12개). 이번 모양이 맞다고 판단되면 따로 계획한다.
- `rankVisible`(인자 6개)과 `PostSearchFlow.run`.
