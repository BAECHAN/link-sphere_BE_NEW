# 남의 것에 손댈 수 없는지 모든 회원 API에서 확인하는 테스트

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #379 · 2027-01-02 대조 · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 계획에 없던 변경(보강): 글 등록은 글을 저장한 뒤에 남의 폴더를 거절하는 구조라, 이 한 줄만 그 요청이 쓴 것을 되돌린 뒤 DB를 비교함. 운영에서 요청마다 일어나는 롤백을 테스트 안에서 흉내 낸 것
- 계획에 없던 변경(보강): 잠금(`AdvisoryLock`)도 기존 통합 테스트처럼 가짜로 바꿈
- 계획에 없던 변경(보강): 옮긴 함수가 쓰는 패키지 이름과 최소 개수를 두 테스트가 함께 쓰는 상수로 만듦(값은 그대로)
- 계획에 없던 변경(보강): 푸시 토큰 등록을 표에서 뺀 이유와, 공개 글도 넣어야 하는 경우를 테스트 주석에 적음
- 계획에 없던 변경(보강): 문서 동기화 — `docs/BE-ARCHITECTURE.md`의 "마지막 검토"

<!-- plan-result:end -->

> 글·댓글·폴더·알림처럼 id를 받는 회원 API마다 남의 id를 넣어, 거절되거나 아무것도 바뀌지 않는지 실제 Postgres로 확인한다. 새 API를 만들면서 이 확인을 빠뜨리면 테스트가 실패한다. BE 테스트와 문서만 바뀌고 화면과 API 동작은 그대로다.

## Context

KISA 하반기 침해사고 보고서를 다룬 글(2027-01-02)을 보고 우리 서비스를 점검했다. 그중 "로그인 여부만 보고 본인 데이터인지는 보지 않는 API"(BOLA·IDOR)는 코드에서 빠진 곳을 찾지 못했다. 다만 다음에 빠뜨려도 알려 줄 장치가 없다.

- **관리자 API**: 권한 표시를 빠뜨리면 `ControllerSignatureRulesTest`의 `admin으로 시작하는 엔드포인트에는 @PreAuthorize가 있다`가 실패한다.
- **회원 API**: 본인 확인이 서비스 코드 안의 `if (folder.userId != userId)` 같은 줄이라 그런 검사가 없다. 기능마다 손으로 쓴 테스트뿐이다.
- **실제 빈 곳**: 북마크 폴더 이름 변경(`BookmarkFolderService.updateBookmarkFolder`)은 코드가 남의 폴더를 막지만 그것을 보는 테스트가 없다. 그 줄을 지워도 지금은 아무 테스트도 실패하지 않을 것으로 본다(구현 때 실제로 지워 확인한다).

