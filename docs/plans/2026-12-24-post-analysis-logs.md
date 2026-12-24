# 관리자 "글 관리" 화면 — 글마다 분석 기록을 펼쳐 본다

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #348 · 2026-12-24 대조(Phase 1 서버) · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 계획에 없던 변경(보강): 기존 테스트가 새 서비스를 불러오게 하고, 단위 테스트가 만드는 글에 id를 넣었다. 단언은 그대로다
- 계획에 없던 변경(보강): 문서와 주석 동기화 — `docs/OG-THUMBNAIL.md`와 `docs/AI-ASYNC-PROCESSING.md`의 줄 번호, `AIStatusReason.kt`의 제약 이름
- 관리자 화면(Phase 2)과 회원 사이트의 스펙 사본(Phase 3)은 다른 PR이다

<!-- plan-result:end -->

> 글을 분석할 때마다 언제, 무엇 때문에, 어떻게 끝났는지 한 줄씩 남기고, 관리자 화면의 글 아래에서 펼쳐 보게 한다.

## Context

2026-12-24에 사용자가 "분석관련 로그도 남겨놔야할듯 관리자페이지에서"라고 요청했다.

- **지금은 마지막 결과만 남는다.** `posts`의 `ai_status`, `ai_status_reason`, `ai_content_length`, `ai_requested_at`은 다시 분석할 때마다 덮어쓴다. 두 번 실패한 글과 한 번 실패한 글이 화면에서 똑같다.
- **`admin_actions`에는 결과가 없다.** 관리자가 어떤 글을 언제 맡겼는지만 있다. 글을 올릴 때나 회원이 고칠 때의 분석은 아예 없다.

분석을 맡기는 순간 기록 한 줄을 만들고, 끝나면 그 줄에 결과를 적는다.

```mermaid
sequenceDiagram
  participant W as 글 등록·수정, 다시 맡기기
  participant P as posts
  participant L as post_ai_analysis_logs (새 표)
  participant J as 분석 작업
  W->>P: 처리 중으로 바꿈
  W->>L: 한 줄 추가 (계기, 시각, 처리 중)
  Note over W,L: 한 트랜잭션. 본문을 못 읽었으면 이유까지 적고 끝난다
  W->>J: 커밋 뒤 맡김
  alt 끝남
    J->>P: 결과와 이유 저장
    J->>L: 그 글의 가장 최근 줄에 같은 결과를 적음
  else 멈춤
    Note over L: 처리 중인 채로 남는다. 1시간이 넘으면 "멈춤"으로 보인다
  end
```

## 대화와 달라진 점

시안에 없던 동작 일곱 가지를 새로 정했다. 답(질문 12-24 "달라진 점", 두 번 물음): 일곱 가지 모두 넣는다.

- 여러 글의 기록을 함께 펼칠 수 있다.
- 쪽·탭을 옮기거나 검색하면 펼친 기록이 접힌다.
- 멈춘 분석도 남긴다. 도는 중이면 "처리 중", 1시간이 넘으면 "멈춤"이다. 끝나기 전에 다시 맡긴 것도 "멈춤"으로 남고 이유는 "끝나기 전에 다시 맡겼어요"다.
- 본문을 못 읽어 AI까지 가지 못한 글도 한 건으로 남긴다. 이런 글은 기록이 있는데 "마지막 분석"이 "기록 없음"이라 서로 어긋나므로 "분석 안 됨"으로 바꾼다.
- 회원이 링크는 두고 제목만 비워도 다시 분석하므로, 시안의 "회원이 링크를 바꿈"을 "회원이 글을 고침"으로 바꾼다.
- 기록에는 그 분석의 결과를 그대로 적는다. 새 요약이 비어 예전 요약을 남긴 글은 목록에서는 "완료", 기록에서는 "내용 부족"이다.
- 다른 회원의 비공개 글도 기록을 펼칠 수 있다. 결과와 시각만 보이고 제목·링크·닉네임은 지금처럼 가린다.

## 판단이 필요했던 항목

