# Link-Sphere BE — 개인정보 보호 정책: 이메일을 어떻게 다루는가

> **문서 성격**: 서사형(설명) — 이메일 등 개인정보를 어디에 어떤 형태로 두고, 왜 그렇게 정했는지를 기록한다. 법률 의견이 아니라
> 개발자가 조문을 읽고 내린 판단이다.
>
> **대상 독자**: 이 레포 BE를 처음 보거나, 개인정보가 드는 컬럼·로그·덤프를 다룰 일이 생긴 개발자.
>
> **읽고 나면**: 이메일 컬럼을 왜 암호화하지 않는지 설명할 수 있고, 언제 다시 검토해야 하는지 알며, 로그 가림·행 삭제·보존
> 기간·중복 검사 한도를 고칠 수 있다.
>
> **마지막 검토**: 2027-01-03 (§5-2에 메일 링크와 관리자 로그인 단계의 토큰 `member_action_tokens`를 더하고 §7·§8의 `LambdaHandler.kt` 위치만 고침). 같은 날 앞서 (§5-3의 DB 비밀번호 행만 고침 — Parameter Store에 남은 `postgres` 비밀번호를 지움). 2027-01-02 (§5-3의 DB 비밀번호 행만 고침 — 앱이 DB 구조 변경과 다른 계정을 씀). 같은 날 앞서 (로그인 세션 `member_sessions`를 §1 그림·§5-2·§5-3·§7·§8에 더하고, 앱 로그 90일이 3개월에 모자라는 것을 §11에 적음). 같은 날 앞서 (§5-3의 DB 비밀번호 행만 고침 — 옛 버전을 이미 지운 것을 반영하고 링크를 바꿈). 2026-12-29 (§5-2의 알림함과 숨긴 기록 행에 운영자가 처리한 알림과 이의를 더하고 §7·§8의 줄 번호를 고침). 같은 날 앞서 (§5-2에 신고 `content_reports`를 더하고, 접속 기록과 숨긴 기록을 지우는 때를 §5-2·§7·§8에 적음). 같은 날 앞서 (§5-2·§5-3의 앱 로그 행과 고시 제8조 문장만 고침 — 로그인과 막힌 요청의 회원 id·IP가 남음). 같은 날 앞서 (§5-2에 숨긴 기록 `content_hides`를, §5-4에 관리자 권한을 준 기록을 더하고, 관리자 작업 기록 행의 대상에 댓글만 더함). 같은 날 앞서 (§5-2·§6의 레이트리밋 키만 고침 — IPv6은 앞 64비트만 남김). 2026-12-28 (§5-2에 관리자의 패스키·복구 코드·허용 주소를 더하고 접속 기록 행만 고침). 2026-12-27 (중복 검사 한도의 설명에서 링크 미리보기 한도를 1시간 한도로 구분만 함). 2026-12-26 (§7에 링크 미리보기 보존만 더함). 2026-12-24 (§5-2의 관리자 작업 기록 행만 고침 — 대상에 봇의 출처와 봇을 더함). 같은 날 앞서 (§5-2에 글의 분석 기록 `post_ai_analysis_logs`만 더함). 2026-12-23 (§5-2에 관리자 사이트 접속 기록 `admin_access_logs`를 더하고 §5-3의 접속기록 문장과 §6의 키 표만 고침). 같은 날 앞서 (§5-2의 나만 보는 메모 행만 고침 — 남의 글에도 적을 수 있게 됨). 같은 날 앞서 (§5-2에 관리자 작업 기록 `admin_actions`만 더함). 같은 날 앞서 (§5-2에 나만 보는 메모 `post_memos` 행만 더함). 같은 날 앞서 (§5-1 2026-12-21 덧붙임에 옛 버전 272개를 지운 것만 더함). 2026-12-21 (§1 그림, §5-2, §7, §8의 행 삭제에 서버에 저장하는 알림함 `notifications`를 더함). 같은 날 앞서 (§5-2 "FCM 토큰" 행에 값이 FID로 바뀐 것만 더함). 2026-12-21 (Spring Boot 4 이동: "기능 자체" 목록의 버전 표기만 고침). 2026-12-21 (§5-1 덧붙임과 §5-3 앱의 DB 비밀번호 행에 환경변수에서 비밀값이 빠진 것만 반영). 2026-12-20 (§5-1에 운영 비밀값 이전 덧붙임과 §5-3에 앱의 DB 비밀번호 행만 더함). 2026-12-20 (§6 레이트리밋 키에 댓글 한도만 더함). 2026-12-17 (§5-2·§5-3·§6·§7·§8에 비밀번호 실패 기록 `password_attempts`를 더하고 그 줄 번호만 고침). 2026-12-16 (§6 레이트리밋 키와 §7 행 보존의 줄 번호만 고침 — 비밀번호 시도 키를 더함). 2026-12-16 (§5-3에 AI 분석 로그 행만 더함). 2026-12-16 (§5-2 업로드 기록이 지워지는 때만 고침). 2026-12-16 (§5-3에 로그인 응답 시간 행만 더함). 2026-12-15 (§9 운영 재확인 결과만 더함). 2026-11-11 (조회 기록 키와 레이트리밋 행 보존 서술, 행 삭제 주기의 룰 이름만 고침). 2026-11-10 (`LambdaHandler.kt` 줄 번호만 고침). 2026-11-06 로그 보존 기간을 바꾸는 경로만 고침. 2026-11-05 최초 작성

## 1. 쉬운 설명

회원 명부를 금고에 넣는 대신, 명부의 사본이 굴러다니는 곳을 치웠다고 보면 된다.

이메일 컬럼을 앱에서 암호화하면 "DB만 털린" 경우는 막지만, 금고 열쇠를 잃으면 전 회원이 로그인하지 못한다. 그리고 이 서비스는 DB
덤프와 그 열쇠가 놓일 곳(Lambda 환경변수)을 같은 AWS 키 하나로 읽을 수 있어, 그 키가 새는 경우는 막지 못한다. 반면 조사해 보니
이메일 원문은 무기한 보존되는 로그와 임시 조회 계정에서 더 쉽게 샜다. 그래서 컬럼은 평문으로 두고 그 지점들을 막았다.

