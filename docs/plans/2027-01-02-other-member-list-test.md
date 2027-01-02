# 내 목록에 남의 것이 섞이지 않는지 확인하고, 남의 것 접근 테스트의 빈틈 줄이기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #382 · 2027-01-02 대조 · 이탈 3 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 이탈(승인됨): 내 글만 보기, 알림 목록, 알림 수, 내 댓글은 남의 비공개 글 대신 남의 공개 글에서 일어난 일을 더해 확인함. 볼 수 없는 글의 것은 따로 걸러져, 비공개 글로 넣으면 주인 조건이 없어도 통과하기 때문
- 이탈(절차): 공개 글·비공개 글과 글자 id를 먼저 고쳐 기존 줄을 확인한 뒤 목록을 더하기로 했으나, 세 가지를 함께 고치고 한 번에 실행함. 기존 줄은 그 실행에서 모두 통과함
- 이탈(절차): 깨 보기를 마치고 문서를 고치기로 했으나, 깨 보기가 도는 동안 문서를 고침
- 계획에 없던 변경(필수): 부르는 회원뿐 아니라 남에게도 데이터를 두 개씩 준비함. 남의 응답도 다음 쪽까지 읽어 비교하기 때문
- 계획에 없던 변경(보강): 남의 것을 내 것보다 새것과 오래된 것으로 함께 넣고, 쪽 수와 찾은 API가 있는지를 단정함
- 계획에 없던 변경(보강): `rejected`의 본문을 `rejectedWith`로 나누고 표를 만드는 보조 코드를 더함
- 계획에 없던 변경(보강): 깨 보기를 여덟 가지에서 열다섯 가지로 늘림. 대조에서 찾은, 준비한 알림의 시각이 달라져 기존 `markSeen` 확인이 약해진 것도 고치고 깨서 확인함
- Notion 글 제목 바뀜(2027-01-02): 아래 원문의 "본인 확인을 지웠는데 왜 테스트가 모두 통과할까?"는 지금 "남의 폴더를 고칠 수 있게 망가뜨렸는데 왜 테스트는 통과할까?"다

<!-- plan-result:end -->

> #379에서 만든 `OtherMemberAccessIntegrationTest`는 남의 id를 넣는 요청만 본다. id 없이 "내 것"을 조회하는 API까지 확인하고, 사람이 기억해야 했던 두 가지(공개 글도 넣기, 글자로 받는 id 적기)를 코드가 확인하게 한다. BE 테스트와 문서만 바뀌고 화면과 API 동작은 그대로다.

## Context

#379의 남은 한계를 사용자가 "해결해 볼 필요가 있어 보인다"고 했고, 실제로 빈틈인지 쟀다(2027-01-02).

임시 복제본에서 "내 것만" 가져오는 쿼리 6개의 주인 조건을 한꺼번에 무력화하고 `test integrationTest` 전체를 돌렸다. 단위 1,252개는 모두 통과했고 통합 739개 중 37개가 실패했다.

| 망가뜨린 목록 | 기존 테스트 |
|---|---|
| **내 북마크 폴더**(`BookmarkFolderRepository.findByUserIdOrderBySortOrderAsc`) | **못 잡음** |
| 내 알림 첫 쪽, 내 댓글 첫 쪽, 처리 전인 내 신고, 내 이의 상태, 내 메모 | 잡음 |

폴더 목록 테스트(`BookmarkFolderServiceTest`)는 가짜 저장소를 써서 실제 쿼리를 보지 않는다. 지금 운영 코드는 정상이다. 다음 쪽과 개수 쿼리는 재지 않았다.

```mermaid
flowchart TD
    A[회원 API] --> B{"id를 받는가"}
    B -- "예 (#379)" --> C["남의 id로 부른다"] --> D{"거절되거나<br/>그대로인가"}
    B -- "아니오, 조회 (이번)" --> E["내 응답을 받아 둔다"] --> F["남이 폴더·알림·비공개 글을 만든다"] --> G["내가 다시 부른다"] --> H{"처음 응답과 같은가"}
    D -- 아니오 --> X[실패]
    H -- 아니오 --> X
    H -- 예 --> I{"그 남이 부르면<br/>응답이 달라지는가"}
    I -- "아니오 (넣은 데이터가 안 보임)" --> X
    I -- 예 --> Z[통과]
    D -- 예 --> Z
```

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