OWASP도 _"권한 검사의 취약점을 평가하는 테스트를 쓰고, 그 테스트가 실패하는 변경은 배포하지 말라"_ (번역, [OWASP API1:2023](https://api-security.owasp.org/editions/2023/en/0xa1-broken-object-level-authorization))고 권한다.

```mermaid
flowchart TD
    A["새 회원 API를 만든다<br/>예: PATCH /bookmark/folders/{folderId}"] --> B{"id를 받는가<br/>(컨트롤러 코드를 읽어 자동으로 찾음)"}
    B -- 아니오 --> Z[통과]
    B -- 예 --> C{"이 테스트의 표에 있는가"}
    C -- 아니오 --> X["실패: 표에 더하라고 알려 줌"]
    C -- 예 --> D["남의 id로 부른다"]
    D --> E{"거절하거나<br/>DB가 그대로인가"}
    E -- 아니오 --> Y["실패: 본인 확인이 빠짐"]
    E -- 예 --> F["주인이 같은 요청을 부른다"]
    F --> G{"성공하는가"}
    G -- 아니오 --> W["실패: 준비한 데이터가 틀려<br/>거절된 것이 증거가 아님"]
    G -- 예 --> Z
```

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

사용자가 정한 것은 "id를 받는 회원 API를 목록으로 두고, 남의 id를 넣어 확인하고, 목록에 없는 새 API는 실패하게 한다"이다. 아래는 그 안에서 Claude가 정했다.

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| 확인하는 방법 | 실제 Postgres에 데이터를 넣고 컨트롤러 함수를 직접 부른다 | 이름과 이유만 적는 표는 본인 확인을 지워도 통과한다. 서비스만 부르면 컨트롤러가 엉뚱한 회원 id를 넘기는 실수를 못 본다. 주소·로그인 단계는 `PostSecurityTest` 등이 이미 본다 |
| 빠뜨림을 찾는 기준 | API가 아니라 **받는 id 하나하나**를 센다. 경로 변수 전부와, 본문·쿼리의 UUID(목록 포함) | "글을 폴더에 담기"처럼 id를 둘 받는 API에서 하나만 확인하고 넘어가는 것을 막는다 |
| 주인도 함께 부르기 | 거절을 확인한 뒤 주인이 같은 요청에 성공하는지 본다 | 준비한 데이터가 틀려도 "없음"으로 거절되어 헛통과할 수 있다. 신고처럼 주인이 할 수 없는 요청은 볼 수 있는 글로 대신 확인한다 |
| 200으로 답하고 무시하는 API | 지금 동작을 그대로 두고, 남이 부르면 DB의 모든 표가 그대로이고 주인이 부르면 바뀌는지 본다 | 북마크 해제, 폴더에서 빼기, 일괄 삭제, 알림 확인·읽음, 푸시 토큰 해제가 일부러 이렇게 만들어져 있다 |
| 글 수정·공개 범위·삭제 | 남의 비공개 글(404)과 남의 공개 글(403)을 둘 다 넣는다 | 비공개 글만 넣으면 공개 여부에서 먼저 막혀, 글쓴이 확인이 지워져도 모른다 |
| 관리자 API | 빼고 `/admin`, `/auth/admin` 경로로 가른다 | 관리자는 남의 것을 다루는 것이 일이고, 권한 표시 검사가 이미 있다 |
| 새 파일 `OtherMemberAccessIntegrationTest` | `architecture/`에 만든다 | `HiddenPostVisibilityIntegrationTest`는 운영자가 숨긴 글만 다루고 폴더·알림·업로드가 없다. 구조 규칙을 실제 DB로 보는 선례는 `DBCatalogRulesIntegrationTest`다 |
| 새 파일 `ControllerEndpoints.kt` | 컨트롤러를 훑는 함수 `endpoints()`·`pathsOf()`를 `support/`로 옮겨 함께 쓴다 | `ControllerSignatureRulesTest` 안의 private 함수라 그대로는 쓸 수 없고, 복사하면 둘이 갈라진다. 그 테스트의 단언은 바꾸지 않는다 |
| 데이터 넣기 | `ModerationIntegrationTest.kt`의 `insertMember`·`insertPost`·`insertComment`를 가져다 쓴다 | 이미 같은 모듈에서 쓸 수 있다. 폴더·알림·업로드·푸시 토큰만 새 테스트 안에서 넣는다 |

## 세부 계획

모두 BE 저장소다. PR 하나로 낸다.

| 위치 | 변경 내용 |
|---|---|
| `src/test/kotlin/com/example/linksphere/support/ControllerEndpoints.kt` (신규) | `endpoints()`(최소 개수 하한 포함)와 `pathsOf()`를 옮긴다 |
| `src/test/kotlin/com/example/linksphere/architecture/ControllerSignatureRulesTest.kt` | 위 함수를 가져다 쓴다 |
| `src/test/kotlin/com/example/linksphere/architecture/OtherMemberAccessIntegrationTest.kt` (신규) | 아래 "테스트의 모양" |
| `docs/BE-ARCHITECTURE.md` §8 표 | "남의 것 접근" 한 줄. 무엇을 확인하는지와 파일 |
| `docs/BE-ARCHITECTURE.md` §10 "새 엔드포인트" | `id를 받는 회원 API면 OtherMemberAccessIntegrationTest의 표에 더한다` |
| `docs/plans/2027-01-02-other-member-access-test.md` (신규) | 이 계획의 사본 |

`CHANGELOG.md`는 쓰지 않는다. 사용자에게 닿는 변경이 없는 `test` 커밋이다.

### 테스트의 모양

표의 한 줄은 API 이름, 확인하는 id 이름, 기대하는 결과, 요청으로 이루어진다.

```kotlin
// 남이 부르면 이 예외로 거절된다
rejected<ForbiddenException>("BookmarkFolderController.updateBookmarkFolder", "folderId") { member ->
    bookmarkFolderController.updateBookmarkFolder(ownerFolder, UpdateBookmarkFolderRequest("새 이름"), member)
}

// 남이 불러도 200이지만 아무것도 바뀌지 않는다
ignored("NotificationController.markRead", "ids") { member ->
    notificationController.markRead(MarkNotificationsReadRequest(listOf(ownerNotification)), member)
}
```

테스트는 두 개다.

1. **`남의 것은 읽거나 바꿀 수 없다`** (표의 줄마다 한 번, 끝나면 롤백)
   - 남으로 부른다 → 기대한 예외가 나거나, 응답에 주인만 아는 글자가 없다.
   - 모든 표의 내용이 부르기 전과 같다.
   - 주인으로 부른다 → 성공한다. 무시하는 API면 DB가 실제로 바뀐다.
2. **`id를 받는 회원 API는 모두 표에 있다`**
   - 컨트롤러에서 찾은 id 가운데 표에도, 확인하지 않는 이유 목록에도 없는 것이 있으면 실패한다.
   - 없어진 API가 표나 이유 목록에 남아 있어도 실패한다.
   - 이유 목록에는 `CategoryController.getCategoryBySlug`(누구나 보는 공통 목록) 하나만 둔다.

### 표에 들어갈 API (37개)

| 컨트롤러 | API | 남이 부를 때 |
|---|---|---|
| `PostController` 7 | 상세, 조회 기록, 메모 | 거절(비공개 글) |
| | 수정, 공개 범위, 삭제 | 거절(비공개 글·공개 글 둘 다) |
| | 등록(`folderIds`) | 거절(남의 폴더) |
| `PostOGController` 1 | 메신저 미리보기 | 200, 글의 제목 없음 |
| `CommentController` 5 | 목록, 댓글 쓰기, 답글 쓰기 | 거절(비공개 글) |
| | 수정, 삭제 | 거절(남의 댓글) |
| `CommentLikeController` 2 | 좋아요, 취소 | 거절(비공개 글의 댓글) |
| `InteractionController` 10 | 글 좋아요, 취소, 북마크, 폴더에 담기, 여러 개 담기 | 거절(비공개 글, 남의 폴더) |
| | 북마크 해제, 폴더에서 빼기, 폴더 모두 빼기, 여러 개 빼기, 여러 개 삭제 | 200, 변화 없음 |
| `BookmarkFolderController` 5 | 이름 변경, 고정, 고정 해제, 삭제, 폴더 안 글 목록 | 거절(남의 폴더) |
| `NotificationController` 2 | 확인, 읽음 | 200, 변화 없음 |
| `ReportController` 1 | 신고 | 거절(비공개 글) |
| `AppealController` 1 | 다시 봐 달라고 하기 | 거절(남의 숨긴 글) |
| `ImageUploadController` 2 | 검사 확인, 삭제 | 거절(남의 이미지) |
| `FcmTokenController` 1 | 토큰 해제 | 200, 변화 없음 |

외부 호출(크롤링, S3, Supabase, Gemini)과 횟수 제한은 기존 통합 테스트처럼 가짜로 바꾼다.

### 순서

1. BE 워크트리를 만든다(`worktree-procedure` skill).
2. 함수를 옮기고 `ControllerSignatureRulesTest`가 그대로 통과하는지 본다.
3. 새 테스트를 쓴다. 이때 실제로 뚫린 API가 나오면 고치지 않고 **멈춰서 알린다**. 운영 동작이 바뀌는 일이라 따로 승인받는다.
4. 아래 "일부러 깨 보기"를 하고 되돌린다.
5. 문서를 고치고 계획 사본을 넣는다.
6. `plan-verifier`로 대조하고 PR을 연다(`plan-pr-procedure` skill). 병합은 사용자 승인을 받는다.

## 영향 범위

- **화면·API·DB**: 바뀌지 않는다. `src/main`은 고치지 않는다.
- **배포**: `deploy.yml`이 `src/**` 변경에 반응해, 테스트만 바뀌어도 병합하면 같은 코드가 다시 배포된다. 병합 뒤 성공을 확인한다.
- **앞으로의 개발**: id를 받는 회원 API를 새로 만들면 표에 한 줄을 더해야 CI를 통과한다.
- **CI 시간**: 통합 테스트용 Postgres 컨테이너가 하나 더 뜬다. 얼마나 느는지는 재서 PR에 적는다.

## 검증 방법

| 확인 | 방법 | 기대 |
|---|---|---|
| 새 테스트 | `./gradlew integrationTest --tests '*OtherMemberAccessIntegrationTest'` | 표의 모든 줄 통과 |
| 옮긴 함수 | `./gradlew test --tests '*ControllerSignatureRulesTest'` | 통과, 단언 변경 없음 |
| 형식 | `./gradlew ktlintCheck` | 통과 |
| 전체 | PR CI(`ktlintCheck test integrationTest shadowJar`) | 통과 |
| 배포 | 병합한 커밋의 "Deploy to AWS Lambda (SnapStart)" | 성공 |

**일부러 깨 보기** — 하나씩 깨서 실패 출력을 PR에 남기고 되돌린다. 끝나면 `git diff origin/main -- src/main`이 비어 있는지 본다.

| 깨는 것 | 실패해야 하는 것 |
|---|---|
| `updateBookmarkFolder`의 폴더 주인 확인을 지운다 | 1번의 폴더 이름 변경. 기존 테스트는 통과하는지도 본다 |
| `updatePostVisibility`의 글쓴이 확인을 지운다 | 1번의 공개 글 줄 |
| 알림 읽음 쿼리에서 받는 회원 조건을 뺀다 | 1번의 알림 읽음 |
| 표에서 한 줄을 뺀다 | 2번 |

**완료 조건**: 표의 37개 API가 모두 통과하고, 위 네 가지를 깼을 때 모두 실패하며, `src/main`에 차이가 없고, PR CI와 배포가 성공한다.

## 남은 것

- **찾지 못하는 경우**: 본문에 문자열로 받는 id(지금은 푸시 토큰뿐이라 표에 손으로 넣는다)와, 본문 안에 겹쳐 든 객체의 id(지금은 없다)는 2번이 자동으로 찾지 못한다. 테스트 주석에 적는다.
- **범위 밖**: 여러 사람의 것이 섞이는 목록(피드, 검색, 북마크함)은 id를 받지 않아 여기서 다루지 않는다. 숨긴 글과 비공개 글이 목록에서 빠지는지는 기존 테스트가 본다.