```mermaid
flowchart LR
  B["브라우저"] -->|"HTTPS"| L["Lambda"]
  L -->|"sslmode=require<br/>TLS 없으면 연결 실패"| D[("Supabase<br/>members.email 평문")]
  L -->|"이메일 형태를 &lt;email&gt;로 가림<br/>90일 뒤 삭제"| C["CloudWatch 로그"]
  L -->|"이메일 해시·IP 키<br/>하루 지난 행은 잡이 삭제"| R[("auth_rate_limits")]
  L -->|"이메일 해시·회원 id와 틀린 횟수<br/>30일 지난 행은 잡이 삭제, 잠금은 남김"| W[("password_attempts")]
  L -->|"받는 사람·글·댓글 id와 읽은 시각<br/>90일 지난 행은 잡이 삭제"| N[("notifications")]
  L -->|"회원 id와 로그인·갱신 시각<br/>93일 지난 행은 잡이 삭제"| M[("member_sessions")]
  D -->|"SSE-S3, 30일 + 이전 버전 30일"| S["S3 덤프"]
  S -->|"CloudShell·컨테이너 안에서만 복구"| P["복구 작업 환경"]
  D -->|"email SELECT 권한 없음"| A["임시 조회 계정"]
  X["인터넷"] -->|"IP당 1시간 60회"| V["이메일 중복 검사 API"]
  V --> L
```

## 2. 전제 지식

- **가정한다**: Spring Boot와 Postgres 기초, 이 앱이 Lambda + Supabase로 돈다는 것.
- **가정하지 않는다**
  - 저장소 암호화와 컬럼 암호화의 차이는 §12에 있다.
  - 레이트리밋 구조는 [`TRAFFIC-MANAGEMENT.md`](./TRAFFIC-MANAGEMENT.md), 탈퇴 뒤 익명화는 [`ACCOUNT-DELETION.md`](./ACCOUNT-DELETION.md),
    백업은 [`DEPLOY.md`](./DEPLOY.md) 13장을 먼저 본다.

## 3. 사용한 도구·기술

**기능 자체**

- Spring Boot structured logging의 `StructuredLoggingJsonMembersCustomizer`(모든 JSON 값에 처리기를 건다)
- pgjdbc `sslmode` 연결 속성(Hikari `data-source-properties`로 전달)
- PostgreSQL 컬럼 단위 `GRANT`
- CloudWatch Logs 보존 기간, 기존 `account-purge` EventBridge 잡

**구현·검증 과정에서 쓴 도구**

- `javap`(라이브러리 설치본 확인), Testcontainers, TLS 없는 임시 Postgres 컨테이너, CloudWatch 필터 패턴(건수만 집계)

## 4. 왜 만들었나

"이메일을 암호화해야 하나, 정책은 어떻게 해야 하나"라는 질문에서 시작했다. 2026-11-05 코드와 운영 설정을 직접 측정한 결과는 다음과
같다. 이 문서의 수치는 모두 그날의 직접 측정이고, 이메일 값은 출력하지 않고 건수만 셌다.

| 확인한 것 | 결과 |
| --- | --- |
| 원문 위치 | `members.email` 한 컬럼에 평문. 공개 API로 남의 이메일이 나가는 경로 없음. 글·댓글 소유권은 회원 id로 판정 |
| 규모 | 계정 14개(봇 제외 13개) |
| CloudWatch | 로그 그룹 4개 모두 보존 무기한. `/aws/lambda/link-sphere-api`에 이메일 원문 8건(주소 5개, 7건은 테스트 도메인, 2026-09-28~11-02) |
| `auth_rate_limits` | 이메일 해시 키 17행, IP 키 9행(세 버킷 합계). 2026-09-28 행이 남아 있어 "창이 지나면 사라진다"던 문서와 어긋남 |
| DB 연결 | Lambda URL에 `sslmode` 없음. pgjdbc 42.7.11 기본값은 `PREFER`(`SslMode.of`, `javap`로 확인)라 TLS를 못 쓰면 평문으로 넘어갈 수 있음. 서버는 6543에서 TLS 1.3으로 응답 |
| S3 덤프 | 객체는 SSE-S3(`AES256`). 이메일·비밀번호 해시 포함 |
| AWS 키 | `link-sphere-user` 키 하나로 S3 덤프와 Lambda 환경변수를 모두 읽을 수 있음 |
| 임시 조회 계정 | `members.email` 조회 가능(`has_column_privilege`=`t`). 조회 결과는 세션 기록에 남음 |

## 5. 구조

### 5-1. 결정: 이메일 컬럼은 암호화하지 않는다 (2026-11-05 사용자 결정)

| 선택지 | 막는 것 | 못 막거나 새로 생기는 것 | 판정 |
| --- | --- | --- | --- |
| **A. 평문 유지 + 유출 지점 보완** | 로그·임시 조회·레이트리밋 행·평문 전송으로 새는 경로 | Supabase가 뚫리거나 덤프가 새면 이메일과 bcrypt 해시가 함께 나감 | **채택** |
| B. 컬럼 암호화 + 블라인드 인덱스 | Supabase 쪽 유출, 덤프만 유출된 경우 | 키를 잃으면 전 회원 로그인 불가. `link-sphere-user` 키가 새면 덤프와 키가 같이 나감. 유니크 인덱스(`lower(email)`)·조회·복구 절차를 모두 새로 만들어야 함 | 기각 |

**받아들인 위험은 A의 "못 막는 것" 칸이다.** 판단 근거는 다음과 같다.