사용자가 정한 것은 1~3번(목록, 공개 글과 비공개 글, 글자로 받는 id)을 고치고 4번(글 등록은 거절만 확인)을 두는 것이다. 아래는 그 안에서 Claude가 정했다.

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| 목록을 확인하는 방법 | 남이 데이터를 더하기 전과 뒤의 내 응답이 같은지 본다 | 주인만 아는 글자를 찾는 방식은 안 읽은 알림 수, 미분류 개수처럼 숫자만 섞이는 것을 못 잡는다 |
| 헛통과 막기 | 같은 일을 한 남이 부르면 응답이 달라지는지도 본다 | 넣은 데이터가 틀려 누구에게도 안 보이면 늘 같아서 통과한다 |
| 다음 쪽 | 한 개씩 끝까지 이어 읽어 비교한다 | 첫 쪽과 다음 쪽이 다른 쿼리다(`findLatest`, `findLatestAfter`). 첫 쪽만 보면 반만 확인한다 |
| 넣는 데이터 | 기본은 남의 비공개 글, 폴더, 알림 같은 개인 것. "북마크한 글만", "좋아요한 글만"과 북마크함은 남이 공개 글에 북마크·좋아요한 것 | 비공개 글만 쓰면 볼 수 있는 글인지에서 먼저 빠져, 북마크 조건이 없어져도 모른다. 피드에 공개 글의 북마크를 넣으면 북마크 수가 정상으로 바뀌어 비교할 수 없다 |
| 빠뜨림 검사 | id를 받지 않는 회원 조회(GET) API가 표에도 이유 목록에도 없으면 실패 | 새 목록 API를 만들 때 가장 잊기 쉽다 |
| 공개 글과 비공개 글 | `authorOnly`와 `visibleOnly` 중 하나를 골라 쓰고, `rejected`에 `PostNotFoundException`을 주면 실패시킨다 | 주석으로 부탁하던 것을 코드가 막는다. 잘못 고르면 공개 글 결과가 달라 실패한다 |
| 글자로 받는 id | `String`(목록 포함)인데 이름이 `Id`·`Ids`로 끝나면 id로 센다. 본문에 겹쳐 든 우리 객체 안까지 찾는다 | 모든 글자 칸을 분류하면 제목·메모까지 적어야 한다. `token`처럼 이름으로 모르는 것은 지금처럼 `textIds`에 손으로 적는다 |
| 놓을 자리 | `OtherMemberAccessIntegrationTest` 안에 더한다 | 데이터 준비와 가짜 객체, `idsOf`를 그대로 쓴다. 새 파일로 나누면 50줄 가까운 `@Import`와 컨테이너가 하나 더 생긴다 |
| 새 함수 `authorOnly`·`visibleOnly`·`unchanged`·`allPages` | 같은 파일의 private 함수로 만든다 | `rejected`·`ignored`는 한 글만 부르고 DB 변화를 보는 함수라 두 글이나 두 응답을 견주지 못한다. `HiddenPostVisibilityIntegrationTest`의 `feedPaths`는 글 id만 모아 개수와 메모를 못 본다 |

## 세부 계획

모두 BE 저장소다. PR 하나로 낸다.

| 위치 | 변경 내용 |
|---|---|
| `src/test/kotlin/com/example/linksphere/architecture/OtherMemberAccessIntegrationTest.kt` | 아래 세 가지. 클래스 주석의 한계도 맞춘다 |
| `docs/BE-ARCHITECTURE.md` §8 표 "남의 것 접근" | 조회 API는 남이 데이터를 더해도 내 응답이 같은지 본다는 말을 더한다. "마지막 검토"도 맞춘다 |
| `docs/BE-ARCHITECTURE.md` §10 "새 엔드포인트" | `id를 받거나 내 것을 조회하는 회원 API면`으로 고친다 |
| `docs/plans/2027-01-02-other-member-list-test.md` (신규) | 이 계획의 사본 |