### 사용자가 정한 것 (2026-12-24 대화)

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| 기록을 보는 자리 | 글 아래로 펼치기(시안 A). "마지막 분석" 아래 "기록 N건" 버튼 | 옆 창(시안 B)은 표의 다른 줄을 가린다. Carbon도 덧붙이는 정보를 펼치는 줄에 둔다([Data table usage](https://carbondesignsystem.com/components/data-table/usage/)) |
| 남길 분석 | 모든 분석(글을 올릴 때, 회원이 글을 고쳤을 때, 관리자가 다시 돌렸을 때) | 관리자가 돌린 것만 남기면 처음에 왜 실패했는지 알 수 없다 |
| 보관 | 글이 있는 동안. 글을 지우면 함께 지워진다 | 기간을 두면 지우는 작업이 따로 필요하다 |
| 펼침 | 여러 글을 함께 펼칠 수 있다. 쪽·탭을 옮기거나 검색하면 접힌다 | 한 번에 한 글만 펼치면 글끼리 비교할 수 없다. 접히는 때는 고른 글이 풀리는 때와 같다 |

### Claude가 정한 것

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| 예전 글 | 배포한 뒤부터 쌓이고, 기록이 없는 글에는 버튼이 없다(대화에서 미리 알림) | 덮어쓴 결과는 되살릴 수 없다 |
| 저장하는 곳 | 새 표 `post_ai_analysis_logs`. 이름은 `admin_access_logs`의 선례를 따른다 | `admin_actions`에 결과를 더하는 안: 관리자가 한 일만 담는 표라 글을 올릴 때의 분석이 들어갈 수 없다. 비슷한 이름 확인: 작업 이름 `ai-analysis`, 응답 객체 `AIAnalysisResult`와 어근이 같고 뜻도 같은 분석이다 |
| 줄을 만드는 때 | 맡길 때 만들고 끝나면 채운다 | 끝날 때만 만들면 멈춘 분석이 남지 않는다. 작업에 넘기는 `PostContentCrawledEvent`에도 계기를 더해야 한다. 맡길 때 만들면 이벤트는 그대로다 |
| 결과를 적는 줄 | 그 글의 가장 최근 줄. 글을 잠근 같은 트랜잭션에서 적는다 | 맨 위 기록이 늘 `posts`의 마지막 결과와 같다. Lambda가 작업을 다시 실행해도 줄이 늘지 않는다 |
| 계기 | 새 enum `PostAIAnalysisTrigger`: `UPLOAD`, `EDIT`, `ADMIN` | 있는 값으로는 못 가른다. `ai_retried`는 관리자인지만 알려 주고, `AdminActionType`은 관리자가 한 일의 종류다 |
| 기록을 쓰고 읽는 클래스 | 새 `PostAIAnalysisLogService`와 저장소 | `AdminActionService`는 관리자 id를 받아 `admin_actions`에 남기는 것이라 못 쓴다. `PostWriteProcessor`가 `PostMemoService`를 부르는 모양을 따른다 |
| 화면에 주는 상태 | 있는 `PostAdminStatus`를 쓰고, 줄마다 서버가 정한다 | 화면의 배지 이름과 색(`STATUS_INFO`)을 그대로 쓴다. `ADMIN_STATUS` 식은 `posts` 한 행을 보는 JPQL이라 기록에는 못 쓴다. 두 규칙이 어긋나지 않는지 테스트로 묶는다 |
| 기록을 주는 API | `GET /admin/post`의 글마다 `analysisLogs`로 함께 준다 | 펼칠 때 따로 받으면 기다리는 화면과 실패 화면이 더 필요하고, 5초마다 하는 상태 확인과도 따로 맞춰야 한다. 화면은 한 쪽이 10건이라 조회 한 번이 느는 정도다 |
| 화면 부품 | 새 `AnalysisHistory.tsx`(버튼과 목록). `@baechan/ui`의 `Button`과 `Badge`를 쓴다 | `@baechan/ui`의 atoms·elements·layouts 목록과 `accordion`·`collapsible`·`timeline`·`disclosure` 검색에서 펼치는 줄이나 기록 목록 부품이 나오지 않았다. `src/features/post-management`에도 없다. 쓰는 곳이 하나라 공용으로 올리지 않는다 |

### 위험과 한계

- **글 등록과 수정이 새 표에 기댄다.** 기록 저장이 실패하면 등록도 함께 취소된다. 같은 DB에 한 줄을 더하는 일이라 따로 실패할 일이 드물다고 봤고, 나누면 기록이 빠져도 모른다.
- **로컬 백필 도구는 새 줄을 만들지 않는다.** `PostAIBackfillRunner`와 `PostLocaleBackfillRunner`로 돌리면 가장 최근 줄의 결과가 바뀐다. 다시 분석하는 일은 이제 관리자 화면으로 할 수 있어 도구는 고치지 않는다.
- **배포하는 순간 돌던 분석은 기록이 없다.** 적을 줄이 없으면 아무것도 하지 않는다.

## 세부 계획

### Phase 1: 서버 (BE PR)

SQL과 문서를 뺀 경로는 `src/main/kotlin/com/example/linksphere/domain/post/` 기준이다.

| 위치 | 변경 내용 |
|---|---|
| `src/main/resources/db/migration/V18__create_post_ai_analysis_logs.sql` (신규) | 칸은 `id`, `post_id`, `trigger_type`, `status`, `reason`, `content_length`, `requested_at`. 글을 지우면 함께 삭제, `(post_id, requested_at DESC)` 색인, 값 제약 세 개, RLS, 설명. 번호는 만들 때 다시 확인한다 |
| `TablePostAIAnalysisLog.kt`, `PostAIAnalysisLogRepository.kt`, `PostAIAnalysisLogService.kt` (신규) | 줄 추가, 가장 최근 줄에 결과 적기, 글 여러 건의 기록 읽기(최신부터), 줄마다 `PostAdminStatus` 정하기 |
| `PostWriteProcessor.kt` | `create`는 `UPLOAD`, `update`는 `EDIT`로 한 줄을 더한다. 새로 분석하지도 이유를 바꾸지도 않는 수정에는 더하지 않는다 |
| `PostAIAdminService.kt` | `retry`에서 맡겨진 글마다 `ADMIN`으로 한 줄을 더한다 |
| `PostAIResultProcessor.kt` | `saveResult`, `markFailed`, `markWithoutContent`가 결과를 적는다. 링크가 바뀌어 버린 결과는 적지 않는다 |
| `PostAdminDTO.kt`, `PostAdminService.kt`, `PostAdminController.kt` | 글마다 `analysisLogs`(`status`, `reason`, `contentLength`, `trigger`, `requestedAt`)를 더하고 API 설명을 고친다 |
| `docs/AI-ASYNC-PROCESSING.md`, `docs/DATA-PROTECTION.md` §5-2, `README.md`, `CHANGELOG.md`, `docs/plans/2026-12-24-post-analysis-logs.md` | 기록이 쌓이는 길, 새 표의 보관, 파일 목록과 API 표, 변경 이력, 이 계획의 사본 |

**줄마다 상태를 정하는 규칙**

| 저장된 값 | 상태 |
|---|---|
| 처리 중이고 최근 줄이며 1시간 안 | 처리 중 |
| 처리 중인 나머지 | 멈춤 |
| 실패 | 분석 실패 |
| 본문을 못 읽음 | 관리자가 돌렸으면 접속 실패나 내용 부족, 아니면 미분석 |
| 끝났는데 요약이 빔 | 관리자가 돌렸으면 내용 부족, 아니면 요약 누락 |
| 요약이 만들어짐 | 완료 |

**배포**: 병합하면 DB 변경 앞에서 배포가 멈춘다. 승인은 사용자가 한다. 표를 더하기만 해서 옛 서버와 지금 화면은 그대로 동작한다.

### Phase 2: 관리자 화면 (admin PR)

다른 세션이 `feat/post-paging` 워크트리에서 같은 파일(`PostManagementScreen.tsx`, `posts.ts`, `e2e/`)을 고치고 있다. 그 변경이 병합된 뒤 그 위에서 시작한다. 경로는 `src/features/post-management/` 기준이고, `src/`, `e2e/`, `docs/`로 시작하는 것과 `README.md`는 레포 기준이다.

| 위치 | 변경 내용 |
|---|---|
| `src/api/openapi.json`, `src/api/openapi.gen.ts` | 배포된 서버에서 다시 받는다 |
| `AnalysisHistory.tsx` (신규) | "기록 N건" 버튼과 시안 A의 목록. 폰에서는 "마지막 분석" 줄 아래에 둔다 |
| `PostTable.tsx` | 펼친 글의 상태, 글 아래 한 줄. 버튼을 눌러도 글이 골라지지 않게 한다. `requestedAt`이 없고 기록이 있으면 "분석 안 됨" |
| `status.ts` | 기록 한 줄의 이유 문구. 저장된 이유의 문구(`savedReason`)는 함께 쓴다 |
| `e2e/posts.spec.ts`, `e2e/server.ts`, 단위 테스트 | 아래 검증 방법 |
| `README.md`, `docs/plans/2026-12-24-post-analysis-logs.md` | 화면 설명, 이 계획의 사본 |

**기록 한 줄의 문구**

| 자리 | 문구 |
|---|---|
| 계기 | 글을 올릴 때 / 회원이 글을 고침 / 관리자가 다시 돌림 |
| 완료 | 요약을 만들었어요 |
| 멈춤 | 가장 최근 줄은 "1시간 넘게 끝나지 않았어요", 그 아래 줄은 "끝나기 전에 다시 맡겼어요" |
| 미분석인데 저장된 이유가 없음 | 본문을 못 읽었어요 |
| 나머지 | 목록에서 쓰는 이유 문구와 같다 |

### Phase 3: 회원 사이트의 스펙 사본 (FE #887)

열려 있는 FE #887을 Phase 1 배포 뒤의 스펙으로 다시 만들어 한 번에 맞춘다. 관리자 경로만 바뀌고 회원 사이트의 동작은 그대로다.

## 영향 범위

- **회원 사이트**: 화면과 API 응답이 그대로다. 글 등록, 다시 분석하는 수정, 분석 결과 저장에 DB 쓰기가 한 번씩 는다.
- **글 삭제와 탈퇴**: 글이 지워지면 기록도 함께 지워진다.
- **개인정보**: 기록에는 글 id, 계기, 결과(이유와 글자 수), 시각만 담는다. 제목, 링크, 본문, 회원 id는 담지 않는다.
- **배포 순서**: 서버 → 관리자 화면. 지금 화면은 새 응답 칸을 읽지 않으므로 그 사이에도 깨지지 않는다.

## 검증 방법

**완료 조건**: 운영에서 새로 분석한 글에 기록이 쌓이고, 관리자 화면에서 펼치면 계기·결과·이유·시각이 최신부터 보인다. 맨 위 기록은 그 글의 마지막 결과와 같다. 글을 지우면 기록도 없다. 회원 API의 응답은 그대로다.

- **서버 통합 테스트**
  - 등록, 링크를 바꾼 수정, 제목만 비운 수정, 다시 맡기기마다 한 줄이 생긴다. 메모나 공개 여부만 고치면 생기지 않는다.
  - 완료, 빈 요약, 실패, 본문 못 읽음이 가장 최근 줄에만 적히고 앞줄은 그대로다. 작업이 두 번 실행돼도 줄 수가 같다.
  - 도는 중에 링크를 바꾸면 옛 결과가 새 줄에 적히지 않고, 옛 줄은 멈춤으로 나온다.
  - 겹친 다시 맡기기에서 한 줄만 생긴다. 등록이 취소되면 기록도 없다.
  - 줄의 상태가 목록의 상태와 같은지 상태마다 본다. 다르게 정한 두 경우(예전 요약을 남긴 글, 올릴 때 요약된 글)는 따로 적는다.
  - 다른 회원의 비공개 글은 기록이 나와도 제목·링크·닉네임이 없다. 글을 지우면 기록이 지워진다.
  - DB 제약의 값이 enum과 같다(`DBCatalogRulesIntegrationTest`).
- **화면 테스트**: 펼치고 접기, 여러 글 펼치기, 버튼을 눌러도 글이 골라지지 않음, 기록이 없으면 버튼 없음, "분석 안 됨", 처리 중인 기록이 펼친 채로 결과로 바뀜, 쪽·탭을 옮기면 접힘, 비공개 글, 키보드와 접근성(axe)을 데스크톱과 폰 크기로 본다.
- **일부러 깨기**: 가장 최근 줄에만 적기, 계기 구분, 비공개 가림, 멈춤 판정을 하나씩 깨서 테스트가 잡는지 본다.
- **검사**: BE `./gradlew ktlintCheck test integrationTest`, admin `pnpm check`·`pnpm test`·`pnpm build`·`pnpm test:e2e`, FE는 관련 검사만. 전체는 각 PR의 CI로 확인한다.
- **화면 확인**: 데스크톱과 폰 화면을 찍어 보여 준다. 흉내 낸 서버로 찍는다.
- **대조와 병합**: BE와 admin PR은 `plan-verifier`로 비교하고, 병합은 PR마다 사용자가 승인한 뒤 한다. 병합 뒤 배포 성공을 확인한다.
- **운영 확인**: 사용자가 글 하나를 다시 분석한 뒤, 읽기 전용 계정으로 기록과 `posts`의 마지막 결과가 같은지 본다. 어떤 글을 돌리면 되는지는 제목과 위치를 함께 알린다.

## 남은 것

- 누가 어떤 글을 맡겼는지는 지금처럼 `admin_actions`에 남는다. 그것을 보는 화면은 "관리자 기록 보기"에서 만든다.
- 다음 기능은 RSS 피드 관리이고 새로 계획한다.
