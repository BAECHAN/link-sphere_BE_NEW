# 관리자 페이지 1단계 — 관리자 역할과 AI 요약 관리

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #337 · 2026-12-23 대조 · 이탈 2 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현". Phase 1(백엔드)만 대조했고 Phase 2·3은 아직이다

- 이탈(번호): 마이그레이션은 V8·V9·V10이 아니라 V9·V10·V11이다. 먼저 열린 #336이 V8을 쓴다
- 이탈(절차): 실패하는 테스트를 먼저 쓰기로 했는데 코드를 먼저 썼다. 그 뒤 코드를 여섯 군데 일부러 깨서 테스트가 잡는지 확인했다
- 계획대로 줄임: 새 글을 시작하지 않는 기준은 45초가 아니라 15초다. 글 하나의 시간 제한을 더하면 105초(크롤링 5초, 분석 50초, 임베딩 50초)다. 리다이렉트나 모델 재시도가 겹치면 그래도 120초를 넘을 수 있고, 기존 `ai-analysis` 잡도 같다
- 계획에 없던 변경(필수): 다시 읽고 분석하고 넘기는 일을 처리기가 아니라 새 `PostReanalysisService`에 두었다. 처리기는 Service를 부르기만 하는 것이 저장소 규칙이다
- 계획에 없던 변경(필수): 분석을 기다리는 글만 읽는 함수와 본문 없음을 남기는 함수를 `PostAIResultProcessor`에 더했다
- 계획에 없던 변경(필수): 고른 글을 id 순으로 선점한다. 겹친 두 요청이 서로 기다리다 실패하는 것을 막는다
- 계획에 없던 변경(보강): 맡긴 시각과 본문 없음 처리를 보는 통합 테스트 3개
- 계획에 없던 변경(보강): 문서 동기화 — `ACCOUNT-DELETION.md`, `DATA-PROTECTION.md`, `DEPLOY.md`, `OG-THUMBNAIL.md`, `PAGINATION.md`
- 대체됨: Phase 2·3은 link-sphere-admin [`docs/plans/2026-12-23-admin-site.md`](https://github.com/BAECHAN/link-sphere-admin/blob/main/docs/plans/2026-12-23-admin-site.md)(#340)가 대신한다 — 화면을 이 앱의 `/admin`이 아니라 `admin.linksphere.click`의 별도 앱으로 만들고, 평소 쓰는 계정 대신 전용 관리자 계정을 쓴다
- 대체됨: "한 번에 최대 10건"은 [`2026-12-24-post-page-size-and-bulk-retry.md`](2026-12-24-post-page-size-and-bulk-retry.md)(#352)에서 50건으로 늘렸다. 새 글을 시작하지 않는 기준도 15초에서 60초로 바꿨다
- 남은 것 중 끝난 것: 회원 정보를 보는 기능보다 먼저 하기로 한 고시의 접근 권한·접속기록 조항 확인은 [`2026-12-26-report-and-hide.md`](2026-12-26-report-and-hide.md)(#359)를 세우며 했다. 관리자 권한을 준 내역을 남기는 자리는 [`DATA-PROTECTION.md`](../DATA-PROTECTION.md) §5-4다

<!-- plan-result:end -->

> 관리자만 들어가는 `/admin`을 만들고, 첫 기능으로 AI 요약에 문제가 있는 글을 보고 다시 돌리게 한다. RSS 피드 관리, 통계, 글·댓글 관리와 신고는 이 뼈대 위에 하나씩 따로 계획한다.

## Context

학습용으로 관리자 페이지를 만들기로 했다. 쓸모도 있다. 지금은 관리자 역할이 없어 관리 작업을 로컬 명령(`tools/*Runner`)과 SQL로만 한다.

- **권한 뼈대는 있다.** `MemberRole` → `Permission` → `@PreAuthorize`가 동작한다. 역할은 `USER`·`DEMO`뿐이고 DB 제약 `members_role_check`도 두 값만 받는다. FE `Account.role` 타입에는 이미 `ADMIN`이 있다.
- **다시 돌릴 글이 53건 있다**(2026-12-23 운영 DB, 읽기 전용 조회). `FAILED` 15, `NONE` 37, `PENDING` 1이고 이 가운데 7건이 비공개 글이다.
- **작업이 유실되면 `PENDING`이 계속 남는다.** 복구 수단은 로컬 도구 `PostAIBackfillRunner`뿐이다(BE `docs/AI-ASYNC-PROCESSING.md` §5.11).
- **언제 분석을 맡겼는지 기록이 없다.** `posts`에는 `created_at`만 있어, 오래된 글을 다시 돌리면 곧바로 "멈춘 글"로 보인다.
- **제약**: Lambda 제한 시간은 120초다(`BatchJobLimits.kt`). Gemini 무료 한도에 걸리면 다시 `FAILED`가 된다(같은 문서 §5.4).

```mermaid
flowchart LR
  A["/admin/posts<br/>글 선택(최대 10건)"] -->|"POST /admin/post/ai-analysis"| B["권한 검사"]
  B --> C["한 트랜잭션<br/>상태를 PENDING으로 바꿈<br/>+ 작업 기록 저장"]
  C -->|"커밋 뒤"| D["post-reanalysis 잡"]
  D --> E{"링크 본문을<br/>읽었나?"}
  E -->|"예"| F["기존 analyzePost"]
  E -->|"아니오"| G["NONE으로 저장"]
  F --> H{"시간이<br/>남았나?"}
  G --> H
  H -->|"예: 다음 글"| E
  H -->|"아니오: 남은 글"| D
```

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

### 사용자가 정한 것 (2026-12-23 대화)

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| 만들 기능 | AI 요약 관리, RSS 피드 관리, 통계, 글·댓글 관리와 신고 | 하나씩 차례로 완성한다 |
| 공개 범위 | 처음에는 관리자만 | 데모 계정에 보기만 여는 안은 나중에 다시 본다 |
| 남의 비공개 글 | 제목과 링크를 가린다 | 다시 돌리는 데 필요 없는 정보다 |
| 재시도 단위 | 골라서 최대 10건 | 한 건씩은 53번 눌러야 한다 |
| 관리자 계정 | 평소 쓰는 계정 | 전용 계정은 회원 관리를 만들 때 다시 본다 |

### Claude가 정한 것 (구성은 맡김)

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| 위치 | 지금 앱 안의 `/admin`, 지연 로딩 | 별도 앱은 로그인·배포를 하나 더 만들어야 한다 |
| 들어가는 곳 | 관리자에게만 프로필 메뉴에 "관리자" | 하단 탭과 사이드바는 모든 회원이 쓰는 이동 메뉴다 |
| 권한이 없을 때 | 비로그인은 기존 로그인 안내, 일반 회원은 403 화면 | 화면은 안내일 뿐이고 실제 차단은 서버가 한다([OWASP](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html)) |
| 권한 이름 | `ADMIN_AI_ANALYSIS_VIEW`, `ADMIN_AI_ANALYSIS_RETRY` | 보기와 바꾸기를 나눠 두면 나중에 데모에 보기만 줄 수 있다. 비슷한 이름 확인: 기존 `ACCOUNT_*`·`SESSION_*`와 겹치지 않는다 |
| 역할을 주는 방법 | 지금처럼 DB에서 SQL로만 | 화면에서 주면 관리자 계정 하나가 뚫렸을 때 관리자가 늘어날 수 있다 |
| 작업 기록 | 새 표 `admin_actions`에 글마다 한 행. 이번에는 저장만 한다 | 찾아본 기존 표에는 맞는 것이 없다. 로그만 남기면 보존 기간이 지나 사라진다. 보는 화면은 통계 단계에서 만든다 |
| 멈춤 판정 | 새 열 `posts.ai_requested_at`부터 1시간. 비어 있으면 `created_at` | 1시간은 `PostAIBackfillRunner`가 쓰는 값이다 |
| 중복 클릭 | 조건에 맞는 글만 `PENDING`으로 바꾸는 UPDATE로 선점 | BE-ARCHITECTURE §7-2의 기존 방식. 늦은 요청은 건너뛴 글로 센다 |
| 새 잡 `post-reanalysis` | 한 건씩 차례로 처리하고, 정한 시간이 지나면 남은 글을 새 잡으로 넘긴다 | 기존 `ai-analysis`는 이미 읽은 본문을 받으므로 그대로 쓸 수 없다. 글마다 잡을 동시에 띄우면 Gemini 분당 한도에 몰린다 |
| RSS 본문 폴백 | 넣지 않는다 | `post`가 `feed`를 참조하면 패키지 순환이 생긴다. 로컬 도구에는 그대로 남는다 |
| 목록에서 빼는 글 | `COMPLETED`인데 요약이 빈 글 | 본문이 거의 없는 페이지에서 일부러 비운 결과다(`PostAIService.kt`) |

### 위험 관리

| 위험 | 대응 |
|---|---|
| `/admin` API에 권한 검사를 빠뜨림 | `/admin`으로 시작하는 모든 엔드포인트에 `@PreAuthorize`가 있는지 보는 테스트를 더한다 |
| 코드보다 먼저 `ADMIN`을 DB에 넣으면 그 회원을 읽지 못함 | BE 배포를 확인한 뒤 역할을 준다 |
| 다시 돌려도 또 실패 | 기존 요약은 지우지 않는다(`PostAIResultProcessor`의 기존 동작) |
| 마이그레이션 교착 | 표마다 SQL 파일을 나눈다 |
| 잡 재실행 | 아직 `PENDING`인 글만 처리하고, 잡마다 적어도 한 건은 처리해 끝없이 이어지지 않게 한다 |

## 세부 계획

### Phase 1 — 백엔드 (PR 1)

| 위치 | 변경 내용 |
|---|---|
| `src/main/resources/db/migration/V8`·`V9`·`V10` (신규) | V8 `members_role_check`에 `ADMIN` 추가. V9 `posts.ai_requested_at timestamptz` 추가. V10 `admin_actions`(id, actor_id, action, target_type, target_id, created_at) 생성, RLS와 인덱스 포함 |
| `domain/member/MemberRole.kt`, `Permission.kt` | `ADMIN`(기존 계정 권한 4개 + 새 권한 2개)과 권한 2개 추가 |
| `domain/admin/` (신규) | `TableAdminAction`, `AdminActionRepository`, `AdminActionService`(다른 도메인이 부르는 기록 함수) |
| `domain/post/PostAIAdminController.kt` (신규) | `GET /admin/post/ai-status`(상태 필터, cursor, 상태별 건수), `POST /admin/post/ai-analysis`(`postIds` 1~10개 → 맡긴 글과 건너뛴 글) |
| `domain/post/PostAIAdminService.kt`, DTO (신규) | 목록 조회와 남의 비공개 글 가리기, 선점 UPDATE, 작업 기록, 이벤트 발행. 가리는 일은 서버에서 해 응답에 제목과 링크를 싣지 않는다 |
| `domain/post/PostReanalysisJobHandler.kt` (신규) | `UrlMetadataExtractor`로 다시 읽고 `PostAIService.analyzePost`를 부른다. 읽지 못하면 `NONE`으로 저장한다 |
| `PostWriteProcessor.kt` | `PENDING`으로 바꾸는 등록·수정 두 곳에서 `aiRequestedAt`을 채운다 |
| 테스트 | `AccountPermissionSecurityTest` 형태의 역할별 200·403, `/admin` 권한 누락 검사, 겹친 요청, 비공개 글 가리기, 잡 이어 넘기기, `JobWiringTest`, `AccountPurgeResidueIntegrationTest`에 작업 기록을 남기는 이유 |
| 문서 | `BE-ARCHITECTURE.md`(잡 표, 패키지 그래프, 역할·권한 표), `AI-ASYNC-PROCESSING.md` §5.11, `README.md`, `CHANGELOG.md`, "관리자 역할이 없다"고 적은 코드 주석 |

새 글을 시작하지 않는 시간 기준은 45초로 시작한다(Claude가 정한 값). 구현할 때 크롤링과 Gemini의 시간 제한을 더해 120초 안에 끝나는지 계산하고, 넘으면 줄인다.

### Phase 2 — 관리자 역할 주기 (사용자)

BE 배포를 확인한 뒤 사용자가 운영 DB에서 실행한다. 이메일 자리만 바꾸고 결과가 `UPDATE 1`인지 본다. 확인은 Claude가 읽기 전용 계정으로 역할별 수를 세어 한다.

```sql
UPDATE members SET role = 'ADMIN' WHERE email = 'me@example.com' AND deleted_at IS NULL;
```

되돌릴 때는 `'USER'`로 바꾼다. 다음 요청부터 반영된다.

### Phase 3 — 프론트엔드 (PR 2)

**화면을 먼저 고른다.** 실제 부품과 토큰으로 만든 시안 2~3개(표 형태, 목록 형태)를 데스크톱과 폰 크기로 보여 주고, 고른 뒤 구현한다. 문구도 이때 함께 정한다.

| 위치 | 변경 내용 |
|---|---|
| `src/shared/config/route-paths.ts`, `src/app/routes/AppRoutes.tsx` | `/admin`(→ `/admin/posts`)과 `/admin/posts`, 지연 로딩, `isProtectedPath` |
| `src/app/routes/layouts/AdminLayout.tsx` (신규) | `ProtectedLayout` 안에서 계정의 역할을 보고 아니면 403 화면. 관리자 메뉴 자리 |
| `infra/cloudfront-functions/spa-fallback.js` | `APP_ROUTES`에 두 경로 추가. 빠지면 운영에서 404가 된다 |
| `src/entities/admin/post-analysis/` (신규) | `specClient`로 부르는 3-layer API. 재시도 mutation은 `retry: false` |
| `src/features/admin/retry-analysis/`, `src/widgets/admin/analysis-list/`, `src/pages/admin/` (신규) | 상태 필터와 건수, 체크박스(10건까지), 다시 돌리기, 새로고침 버튼, 빈 화면과 오류 화면 |
| `src/widgets/layout/navbar/ui/Navbar.tsx` | 관리자에게만 "관리자" 메뉴 |
| `texts.ts`, MSW 핸들러, `page-a11y-routes.ts`, e2e | 새 문구, 목 응답, 접근성 검사 대상, e2e 시나리오 |
| 문서 | `docs/ADMIN.md`(신규), `CHANGELOG.md`, 계획 색인(`pnpm docs:index`) |

### 다음 단계 (각각 새 계획과 승인)

1. **RSS 피드 관리**: 켜고 끄기, 마지막 수집과 오류. 새 주소 등록은 SSRF 방어와 함께 정한다.
2. **통계**: 가입·글 수, 요약 성공률, 작업 기록 보기.
3. **글·댓글 관리와 신고**: 신고, 검토, 숨기기, 되돌리기.

두 번째 기능을 만들 때 겹치는 화면 부품을 공통으로 뺀다.

## 영향 범위

- **일반 회원**: 화면과 동작이 그대로다. 글 등록·수정 때 `ai_requested_at`이 함께 저장될 뿐이다.
- **관리자가 다시 돌린 글**: 비어 있던 요약, 태그, 카테고리, 설명이 채워질 수 있고, 제목이 빈약하면 제목도 바뀐다. 기존 분석과 같은 규칙이다.
- **API**: 새 엔드포인트만 더해 기존 응답은 바뀌지 않는다.
- **배포 순서**: BE(DB 변경은 사용자 승인) → 역할 주기 → FE. 그 사이에 깨지는 화면은 없다.
- **비용**: 새 AWS 리소스와 의존성은 없다.

## 검증 방법

**완료 조건**: 관리자 계정으로 운영 `/admin/posts`에서 멈춘 글을 골라 다시 돌렸을 때 상태가 바뀌고 `admin_actions`에 기록이 남는다. 일반·데모 계정은 화면에서 403 안내를, API에서 403 응답을 받는다. 일반 회원의 피드와 글 등록은 그대로다.

- **BE**: 실패하는 테스트를 먼저 쓴다. `./gradlew test`와 CI의 통합 테스트를 통과시키고, 권한 검사와 선점 조건을 일부러 깨서 테스트가 실패하는지 본다.
- **FE**: `pnpm type-check`, `pnpm test`, `pnpm lint`, `pnpm check:deps`, `pnpm check:docs`, 관련 e2e와 접근성 검사.
- **화면**: `browser-verification` 절차로 데스크톱과 폰 크기를 녹화해 보여 준다. 쓰기 요청이 운영에 나가지 않게 e2e 모킹으로 찍는다.
- **운영**: 사용자가 1건을 먼저 다시 돌린다. Claude가 읽기 전용 계정으로 상태와 기록을, 로그로 잡 완료를 확인한다. 이상이 없으면 10건을 돌려 `FAILED`가 다시 늘지 않는지 본다.
- **대조**: PR마다 `plan-verifier`로 계획과 비교한다.

## 남은 것

- **RSS 본문으로만 복구되는 봇 글**은 이번 화면으로 풀리지 않을 수 있다. RSS 피드 관리를 계획할 때 다시 본다.
- **회원 정보를 보는 기능**을 만들기 전에는 국내 고시(개인정보의 안전성 확보조치 기준) 원문에서 접근 권한과 접속기록 조항을 확인한다. 이번 단계는 회원 정보를 보여 주지 않는다.
- **`admin_actions` 보존 기간**은 정하지 않았다. 지우는 작업 없이 쌓고, 기록 화면을 만들 때 정한다.
