# 볼 수 없게 된 글의 알림은 요약과 푸시에서도 빼기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #374 · 2026-12-31 대조 · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 계획에 없던 변경(보강): 확인했지만 읽지 않은 알림이 볼 수 있는 글이면 요약에 남고 볼 수 없는 글이면 빠지는지 보는 테스트
- 계획에 없던 변경(보강): 문서 동기화 — `docs/BE-ARCHITECTURE.md`의 "마지막 검토"
- 전제 보충: 요약의 DB 조회는 최대 3번 그대로지만, 확인하지 않은 알림 없이 읽지 않은 알림만 있으면 2번에서 3번이 된다
- 전제 보충: 댓글이 등록된 뒤 푸시가 나가기 전에 데모 계정의 글이 숨겨지면, 글쓴이도 볼 수 없는 글의 댓글 푸시가 갈 수 있다. 이번에 바꾸지 않았다

<!-- plan-result:end -->

> 받는 사람이 볼 수 없는 글(비공개로 바뀌었거나 운영자가 숨긴 글)의 답글은 푸시를 보내지 않고, 알림 요약의 안 읽은 목록에도 싣지 않는다. 알림 기록은 남겨 글이 다시 공개되면 알림함에 나타난다. OWASP 점검 후속(심각도 "하")의 일곱 번째 항목이다.

## Context

우리 규칙은 볼 수 없는 글을 있다는 사실까지 숨기는 것이다(`docs/BE-ARCHITECTURE.md` §7-10). 알림 목록과 종의 숫자는 이 규칙을 지키지만, 알림 요약의 안 읽은 목록(`unread`)과 답글 푸시는 받는 사람이 그 글을 볼 수 있는지 확인하지 않는다. 푸시를 받은 사람은 눌러도 글이 열리지 않는다.

```mermaid
flowchart LR
    R[글쓴이가 옛 댓글에 답글] --> S[알림 저장<br/>지금과 같음]
    S --> L[알림 목록과 숫자<br/>이미 거름]
    S --> U{요약의 안 읽은 목록<br/>볼 수 있는 글인가<br/>이번에 더함}
    U -- 아니오 --> X[뺀다]
    U -- 예 --> Y[싣는다]
    R --> P{푸시<br/>받는 사람이 볼 수 있는 글인가<br/>이번에 더함}
    P -- 아니오 --> N[보내지 않는다]
    P -- 예 --> O[보낸다]
```

### 확인한 사실

| 사실 | 확인 방법 |
| --- | --- |
| `NotificationService.getSummary`는 숫자(`unseenCount`)만 `findVisibleTitles`로 거르고 `unread`는 그대로 돌려준다 | 코드 |
| 답글을 등록할 때는 쓰는 사람만 확인한다(`CommentService.createReply`). 푸시도 받는 사람을 확인하지 않는다(`CommentPostProcessService.sendNotification`) | 코드. 실제로 보내 보지는 않았다 |
| 댓글 푸시는 글쓴이에게 간다. 글쓴이는 자기 비공개 글과 숨긴 글을 볼 수 있다. 글쓴이도 못 보는 글(숨긴 데모 계정 글)에는 다른 사람도 댓글을 달 수 없다 | `PostVisibility`, `CommentService.createComment` |
| FE는 `unread`를 화면에 나온 댓글을 읽음으로 바꾸는 데만 쓴다. 볼 수 없는 글의 댓글은 화면에 나오지 않는다 | FE `useReadListedNotifications.ts` |
| 푸시 문구에는 제목과 내용이 없다. 글과 댓글의 번호만 있다 | `FcmNotificationService` |

### 기준

- 국내: KISA 「주요정보통신기반시설 기술적 취약점 분석·평가 방법 상세가이드」(2026) "불충분한 권한 검증"은 서버에서 권한을 검사하라고 한다. 알림을 따로 다룬 항목은 찾지 못했다.
- 국내 기준이 정하지 않은 "존재를 숨길지"는 우리 규칙(§7-10)을 따른다.

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

### 사용자가 정한 것 (질문 카드 2026-12-31)

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 막을 범위 | 요약과 푸시 둘 다. 알림 기록은 남긴다 | 요약만 막으면 눌러도 열리지 않는 푸시가 계속 간다 |

### Claude가 정한 것

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 푸시를 확인하는 자리 | 보내기 직전(`CommentPostProcessService.sendNotification`)에 기존 함수 `PostLookupService.filterViewerIds`로 확인한다 | 답글을 등록할 때 확인하면 등록과 발송 사이에 비공개로 바뀐 경우를 놓친다. 운영자 처리 알림(`NotificationService.recordModeration`)이 이미 같은 함수를 쓴다 |
| 댓글 푸시 | 바꾸지 않는다 | 받는 사람이 글쓴이라 볼 수 없는 경우가 생기지 않는다 |
| 요약을 거르는 방법 | 숫자와 목록의 글 번호를 모아 `findVisibleTitles`를 지금처럼 한 번만 부른다 | 새 함수가 필요 없고 DB 조회 수도 늘지 않는다. 알림 쿼리에 글의 공개 조건을 넣으면 알림이 글 테이블을 직접 읽게 되어 §7-10의 "post 밖에서는 `PostLookupService`에 묻는다"와 어긋난다 |
| 최근 100건 상한 | 100건을 읽은 다음 거른다 | 볼 수 없는 글의 안 읽은 알림이 많으면 100건보다 적게 실린다. 그만큼 오래된 알림의 점이 글을 봐도 바로 안 사라질 수 있는데, 100건이 넘을 때 지금도 생기는 일이고 알림을 누르면 사라진다 |

