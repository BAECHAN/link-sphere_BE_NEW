# 지우는 낱말 네 개와 resolve의 뜻을 문서에 적고 어긋난 이름 둘을 고침

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #310 · 2026-12-21 대조 · 이탈 2 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 이탈(절차): 계획은 #308이 병합된 뒤 시작하기로 했지만, #308의 충돌을 푼 다음 병합을 기다리지 않고 #308 브랜치 위에서 시작함. #308이
  병합된 뒤 main 위로 옮겨 PR을 엶
- 이탈(대조에서 발견): `remove…` 줄의 예 `removeBookmarkFolder`에 "마지막 폴더에서 뺄 때 북마크도 지우는 것은 `removeBookmarkIfEmpty`를 켠
  때뿐이다"를 덧붙임. 이 옵션을 켜면 "뺀 것은 남는다"가 맞지 않음. 낱말의 뜻은 계획 그대로임
- 계획에 없던 변경(보강): SQL 주석 두 곳(테스트용 `prelude.sql`, 페이지네이션 실험 `performance.sql`)의 옛 이름 `resolveSemanticMatches`도
  고침. 계획의 "테스트 코드와 `docs/`에 0건"은 `.kt`와 `.md`만 찾은 결과라 틀렸음

<!-- plan-result:end -->

> `docs/BE-ARCHITECTURE.md` §3 "함수 이름" 표에 `delete`·`remove`·`clear`·`purge`·`resolve`의 뜻을 더하고, 뜻과 어긋난 함수 2개의
> 이름을 바꾼다(동작은 그대로). 저장소는 BE(`link-sphere_BE_NEW`) 하나, PR 하나다.

## Context

BE 이름 규칙을 하나씩 정하는 중이다. 이 계획은 여덟 항목 중 ④ "쓰기·변환·잡 진입 함수의 동사"의 마지막 세부인 동사 사전이다
(2026-12-21 대화).

- **지금 상황** — 코드는 지우는 낱말 네 개를 이미 나눠 쓰지만 그 뜻을 적은 곳이 없다. 새 함수를 만들 때 기존 코드를 보고 짐작해야 한다.
- **막으려는 것** — 낱말을 헷갈리면 지워지는 것이 달라진다. `BookmarkFolderService`에서 `batchRemoveBookmarksFromFolder`는 폴더에서만
  빼고 북마크를 남기지만, `batchDeleteBookmarks`는 북마크 자체를 지운다. 실제로 생긴 버그는 없다.
- **어긋난 함수 둘**(본문을 읽고 확인)
  - `FcmService.removeStaleTokens` — 로그아웃한 기기의 알림 토큰을 DB에서 지운다. 빼고 남기는 것이 아니다.
  - `PostSearchQuery.resolveSemanticMatches` — DB에서 뜻이 비슷한 글을 찾고, 없으면 빈 표를 돌려준다. `find…`의 약속과 같다.

```mermaid
flowchart TD
    A[복수형 PR #308 병합 확인] --> B[최신 main에서 워크트리 생성 · 계획 사본]
    B --> C[함수 2개 이름 변경 · 주석]
    C --> D[문서 §3 표에 다섯 줄]
    D --> E[ktlintCheck · test · shadowJar · 통합 테스트 · 옛 이름 0건]
    E --> F[plan-verifier 대조 → PR → CI]
    F --> G[사용자 병합 승인 → 배포 확인 → 워크트리 정리]
```

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