- **법:** [안전성 확보조치 기준](https://www.law.go.kr/LSW/admRulInfoP.do?admRulSeq=2100000281400)(고시 제2026-9호, 2026-07-01 시행) 제7조 제2항의
  저장 암호화 대상은 주민등록번호·여권번호·운전면허번호·외국인등록번호·신용카드번호·계좌번호·생체인식정보 7종이고 이메일은 없다.
  제3조는 _"처리하는 개인정보의 보유 수, 유형 및 정보주체에게 미치는 영향 등을 고려하여 스스로의 환경에 맞는"_ 조치를 요구한다.
- **위협 모델:** [OWASP Cryptographic Storage Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Cryptographic_Storage_Cheat_Sheet.html)는
  _"어느 계층이 가장 적절한지는 위협 모델에 달려 있다"_ 고 쓰고, _"민감한 정보를 보호하는 가장 좋은 방법은 애초에 저장하지 않는 것이다"_ 라고도 쓴다(둘 다 번역).
- **저장소 암호화:** [Supabase Security](https://supabase.com/security)는 _"모든 고객 데이터는 저장 시 AES-256으로 암호화된다"_ (번역)고 쓴다. 업체의 주장이고 직접
  검증하지는 못했다.
- **다른 제품(샘플일 뿐, 업계 통계가 아니다):** [Mastodon](https://raw.githubusercontent.com/mastodon/mastodon/main/db/schema.rb),
  [Discourse](https://raw.githubusercontent.com/discourse/discourse/main/app/models/user_email.rb),
  [Supabase Auth](https://raw.githubusercontent.com/supabase/auth/master/migrations/00_init_auth_schema.up.sql)의 공개 스키마는 이메일 컬럼을 평문으로 둔다.

**재검토 조건:** 제7조 제2항 대상 정보를 받게 될 때, 법무 검토에서 요구할 때, 유료 결제·기업 고객이 생길 때.

**2026-12-20 덧붙임:** 운영 비밀값(DB 비밀번호와 외부 서비스 키)을 Lambda 환경변수에서 Parameter Store로 옮기는 중이다(§5-3 "앱의 DB
비밀번호" 행). 다 옮기면 `link-sphere-user` 키로는 운영 비밀값을 읽지 못한다. 암호화 열쇠를 같은 보관함에 둔다면, §1과 위 표 B 칸이 든
문제(같은 키 하나로 덤프와 열쇠를 함께 읽는다)는 생기지 않는다. 위 결정과 재검토 조건은 바꾸지 않았다.

**2026-12-21 덧붙임:** 환경변수에서 비밀값을 뺐다. 지금 도는 버전(273부터)과 `$LATEST`의 환경변수에는 비밀이 아닌 설정만 있다. 그 앞에 발행한
버전(272 이하)의 설정에는 값이 남아 `link-sphere-user` 키로 읽혔다. 2026-12-23에 그 버전 272개를 모두 지워, 지금은 이 키로 읽을 수 있는 운영 비밀값이 없다.

### 5-2. 데이터별 정책

| 데이터 | 저장 형태 | 전송 | 보관 |
| --- | --- | --- | --- |
| 비밀번호 | bcrypt 일방향 해시(제7조 제1항) | TLS | 퍼지 때까지 |
| 이메일 원문 `members.email` | 평문, Supabase 저장소 암호화에 의존 | TLS | 탈퇴 유예 14일 뒤 잡이 `deleted-<id>@deleted.invalid`로 치환 |
| 이메일 해시·IP `auth_rate_limits.bucket_key` | 솔트 없는 SHA-256, IP 원문(IPv6은 앞 64비트). 조회 기록 키에는 IP와 본 글 id가 함께 든다. **개인정보로 다룬다** | TLS | 하루 지난 행을 잡이 삭제, 최대 약 5일. 덤프에는 구조만 들어감 |
| 비밀번호 실패 기록 `password_attempts.attempt_key` | 솔트 없는 이메일 SHA-256 또는 회원 id, 틀린 횟수와 마지막 시각. 가입하지 않은 이메일도 남는다. **개인정보로 다룬다** | TLS | 맞히거나 메일로 비밀번호를 재설정하면 바로. 나머지는 30일 지난 행을 잡이 삭제(최대 약 34일). 회원의 잠금만 풀리거나 탈퇴가 끝날 때까지. 덤프에는 구조만 들어감 |
| 로그인 세션 `member_sessions` | 회원 id, 로그인하거나 갱신한 시각, 끝나는 시각과 끊은 시각, 같은 로그인을 묶는 번호, 로그인한 사이트, 토큰의 SHA-256. 토큰은 무작위 값이라 해시로 로그인할 수 없고 IP와 기기 정보는 담지 않는다. 어느 회원이 언제 서비스를 썼는지가 남으므로 **개인정보로 다룬다** | TLS | 만든 지 93일 지난 행을 잡이 삭제(최대 약 97일). 탈퇴해도 그때까지 남는다. 덤프에는 구조만 들어감 |
| 메일 링크와 관리자 로그인 단계의 토큰 `member_action_tokens` | 회원 id, 용도(이메일 인증, 비밀번호 재설정, 관리자 로그인의 패스키 단계), 만든 시각과 끝나는 시각, 쓴 시각, 같은 메일 요청을 가리는 번호, 토큰의 SHA-256. 토큰 원문은 담지 않는다 | TLS | 지우는 작업이 아직 없고 보관 기간도 정하지 않았다. 쓰거나 만료된 행도, 탈퇴한 회원의 행도 남는다. 덤프에는 구조만 들어감 |
| 앱 로그 | 이메일 형태를 `<email>`로 가림. 로컬 텍스트 로그는 제외. 로그인 성공·실패·로그아웃, 관리자 로그인의 비밀번호 통과, 막힌 요청(권한·잠금·횟수 초과)은 회원 id, IP 원문, 막힌 경로를 남기므로 **개인정보로 다룬다**(2026-12-29, 사용자 결정). 비밀번호·토큰·입력한 이메일은 적지 않는다 | AWS 내부 | 90일. 그 안에 탈퇴해도 남는다 |
| DB 덤프 | SSE-S3 | HTTPS | 30일 + 이전 버전 30일(최대 약 60일) |
| FCM 토큰(2026-12-21부터 새로 저장되는 값은 FID, 앱이 설치된 브라우저마다 Firebase가 붙이는 번호) | 평문(현행 유지, §11) | TLS | 해제·탈퇴 때까지 |
| 알림함 `notifications` | 받는 회원·글·댓글 id, 종류, 온 시각과 확인·읽은 시각. 운영자가 처리한 알림이면 대상이 글인지 댓글인지와, 쓴 회원의 것이면 숨긴 이유. 신고한 회원에게는 이유를 남기지 않는다. 이름·본문·제목은 담지 않고 볼 때 읽는다. 어느 회원이 어느 댓글을 언제 읽었는지, 누구의 글이 왜 숨겨졌는지가 남으므로 **개인정보로 다룬다** | TLS | 90일 지난 행을 잡이 삭제(최대 약 94일). 댓글을 지우면 그 댓글을 가리키는 알림을 바로, 운영자가 댓글을 숨기면 그 댓글이 달렸다는 알림을 바로, 받는 회원의 탈퇴가 끝나면 그때(그 뒤 그 회원의 글에 댓글이 달리거나 운영자가 처리해도 저장하지 않는다). 글을 지우면 댓글의 알림은 바로 지워지고, 글만 가리키는 알림은 목록에서 빠진 채 90일까지 남는다. 덤프에 행도 들어간다 |
| 나만 보는 메모 `post_memos` | 회원·글 id와 직접 쓴 글 200자 이내, 평문. 볼 수 있는 글이면 남의 글에도 적는다. 개인 사정이 들 수 있어 **개인정보로 다룬다**. 응답에는 쓴 사람에게만 싣고(글쓴이도 자기 글에 남이 메모를 적은 것을 알 수 없다), AI 분석·임베딩·앱 로그에는 넣지 않는다. 다만 그 메모를 찾으려고 친 검색어는 다른 검색어처럼 검색 로그에 원문으로 90일 남고, 의미 검색을 하려고 Gemini에도 보낸다. 비공개 글처럼 임시 조회 계정으로는 읽을 수 있다 | TLS | 메모를 비우거나 글쓴이가 글을 지우면 바로, 쓴 회원의 탈퇴가 끝나면 그때. 덤프에 행도 들어간다 |
| 관리자 작업 기록 `admin_actions` | 그 일을 한 관리자의 회원 id, 한 일, 대상(글, 댓글, 봇이 읽는 출처, 봇)의 id, 시각. 다른 회원의 정보와 글 제목은 담지 않는다 | TLS | 지우는 작업이 아직 없다(기록을 보는 화면을 만들 때 기간을 정한다). 관리자가 탈퇴해도 남는다. 덤프에 행도 들어간다 |
| 관리자 사이트 접속 기록 `admin_access_logs` | 로그인·로그인 실패·로그아웃·패스키 등록·복구 코드 사용, 신고 목록이나 이의 목록을 엶, 그 회원 id(회원이 없는 이메일이면 비움), IP 원문, 시각. 입력한 이메일과 그 목록에서 무엇을 봤는지는 담지 않는다. 관리자가 아닌 회원이 시도해도 남으므로 **개인정보로 다룬다** | TLS | 1년 넘게 둔다(고시 제8조). 366일 지난 행을 잡이 삭제(최대 약 370일). 탈퇴해도 남는다. 덤프에 행도 들어간다 |
| 관리자의 패스키 `admin_passkeys` | 회원 id, 자격 증명 번호, 공개 키, 사용 횟수, 등록·마지막 사용 시각. 비밀 키는 기기나 비밀번호 관리자에만 있고 지문·얼굴 정보는 서버에 오지 않는다. 이 값만으로는 로그인할 수 없다 | TLS | 새로 등록하거나 복구 코드를 쓰면 바로 바뀐다. 탈퇴가 끝나면 지워진다. 덤프에 행도 들어간다 |
| 관리자의 복구 코드 `admin_recovery_codes` | 회원 id, 코드의 SHA-256, 만든 시각. 코드는 256비트 무작위 값이라 솔트가 없어도 해시에서 되찾을 수 없다(추론) | TLS | 한 번 쓰거나 새로 등록하면 바로 바뀐다. 탈퇴가 끝나면 지워진다. 덤프에 행도 들어간다 |
| 관리자 로그인을 허용한 주소 `admin_allowed_networks` | IP 원문(IPv6은 앞 64비트), 메모, 넣은 시각. 관리자가 쓰는 곳의 주소라 **개인정보로 다룬다** | TLS | SQL로 지울 때까지([`DEPLOY.md`](./DEPLOY.md) 17장). 덤프에 행도 들어간다 |
| 숨긴 기록 `content_hides` | 운영자가 숨긴 글이나 댓글의 id와 쓴 회원 id, 숨긴 이유, 관리자만 보는 메모(500자 이내), 숨긴 때와 되돌린 때, 쓴 회원이 다시 봐 달라며 적은 글과 관리자의 답(저마다 500자 이내), 보낸 때와 답한 때. 글과 댓글의 내용은 담지 않는다. 다시 봐 달라는 글에는 개인 사정이 들 수 있고, 관리자와 쓴 회원에게만 보인다. 어느 회원의 것을 왜 숨겼는지가 남으므로 **개인정보로 다룬다** | TLS | 되돌린 지 360일 지난 행과, 숨긴 지 360일 지났고 대상이 지워진 행을 잡이 삭제(최대 약 364일). 숨겨져 있는 동안은 둔다. 쓴 회원이 탈퇴해도 남는다. 덤프에 행도 들어간다 |
| 신고 `content_reports` | 신고한 회원과 글·댓글을 쓴 회원의 id, 대상 id, 이유, 신고한 회원이 적은 설명(500자 이내), 신고할 때의 글자(글은 제목·링크·설명, 댓글은 본문), 신고한 때, 처리한 때와 결과. 누가 누구를 왜 신고했는지가 남으므로 **개인정보로 다룬다**. 관리자 사이트에는 닉네임만 보내고, 쓴 회원에게는 누가 신고했는지 알리지 않는다. 앱 로그에도 남기지 않는다(입력 오류 로그에는 칸 이름과 오류 문구만 적힌다) | TLS | 신고한 지 365일 지난 행을 잡이 삭제하고, 90일 지난 행에서는 신고할 때의 글자를 비운다(최대 약 369일과 94일). 처리하지 않은 신고도 같다. 운영자가 글이나 댓글을 완전히 지우면 그 글자는 바로 비운다. 신고한 회원이나 쓴 회원이 탈퇴해도 남는다. 덤프에 행도 들어간다 |
| 글의 분석 기록 `post_ai_analysis_logs` | 글 id, 분석한 계기(글을 올림·글을 고침·관리자가 다시 맡김), 결과와 이유, 읽은 글자 수, 시각. 회원 id와 글의 제목·링크·본문은 담지 않는다. 다른 회원의 비공개 글의 기록도 관리자에게 보인다 | TLS | 글이 있는 동안. 글을 지우면 바로 지워진다. 덤프에 행도 들어간다 |
| 이미지 업로드 기록 `uploaded_images` | 회원 id·결과·시각. 파일 이름과 내용은 담지 않는다 | TLS | 이미지를 쓰는 동안. 댓글을 지우거나 올린 뒤 등록하지 않고 빼면 바로(다른 댓글이나 아바타가 쓰면 남긴다), 아무도 쓰지 않으면 하루 지난 뒤 정리 잡(4일마다)이 지운다. 탈퇴해도 댓글은 남으므로 그 이미지의 기록도 남는다 |

### 5-3. 유출 경로별 위협

| 경로 | 지금 막는 것 | 남는 위험 |
| --- | --- | --- |
| Supabase 쪽 유출 | 저장소 암호화(업체 주장), 공개 테이블 RLS 켬(정책 0개, `V1__baseline.sql`) | 앱 계정으로 읽히면 평문. 받아들임(§5-1) |
| S3 덤프 | SSE-S3, 수명 규칙 | `link-sphere-user` 키가 새면 읽힘. 이 로컬 키는 사용자 결정으로 유지 중 |
| 앱의 DB 비밀번호 | Parameter Store 암호화 값. 읽기 권한은 앱 실행 역할에만 주었고(계정 관리자는 콘솔에서 읽고 쓴다) `link-sphere-user` 키로는 거부된다(2026-12-20, `docs/SECRETS-AND-CONFIG.md` §5). 같은 값이 남아 있던 옛 버전(272 이하)은 2026-12-23에 모두 지웠다 | AWS 콘솔에 로그인한 관리자 계정이 새면 읽힌다. 새어도 그 계정(`link_sphere_app`)으로는 모든 행을 읽고 고칠 수 있지만 표를 지우거나 계정을 만들지는 못한다(2027-01-03, `docs/DEPLOY.md` 16-3). 그것까지 되는 `postgres`의 비밀번호는 GitHub `production-db` 환경 시크릿에 있고 승인받은 실행만 읽는다(16-1). 전환 전 버전이 읽던 Parameter Store의 사본은 2027-01-03에 지웠다 |
| 앱 로그 | 값 처리기 한 곳에서 가림 | 이메일이 아닌 식별자(닉네임 등)는 안 가림. 어느 회원이 언제 어느 IP에서 로그인했는지가 남고 `link-sphere-user` 키로 읽힌다. 가리기 전 8건은 늦어도 2027-01-31에 사라짐 |
| AI 분석 로그의 글 내용 | 글 제목·본문·요약·태그·Gemini 답을 남기지 않고 모델·시간·글자 수·토큰 수만 남긴다(`GeminiClient.logResponse`, 2026-12-16). 비공개 글도 분석하므로 막았다 | 크롤링 로그에는 글 주소가 남는다(실패 원인을 찾는 데 쓴다, 사용자 결정). 그 전 로그는 배포 90일 뒤 모두 사라짐 |
| 레이트리밋 행 | 하루 지난 행 삭제 | 삭제 전 최대 약 5일은 남음. 솔트가 없어 후보 주소가 있으면 대조 가능. 그동안 어느 IP가 어느 글을 열었는지도 남음(조회 기록 키, 2026-11-11) |
| 비밀번호 실패 기록 | 30일 지난 행 삭제, 탈퇴가 끝나면 그 회원의 행 삭제 | 솔트가 없어 후보 주소가 있으면 대조 가능. 그 이메일로 로그인을 시도한 사람이 있었다는 것이 남음 |
| DB 전송 구간 | `sslmode=require`(TLS 없으면 연결 실패) | 인증서는 검증하지 않음. 풀러 인증서가 기본 신뢰 저장소로 검증되지 않아(`openssl` 검증 코드 19) `verify-full`은 CA 인증서를 따로 배포해야 한다. 범위 밖 |
| 임시 조회 | `members.email` 권한 회수 | 이메일로 회원을 찾으려면 Supabase 콘솔 |
| 이메일 중복 검사 API | IP당 1시간 60회 | IP를 돌리면 우회됨. 가입 여부 응답 자체는 그대로(가입 화면 UX) |
| 로그인 응답 시간 | 없는 이메일이어도 비밀번호를 한 번 대조해, 있는 계정과 걸리는 시간을 맞춘다(`AuthService.login`) | 비밀번호 재설정·인증 메일 재발송은 메일을 보낼 때만 발송이 끝나기를 기다려 시간 차이가 날 수 있음(코드로 추론, 재지 않음) |
| 담당자 PC | FileVault 켜짐, 로컬 덤프 없음(2026-11-05 검색). 복구는 CloudShell·컨테이너 안에서 | 제7조 제5항을 충족하는지는 판단하지 못함(§11) |

전송 구간의 근거는 고시 제7조 제4항 _"개인정보를 정보통신망을 통하여 인터넷망 구간으로 송ㆍ수신하는 경우에는 (...) 암호화하여야 한다"_ 이고,
임시 조회의 근거는 제12조 제1항 _"용도에 따라 출력 항목을 최소화하여야 한다"_ 이다. 담당자 PC는 제7조 제5항 _"이용자의 개인정보 (...) 를
개인정보취급자의 컴퓨터, 모바일 기기 및 보조저장매체 등에 저장할 때에는 (...) 암호화한 후 저장하여야 한다"_ 를 본다.

고시 제8조의 1년 보관은 _"개인정보처리시스템에 접속한 자(다만, 정보주체는 제외한다)"_ 의 접속기록이다. 회원 요청을 처리하는 앱 로그와는 별개로
읽어 90일로 정했는데, 이 해석은 법무 확인을 받지 않았다. 일반 회원의 로그인 기록도 같은 이유로 앱 로그에 90일만 둔다. IP를 함께 남기는
근거는 제6조 제1항 제2호 _"접속한 인터넷 프로토콜(IP) 주소 등을 분석하여 개인정보 유출 시도 탐지 및 대응"_ 이다(2026-12-29). DB의 로그인 세션(`member_sessions`)에는 IP가 없고 93일 둔다(§7). 관리자 사이트에 들어온 사람의 접속기록은 앱 로그와 따로 `admin_access_logs`에
남긴다(2026-12-23).

### 5-4. 관리자 권한을 주고 뺀 기록

고시 제5조 제3항은 개인정보처리시스템의 접근 권한을 주거나 바꾸거나 없앤 내역을 3년 이상 보관하게 한다. 관리자 역할은 운영 DB에서 SQL로만 주므로
([`BE-ARCHITECTURE.md`](./BE-ARCHITECTURE.md) §5) 앱에는 그 기록이 남지 않는다. 그래서 주거나 뺄 때마다 아래에 한 줄을 적고 지우지 않는다.
저장소가 공개라 이름과 계정 번호는 적지 않는다.

| 날짜 | 한 일 | 이유 |
| --- | --- | --- |
| 2026-12-23 | 회원 1명에게 관리자 역할(`ADMIN`)을 줌 | 운영자가 관리자 사이트를 쓸 계정 |

## 6. 데이터 모델

원본은 `src/main/resources/db/migration/`이다. `auth_rate_limits`의 키 형태는 다음과 같다.

| `bucket_key` | 개인정보 여부 |
| --- | --- |
| `email-verify:<sha256(email)>`, `password-reset:…` | 이메일 파생값(솔트 없음) |
| `*:ip:<IP>` (`email-availability:ip:<IP>` 포함) | IP 원문. IPv6은 앞 64비트만 든다(`IPBucketKey`) |
| `*:member:<회원ID>` (댓글 한도 `comment-burst:member:<회원ID>`·`comment:member:<회원ID>` 포함) | 회원 id |
| `admin-recovery:<회원ID>` (관리자 복구 코드) | 회원 id |
| `post-view:<글ID>:ip:<IP>` | IP 원문(IPv6은 앞 64비트) + 그 IP가 연 글 id. 비로그인 조회를 하루에 한 번만 세려고 둔다 |
| `post-view:<글ID>:member:<회원ID>` | 회원 id + 연 글 id. 같은 사실이 `post_views`에 이미 있다 |

`password_attempts`(2026-12-17, `V4__create_password_attempts.sql`)의 키는 세 가지다.

| `attempt_key` | 개인정보 여부 |
| --- | --- |
| `login-fail:<sha256(email)>`, `admin-login-fail:<sha256(email)>`(관리자 사이트) | 이메일 파생값(솔트 없음) |
| `password-confirm:<회원ID>` | 회원 id |

## 7. 운영 파라미터

경로는 `src/main/kotlin/com/example/linksphere/` 기준이다.

| 값 | 현재 | 위치 | 왜 이 값인가 |
| --- | --- | --- | --- |
| 이메일 정규식 | `[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}` | `global/common/EmailMaskingLogCustomizer.kt:23` | `user@localhost`처럼 TLD가 없으면 안 가린다 |
| `sslmode` | `require` | `LambdaHandler.kt`의 `data-source-properties.sslmode` | 기본값 `PREFER`는 평문으로 넘어갈 수 있다. `verify-full`은 §11 |
| 레이트리밋 행 보존 | 1일 | `global/ratelimit/RateLimitService.kt:41` | 가장 긴 창(조회 기록 24시간)과 같다. 삭제 조건이 "창 시작이 1일보다 오래됨"이라 끝난 창만 지워진다. 더 긴 창을 쓰면 늘린다 |
| 비밀번호 실패 기록 보존 | 30일 | `domain/member/PasswordAttemptLimiter.kt:31` | 우리가 정한 값. 가입하지 않은 이메일의 해시가 계속 쌓이지 않게 한다. 회원의 잠금은 지우지 않는다(지우면 저절로 풀린다) |
| 알림 보존 | 90일 | `domain/notification/NotificationService.kt:24` | 사용자 결정(2026-12-21). GitHub 알림이 저장하지 않은 것을 [3개월 두는 것](https://docs.github.com/en/subscriptions-and-notifications/concepts/about-notifications)을 참고했다 |
| 링크 미리보기 보존 | 1일 | `domain/linkpreview/LinkPreviewService.kt:26` | 10분이 지나면 아무도 읽지 않는다. 유튜브에서 받은 값을 30일 넘게 두지 않으려고 지운다([`YOUTUBE-DATA.md`](./YOUTUBE-DATA.md)) |
| 신고 보존 | 365일 | `domain/moderation/ReportService.kt:25` | 사용자 결정([계획](./plans/2026-12-26-report-and-hide.md)). 신고를 처리하고 비슷한 신고를 판단하는 데만 쓴다 |
| 신고할 때의 글자 보존 | 90일 | `domain/moderation/ReportService.kt:26` | 사용자 결정(같은 계획) |
| 숨긴 기록 보존(이의와 답 포함) | 360일 | `domain/moderation/ContentHideService.kt:18` | 회원에게 "최대 1년"이라고 알릴 값이라, 4일마다 도는 잡이 늦게 지워도 1년을 넘지 않게 잡았다 |
| 관리자 사이트 접속 기록 보존 | 366일 | `domain/admin/AdminAccessLogService.kt:11` | 고시 제8조가 1년 이상 두라고 한다. 윤년에도 1년이 되게 하루를 더했다 |
| 로그인 세션 보존 | 93일 | `domain/auth/MemberSessionService.kt:63` | 사용자 결정(2027-01-02, [계획](./plans/2027-01-02-member-session-retention.md)). [통신비밀보호법 시행령](https://www.law.go.kr/법령/통신비밀보호법시행령) 제41조 제2항 제2호가 인터넷 로그기록자료를 _"3개월"_ 이상 두게 한다. 가장 긴 3개월(92일)에 하루를 더했다. 이 법이 우리에게 적용되는지는 판단하지 못했다(§11). 로그인이 가는 최대 기간(`SessionSite.maxLifetime`, 30일)보다 길어야 하고 `MemberSessionServiceTest`가 확인한다 |
| 행 삭제 주기 | 4일 | `link-sphere-feed-crawl` EventBridge 룰의 `account-purge` 타겟(레포 밖, [`DEPLOY.md`](./DEPLOY.md) 10장) | 새 룰 없이 기존 잡에 얹었다. 그래서 최대 약 5일 |
| 중복 검사 한도 | IP당 1시간 60회 | `domain/auth/AuthController.kt:58-59` | 계측값이 아닌 판단. 링크 미리보기의 1시간 한도와 같은 값이고 FE는 500ms 디바운스로 호출한다 |
| 로그 보존 | 90일 | CloudWatch 설정(레포 밖). 그룹 4개: `/aws/lambda/link-sphere-api`, `/aws/lambda/link-sphere-be-lambda`, `/aws/apprunner/link-sphere-be/c09223138fad464093519b142e13daf3/application`, 같은 경로의 `/service` | 사고를 늦게 발견해도 볼 수 있는 기간으로 잡은 판단. 지난 로그는 되돌릴 수 없다 |

## 8. 코드 지도와 자주 하는 수정

| 동작 | 파일 |
| --- | --- |
| 로그 가림 | `global/common/EmailMaskingLogCustomizer.kt`, 등록은 `LambdaHandler.kt`의 `logging.structured.json.customizer` |
| TLS 강제 | `LambdaHandler.kt`의 `data-source-properties.sslmode` |
| 행 삭제 | `RateLimitService.purgeExpired`(`:90`) → `RateLimitRepository.deleteOlderThan`, `PasswordAttemptLimiter.purgeExpired`(`:76`) → `PasswordAttemptRepository.deleteStale`, `NotificationService.purgeExpired`(`:175`) → `NotificationRepository.deleteByCreatedAtBefore`, `ReportService.purgeExpired`(`:96`) → `ContentReportRepository.deleteByCreatedAtBefore`·`clearSnapshotsByCreatedAtBefore`, `ContentHideService.purgeExpired`(`:133`), `AdminAccessLogService.purgeExpired`(`:56`) → `AdminAccessLogRepository.deleteByCreatedAtBefore`, `MemberSessionService.purgeExpired`(`:268`) → `MemberSessionRepository.deleteByCreatedAtBefore`. 모두 `domain/purge/AccountPurgeJobHandler.kt`가 부른다 |
| 중복 검사 한도 | `AuthController.checkEmailAvailability` |
| 임시 조회 권한 | Supabase, SQL은 [`DEPLOY.md`](./DEPLOY.md) 12장 |

| 이렇게 고치려면 | 할 일 | 재배포 |
| --- | --- | --- |
| 다른 값도 로그에서 가리기 | `EmailMaskingLogCustomizer`에 치환을 더하고 `EmailMaskingLogCustomizerTest`에 형태를 추가 | 필요 |
| 한도 값 바꾸기 | 위 상수를 바꾸고 `AuthControllerTest`의 기대값과 `TRAFFIC-MANAGEMENT.md` §7-1을 함께 고침 | 필요 |
| 1일보다 긴 레이트리밋 창 추가 | `RETENTION`을 그 창 이상으로 늘린다. 창보다 짧으면 창이 끝나기 전에 행이 지워져 한도가 풀린다 | 필요 |
| 로그 보존 기간 바꾸기 | `aws logs put-retention-policy --log-group-name <그룹> --retention-in-days <일>`을 4개 그룹에 실행. `link-sphere-user`에는 권한이 없어 관리자 권한의 CloudShell에서 한다. `/aws/lambda/link-sphere-api`만은 `link-sphere-infra` 코드(`ApiLogGroup`)로 바꾼다 | 불필요 |
| 로그 속 이메일 건수 세기 | `aws logs filter-log-events --log-group-name /aws/lambda/link-sphere-api --start-time <ms> --filter-pattern '%[a-zA-Z0-9._-]+@[a-zA-Z0-9-]+\.[a-zA-Z]{2,}%'`. 값을 대화나 파일에 남기지 않고 건수만 본다 | 불필요 |

## 9. 검증 결과

2026-11-05 직접 측정. 임시 Postgres(`pgvector/pgvector:pg17`, `ssl=off`)에 앱을 띄워 확인했다.

| 대상 | 방법 | 결과 |
| --- | --- | --- |
| TLS 인자가 실제로 먹는가 | TLS 없는 DB에 인자를 주고 기동, 빼고 기동 | 있으면 health 503 + 로그에 `does not support SSL`, 없으면 200 `UP` |
| 로그 가림(`message`) | 대소문자만 다른 이메일로 가입해 유니크 위반 재현, 가림 유무 비교 | 없으면 `Detail: Key (lower(email))=(주소)`가 그대로 남고, 있으면 `<email>`. 응답은 둘 다 409 `DUPLICATE_MEMBER`라 가입 로직에 영향 없음 |
| 로그 가림(`stack_trace`) | `EmailMaskingLogCustomizerTest`로 실제 logstash 인코더를 태움 | `<email>`. 이메일이 든 예외를 실제 기동에서 만들지 못해 이 필드만 인코더 테스트로 확인했다 |
| 중복 검사 한도 | 같은 IP로 61회, 다른 IP로 1회 | 60회 200, 61번째 429 `RATE_LIMIT_EXCEEDED`, 다른 IP는 200 |
| 행 삭제 경계 | `RateLimitServicePurgeIntegrationTest`(실제 Postgres) | 기준 전 1초 행만 삭제, 기준과 같은 행은 유지 |

운영에서 2026-11-05 배포(`prod` alias 버전 192) 뒤 확인한 결과는 다음과 같다. 이메일 값은 출력하지 않고 건수만 셌다.

| 대상 | 방법 | 결과 |
| --- | --- | --- |
| 기동 | 배포 run 성공 뒤 `/api/actuator/health` | `UP` |
| 중복 검사 한도 | `example.com` 주소로 61회 호출 | 60회 200, 61번째 429 `RATE_LIMIT_EXCEEDED`, `Retry-After` 2954초 |
| 배포 뒤 로그 | 배포 시각 이후 약 10분치를 필터 패턴으로 집계 | 이메일 형태 0건, `does not support SSL` 0건, ERROR 0건 |
| 레이트리밋 행 삭제 | `account-purge` 잡을 1회 호출하고 전후를 `linksphere-ro`로 조회 | 163행 → 6행, 하루 지난 행 157 → 0. 유예가 끝난 계정은 0개라 퍼지 대상은 없었다 |
| 로그 보존 | 사용자가 CloudShell에서 설정한 뒤 `describe-log-groups` | 4개 그룹 모두 90일 |
| 임시 조회 권한 | 사용자가 Supabase에서 `revoke select (email)` 실행 뒤 `has_column_privilege('members','email','SELECT')` | `f`(`select count(email) from members`도 권한 오류) |
| 옛 Supabase Auth에 남은 이메일 | 사용자가 Supabase에서 `select count(*) from auth.users` | 0행, 정리할 것 없음 |

배포 직후에는 로그 표본이 작고 정기 잡을 거치기 전이라, 2026-12-15에 다시 확인했다([#162](https://github.com/BAECHAN/link-sphere_BE_NEW/issues/162)).

| 대상 | 방법 | 결과 |
| --- | --- | --- |
| 배포 뒤 로그 | 배포 시각부터 2026-12-15까지를 §8의 필터 패턴과 Logs Insights로 각각 집계. Insights는 이메일이 아닌 도메인 꼴 글자도 함께 세어 쿼리가 실제로 찾는지 봤다 | 이메일 형태 0건(Insights 175,245줄 중. 대조군은 47,242줄) |
| 가려진 줄(`<email>`) | 같은 기간을 Logs Insights로 조회 | 12줄. 11줄은 og 사본 소급 요약의 `이유@사이트`가 이메일 꼴이라 가려진 오탐이고, 1줄은 Gemini 응답 로그다. 발송 실패·유니크 위반에서 가려진 줄은 없었다 |
| 정기 잡의 행 삭제 | `auth_rate_limits`에서 5일 1시간이 지난 행을 `linksphere-ro`로 집계 | 0행(가장 오래된 행 2026-12-13) |

## 10. 시행착오

- **문서와 주석이 실제와 달랐다.** "창이 지나면 사라지고"(`ACCOUNT-DELETION.md`), "이 테이블 자체엔 PII가 남지 않는다"(`TableAuthRateLimit.kt`,
  SQL 주석)는 둘 다 틀렸다. 정리 코드가 없어 2026-09-28 행이 남아 있었고, 솔트 없는 해시와 IP 원문은 개인정보로 다뤄야 한다. 주석을 고치고 삭제를 추가했다.
- **처음 재현은 유니크 위반 경로를 타지 않았다.** 가입 API로 대소문자만 다른 주소를 두 번 보내면 앞단 확인에서 걸려 Hibernate 로그가 나오지 않았다.
  대문자 주소 행을 DB에 직접 넣어 두니 재현됐다(`MemberServiceIntegrationTest`와 같은 방법).

## 11. 남은 것

- **개인정보처리방침 페이지:** 없는 상태이고, 2026-11-05 이번 범위에서 빼기로 사용자가 결정했다. [개인정보 보호법](https://www.law.go.kr/법령/개인정보보호법)(2026-09-11 시행)
  제30조 제1항은 개인정보처리자에게 처리방침을 _"정하여야 한다"_ 고 쓰고, 제75조 제4항 제8호는 위반을 1천만원 이하 과태료 대상으로 둔다. 제2조 제5호의 개인정보처리자는
  _"업무를 목적으로 개인정보파일을 운용하기 위하여"_ 처리하는 자인데, 이 서비스가 여기 해당하는지는 판단하지 못했다. 재검토 조건: 법무 확인에서 적용 대상이라고 나올 때,
  유료 결제·기업 고객이 생길 때.
- **확인하지 못한 법적 판단:** 이 서비스가 고시·법의 적용 대상인지, FileVault가 제7조 제5항을 충족하는지, 암호화가 유출 신고를 면제하는지. 개인정보위
  [2026 작성지침](https://www.privacy.go.kr/front/bbs/bbsView.do?bbsNo=BBSMSTR_000000000049&bbscttNo=20885) PDF도 읽지 못했다(10MB 초과로 도구 실패).
- **앱 로그의 로그인 기록은 3개월에 하루이틀 모자란다:** 로그인 기록은 앱 로그에도 IP와 함께 남는데 보존이 90일이다. 통신비밀보호법 시행령 제41조가
  적용된다면 3개월(최대 92일)을 채우지 못한다. 우리가 이 법의 전기통신사업자인지 판단하지 못해 그대로 둔다(2027-01-02). 재검토 조건: 법무 확인에서
  적용 대상이라고 나올 때.
- **`sslmode=verify-full`:** 인증서까지 검증하는 단계는 범위 밖이다.
- **FCM 토큰 평문 저장, 가입 여부 응답 자체:** 범위 밖이고 현행을 유지한다.

## 12. 용어 사전

- **저장소 암호화:** 디스크·객체를 저장 계층에서 암호화하는 것. 디스크 탈취는 막지만 DB 계정으로 읽으면 평문이다(Supabase AES-256, S3 SSE-S3).
- **컬럼 암호화:** 앱이 값을 암호화해 넣는 것. DB 쪽 유출도 막지만 키 관리가 필요하고 조회·유니크 검사가 어려워진다.
- **블라인드 인덱스:** 컬럼 암호화 뒤 동등 조회를 하려고 따로 두는 키 있는 해시 컬럼.
- **퍼지:** 탈퇴 유예가 끝난 계정을 익명화하는 `account-purge` 잡의 처리([`ACCOUNT-DELETION.md`](./ACCOUNT-DELETION.md)).
- **`adhoc_readonly` / `linksphere-ro`:** 운영 DB 임시 조회 전용 계정과 그 접속 서비스 이름([`DEPLOY.md`](./DEPLOY.md) 12장).
- **`link-sphere-user`:** 로컬 AWS CLI가 쓰는 IAM 사용자.

## 13. 관련 문서

- [`ACCOUNT-DELETION.md`](./ACCOUNT-DELETION.md) — 탈퇴 유예와 퍼지, 재가입 정책의 법적 고려(서울고법 2017나2074963은 이 문서 §5-3에서 재인용했다)
- [`TRAFFIC-MANAGEMENT.md`](./TRAFFIC-MANAGEMENT.md) — 레이트리밋 전체 구조와 한도 표
- [`DEPLOY.md`](./DEPLOY.md) — 임시 조회 계정(12장), 백업·복구(13장), 운영 로그 읽기
- [`plans/2026-11-05-email-data-protection.md`](./plans/2026-11-05-email-data-protection.md) — 이 정책을 정한 계획