## 세부 계획

코드는 BE만 고친다. DB 구조와 응답 형태는 바뀌지 않는다. FE는 동작을 적은 문서만 고친다.

### BE PR

| 위치 | 변경 내용 |
| --- | --- |
| `domain/notification/NotificationService.kt` `getSummary` | `unread`에서도 볼 수 없는 글의 알림을 뺀다. 함수 설명에 목록도 거른다고 적는다 |
| `domain/comment/CommentPostProcessService.kt` `sendNotification` | 답글이면 받는 사람이 글을 볼 수 있는지 확인하고, 볼 수 없으면 보내지 않는다. 확인하는 이유를 주석으로 적는다 |
| `domain/notification/NotificationController.kt` 요약 API 설명 | 볼 수 없게 된 글의 알림은 숫자와 목록에서 뺀다고 적는다 |
| `domain/notification/NotificationIntegrationTest.kt` | 글이 비공개로 바뀌면 `unread`에서 빠지고 글쓴이에게는 남는지, 다시 공개하면 돌아오는지 |
| `domain/moderation/HiddenPostVisibilityIntegrationTest.kt` | 숨긴 글의 알림이 `unread`에서 빠지는지 |
| `domain/comment/CommentPostProcessServiceTest.kt` | 답글 푸시가 공개 글이면 가고, 비공개로 바뀌었거나 숨긴 글이면 안 가는지 |
| `docs/BE-ARCHITECTURE.md` §7-10 | 알림 요약과 답글 푸시도 받는 사람이 볼 수 있는 글일 때만 나간다고 적는다 |
| `CHANGELOG.md` `[Unreleased]` `Security` | 변경 이력 |
| `docs/plans/2026-12-31-hidden-post-notifications.md`(신규) | 이 계획의 사본. 공개 저장소라 고치기 전 문제를 설명하는 문장은 줄여 쓸 수 있고, 줄이면 결과 블록에 적는다 |

### FE PR (문서만, BE 배포 뒤)

| 위치 | 변경 내용 |
| --- | --- |
| `docs/FCM-PUSH-NOTIFICATION.md` "알림을 보내지 않는 경우"와 순서도 | 받는 사람이 볼 수 없게 된 글의 답글을 더한다 |
| `docs/NOTIFICATION-INBOX.md` "알림이 남는 기간"의 표 | 비공개로 바뀐 글은 안 읽은 목록에서도 빠지고, 다시 공개하면 나타난다고 적는다 |

BE PR은 `plan-verifier`로 대조하고, 두 PR 모두 CI 통과 뒤 병합 승인을 따로 받는다. 배포를 확인하면 워크트리를 정리하고 점검 메모를 갱신한다.

## 영향 범위

- **볼 수 있는 글의 알림**: 목록, 숫자, 점, 푸시가 그대로다.
- **볼 수 없게 된 글의 답글**: 푸시가 가지 않는다. 글이 다시 공개되면 알림함에 나타나지만 푸시를 뒤늦게 보내지는 않는다.
- **답글을 쓴 사람**: 답글 등록은 그대로다. 푸시가 가지 않았다고 알리지 않는다.
- **성능**: 답글 푸시를 보낼 때 글을 한 번 더 읽는다. 요청 경로 밖(별도 Lambda)이라 답글 등록 시간은 그대로다.
- **바꾸지 않는 것**: 댓글 푸시, 운영자 처리 알림, 알림 저장, FE 코드. FE의 API 스펙 사본은 설명 글만 옛것이 되며 다음에 받을 때 함께 맞춘다.

## 검증 방법

1. **새 테스트**: 고치기 전 코드에서 실패하는 것을 먼저 본다. 고친 뒤 통과하고, 기존 테스트의 기대값은 바꾸지 않는다.
2. **BE 전체**: `./gradlew ktlintFormat check integrationTest shadowJar`, `GATE=1 ./scripts/serving-path-experiment/run.sh`.
3. **FE 문서**: `pnpm check:docs`와 PR CI.
4. **배포 뒤**: 배포 성공, health `UP`, ERROR 로그를 본다. 운영에서 비공개 글로 푸시를 시험하지는 않는다. 계정 두 개와 쓰기 요청이 필요해 테스트로 대신한다.

### 완료 조건

위 1~4를 모두 확인한다.

## 남은 것

없음