`CHANGELOG.md`는 쓰지 않는다. 사용자에게 닿는 변경이 없는 `test` 커밋이다. 2027-01-02 계획(#379)은 뒤집지 않으므로 고치지 않는다.

### 1. 목록에 남의 것이 섞이지 않는지

```kotlin
unchanged("BookmarkFolderController.getBookmarkFolders") { bookmarkFolderController.getBookmarkFolders(it).data }
unchanged("NotificationController.getNotifications") { member ->
    allPages { cursor -> notificationController.getNotifications(cursor, 1, member).data.let { it to it.nextCursor } }
}
```

`ApiResponse`에는 응답 시각이 들어 있어 `data`만 비교한다. 넣은 뒤에는 `entityManager.clear()`로 읽어 둔 값을 비운다.

| API | 확인하는 경우 | 남이 하는 일 |
|---|---|---|
| `PostController.getAllPosts` | 전체, 글자 검색, `isMyPosts`, `isPrivate` | 개인 것 |
| | `isBookmarked`, `isLiked` | 공개 글에 북마크·좋아요 |
| `BookmarkFolderController.getBookmarkFolders` | 폴더, 폴더별 개수, 미분류 개수 | 개인 것 |
| `BookmarkFolderController.getBookmarkedPosts` | `all`, `uncategorized` | 공개 글에 북마크 |
| `NotificationController.getNotifications`, `getSummary` | 목록 끝까지, 안 읽은 수 | 개인 것 |
| `CommentController.getMyComments` | 끝까지 | 개인 것 |
| `ReportController.getPendingReports` | 전체 | 개인 것 |
| `AppealController.getAppeals` | 전체 | 개인 것 |
| `MemberController.getAccount` | 전체 | 개인 것(남의 이메일을 바꿈) |

- "개인 것"은 비공개 글과 거기 단 댓글·북마크·좋아요, 폴더, 알림, 신고, 숨긴 글, 공개 글에 적은 메모다. 내 피드에 남의 메모가 나오는지도 함께 본다.
- 다음 쪽까지 읽히도록 부르는 회원의 글, 댓글, 알림, 북마크를 두 개씩 준비한다.
- 이유를 적고 빼는 API는 네 개다. `CategoryController`의 전체 목록(공통 목록), `LinkPreviewController.previewLink`(바깥 페이지의 정보), `AuthController.checkEmailAvailability`와 `MemberController.checkNicknameAvailability`(가입 여부를 모두에게 답하는 API).
- 없어진 API가 표나 이유 목록에 남아 있어도 실패한다.

### 2. 공개 글과 비공개 글을 함께 확인

| 함수 | 비공개 글을 남이 부르면 | 공개 글을 남이 부르면 | 쓰는 곳 |
|---|---|---|---|
| `authorOnly` | 404 | 403 | 글 수정, 공개 범위, 삭제 |
| `visibleOnly` | 404 | 성공 | 상세, 조회 기록, 메모, 댓글 목록·쓰기·답글, 댓글·글 좋아요와 취소, 북마크, 폴더에 담기(하나·여러 개), 신고 |

- 지금 표에서 `PostNotFoundException`을 기대하는 줄을 모두 옮긴다. 주인이 비공개 글에 성공하는지 보는 확인은 그대로 남긴다.
- 신고는 자기 글에 할 수 없어 주인 확인만 뺀다(지금과 같음).
- 공개 글에 성공하는 확인은 DB가 그대로인지 본 다음에 부른다.

### 3. 글자로 받는 id와 겹쳐 든 id

`idsOf`가 세는 것을 넓힌다. 지금 코드에서 새로 잡히는 API는 없을 것으로 본다. 있으면 표에 더한다.

### 순서

1. BE 워크트리를 만든다(`worktree-procedure` skill).
2. 2번과 3번을 먼저 고치고 기존 줄이 모두 통과하는지 본다.
3. 1번을 더한다. 실제로 남의 것이 섞이는 API가 나오면 고치지 않고 **멈춰서 알린다**. 운영 동작이 바뀌는 일이라 따로 승인받는다.
4. 아래 "일부러 깨 보기"를 하고 되돌린다.
5. 문서를 고치고 계획 사본을 넣는다.
6. `plan-verifier`로 대조하고 PR을 연다(`plan-pr-procedure` skill). 병합은 사용자 승인을 받는다.
7. 병합·배포를 확인한 뒤 Notion 글 "본인 확인을 지웠는데 왜 테스트가 모두 통과할까?"에 이번 조치를 더하고 "남은 한계"를 맞춘다.

## 영향 범위

- **화면·API·DB**: 바뀌지 않는다. `src/main`은 고치지 않는다.
- **배포**: `src/**`가 바뀌어 병합하면 같은 운영 코드가 다시 배포된다. 병합 뒤 성공을 확인한다.
- **기존 단언**: 2번에서 표의 줄을 옮기며 확인을 더하기만 한다. 없애거나 약하게 하지 않고, PR에 옮긴 줄을 적는다.
- **앞으로의 개발**: 내 것을 조회하는 회원 API를 새로 만들면 표에 한 줄을 더해야 CI를 통과한다.
- **CI 시간**: 컨테이너는 늘지 않고 경우가 15개쯤 는다. 재서 PR에 적는다.

## 검증 방법

| 확인 | 방법 | 기대 |
|---|---|---|
| 바꾼 테스트 | `./gradlew integrationTest --tests '*OtherMemberAccessIntegrationTest'` (Docker 필요) | 모두 통과 |
| 함께 쓰는 함수 | `./gradlew test --tests '*ControllerSignatureRulesTest'` | 통과 |
| 형식 | `./gradlew ktlintCheck` | 통과 |
| 전체 | PR CI(`ktlintCheck test integrationTest shadowJar`) | 통과 |
| 배포 | 병합한 커밋의 "Deploy to AWS Lambda (SnapStart)"와 운영 헬스 체크 | 성공, 200 |

**일부러 깨 보기** — 하나씩 깨서 이 테스트의 실패 출력을 PR에 남기고 되돌린다. 끝나면 `git diff origin/main -- src/main`이 비어 있는지 본다.

| 깨는 것 | 실패해야 하는 것 |
|---|---|
| 폴더 목록 쿼리의 주인 조건 | 내 폴더 목록 |
| 미분류 개수 쿼리의 주인 조건 | 내 폴더 목록(숫자만 섞이는 경우) |
| 알림 다음 쪽 쿼리의 받는 회원 조건 | 내 알림(다음 쪽만 섞이는 경우) |
| 북마크한 글 id 쿼리의 주인 조건 | 피드 `isBookmarked` |
| `updatePostVisibility`의 글쓴이 확인 | 공개 범위 변경(공개 글) |
| 목록 표에서 한 줄을 뺀다 | 빠뜨림 검사 |
| 비공개 글만 넣는 줄을 `rejected`로 적는다 | `authorOnly`나 `visibleOnly`를 쓰라는 안내 |
| 요청 본문에 `ownerId: String`을, 겹쳐 든 객체에 UUID를 잠깐 더한다 | id 빠뜨림 검사 |

**완료 조건**: 바꾼 테스트가 모두 통과하고, 위 여덟 가지를 깼을 때 모두 기대한 대로 실패하며, `src/main`에 차이가 없고, PR CI와 배포가 성공한다.

## 남은 것

- **그대로 두는 것**: 글 등록은 거절됐다는 것만 증거가 된다. 취소되지 않아도 남는 것은 요청한 본인의 글이라 남의 데이터는 바뀌지 않는다.
- **자동으로 못 찾는 것**: `token`처럼 이름으로 알 수 없는 글자 id, 글자 안에 든 주소(댓글 이미지). 댓글 이미지는 `CommentServiceTest`가 남이 쓰는 이미지를 지우지 않는지 이미 본다.
- **범위 밖**: id 없이 내 것 전체를 바꾸는 API(모든 기기에서 로그아웃, 비밀번호 변경, 탈퇴)는 다루지 않는다. 남의 세션까지 끊는 실수를 기존 테스트가 잡는지는 재지 않았다.