| 항목 | 결정 | 근거·기각한 대안 | 정한 사람 |
|---|---|---|---|
| 지우는 낱말 네 개 | 뜻을 표에 적는다 | 잘못 고르면 사용자 데이터가 지워지는 낱말이다. 기각: `delete` 하나로 합치기 — 무엇이 남는지 이름 뒤쪽까지 읽어야 알고, 이미 정한 `clearMember`·`purgeOrphans`도 다시 바꿔야 한다. 기각: 그대로 두기 — 새 함수의 기준이 없다 | 사용자 |
| `FcmService.removeStaleTokens` | `deleteStaleTokens` | 위 뜻에 맞춘다 | 사용자 |
| `resolve…` | 뜻을 표에 적는다 | 기각: 이름만 고치기, 그대로 두기 — `resolve`를 언제 쓸지 짐작해야 한다 | 사용자 |
| `PostSearchQuery.resolveSemanticMatches` | `findSemanticMatches` | DB에서 찾는 함수는 `find`·`get`으로 맞춘다(선례 #294) | 사용자 |
| 표에 넣지 않는 낱말 | `create`·`update`처럼 뜻이 하나인 낱말은 적지 않는다 | 헷갈릴 것이 없는 줄은 표만 길게 한다. 질문할 때 본문에 알렸다 | Claude |
| 검사 | 새 테스트를 만들지 않고, 리뷰로 본다고 문서에 적는다 | 무엇이 지워지고 남는지는 함수 이름과 반환형에 드러나지 않는다. `findSemanticMatches`는 기존 `find` 검사가 자동으로 본다(`Map`도 받아 준다) | Claude |
| 시작 시점 | #308 병합 뒤 | 같은 §3과 "마지막 검토" 줄을 고친다. 다른 세션의 PR이라 건드리지 않는다 | Claude |
| CHANGELOG | 쓰지 않는다 | 동작이 바뀌지 않는 `refactor`(선례 #303·#306·#309) | Claude |

비슷한 이름 확인: `deleteStaleTokens`는 `FcmTokenService.deleteToken`(토큰 하나 지우기)과 같은 뜻의 `delete`다. `SemanticMatches`가 든
다른 함수는 없다.

## 세부 계획

### 이름 변경

| 위치 | 기존 | 신규 |
|---|---|---|
| `infra/fcm/FcmService.kt`(선언 1, 호출 1), 주석 `FcmTokenRepository.kt:28`·`FcmTokenService.kt:15` | `removeStaleTokens` | `deleteStaleTokens` |
| `domain/post/PostSearchQuery.kt`(선언 1, 주석 1), 호출 `PostRepositoryImpl.kt:31`·`:69` | `resolveSemanticMatches` | `findSemanticMatches` |

### 문서

| 위치 | 변경 내용 |
|---|---|
| `docs/BE-ARCHITECTURE.md` §3 "함수 이름" 첫 동사 표 | 아래 다섯 줄을 더한다 |
| 같은 절 "막는 검사" 항목 | 지우는 낱말 네 개와 `resolve…`가 뜻대로 쓰였는지는 리뷰로 본다는 문장을 더한다 |
| 같은 절 첫 문단 | 다섯 낱말을 더한 결정의 날짜와 이 계획 경로를 적는다. 첫 동사가 "무엇이 지워지고 남나"도 알려 준다고 한 구절 더한다 |
| 같은 문서 "마지막 검토" 줄 | 이번에 고친 곳을 적는다 |
| `docs/plans/2026-12-21-verb-dictionary.md`(신규) | 이 계획의 사본. 구현·대조 뒤 결과 블록을 붙인다 |

표에 더할 줄:

| 이름 | 약속 | 예 |
|---|---|---|
| `delete…` | 그것 자체를 없앤다 | `PostService.deletePost` |
| `remove…` | 묶음에서 뺀다 — 뺀 것은 남는다 | `InteractionService.removeBookmarkFolder` |
| `clear…` | 딸린 것을 한 번에 비운다 | `InteractionService.clearBookmarkFolders`, `PasswordAttemptLimiter.clearLogin` |
| `purge…` | 정해진 때 도는 잡이 기한이 지났거나 안 쓰는 것을 치운다 | `RateLimitService.purgeExpired`, `OrphanImageGcService.purgeOrphans` |
| `resolve…` | 받은 값을 풀어 실제로 쓸 값을 정한다. DB에서 찾기만 하면 `find…`·`get…`이다 | `ClientIpResolver.resolve`, `BookmarkFolderService.resolveFolderKey` |

### 절차

- 워크트리는 `worktree-procedure` skill대로 #308이 들어간 `origin/main`에서 만들고 `./scripts/worktree-bootstrap.sh`를 돌린다.
- 커밋은 하나: `refactor(common): 지우는 낱말과 resolve의 뜻을 문서에 적고 어긋난 이름 둘을 고침`.
- PR은 `plan-pr-procedure` skill대로 `plan-verifier` 대조 뒤 열고, 본문을 `node scripts/check-pr-body.mjs`로 확인한다. 병합은 사용자 승인
  뒤 squash로 한다.

## 영향 범위

- **바뀌지 않는 것**: 동작, API 스펙, DB, 로그 문구, 테스트 단언.
- **깨질 수 있는 것**: 빠뜨린 호출은 컴파일 오류로 드러난다. 주석에 남은 옛 이름은 `grep`으로 본다. 두 이름은 테스트 코드와
  `docs/`에 나오지 않는다(검색 0건).
- **다른 작업과 겹침**: #308이 같은 문서를 고치고, 지금 main과 충돌한 상태로 열려 있다. 이 PR은 그 뒤에 시작한다.
- **배포**: 병합하면 평소대로 배포 워크플로가 돈다. DB 구조 변경이 없다.

## 검증 방법

완료 조건은 "표에 다섯 줄이 있고, 함수 2개가 새 이름이며, 동작·API 스펙·DB·테스트 단언은 그대로"다.

1. `./gradlew ktlintCheck test shadowJar` 통과(`NamingRulesTest`의 `find는 없을 수 있는 값을 돌려준다` 포함).
2. 두 함수의 경로를 지나는 통합 테스트 통과: `FcmStaleTokenIntegrationTest`(죽은 토큰 지우기), `CursorPaginationIntegrationTest`(글 검색).
3. `src`에서 `removeStaleTokens`·`resolveSemanticMatches`가 0건.
4. 표의 예로 적은 함수가 실제로 있는지 `grep`으로 확인.
5. CI 필수 체크 `check`·`api-compat`·`serving-path`·`pr-body` 통과.
6. 배포 워크플로가 그 커밋에서 success인지 보고, `GET /api/post`가 200인지 한 번 확인.

## 남은 것

- 여덟 항목 중 ②·③·⑤~⑧은 이 PR 뒤에 하나씩 정한다. 이벤트를 받는 함수의 `handle…`·`on…`은 ⑦에서 정한다.
