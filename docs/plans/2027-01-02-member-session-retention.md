# 만든 지 93일 지난 로그인 기록(member_sessions)을 정리 잡이 지우게 함

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #387 · 2027-01-02 대조 · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 계획에 없던 변경(보강): 문서 동기화 — `docs/BE-ARCHITECTURE.md` 패키지 그래프에 purge → auth 의존을, `docs/DATA-PROTECTION.md` §1 그림에 `member_sessions`를 더하고 두 문서의 "마지막 검토"를 맞춤
- 계획에 없던 변경(보강): `docs/DATA-PROTECTION.md` §8에 원래 틀려 있던 `NotificationService.purgeExpired`의 줄 번호를 고침

<!-- plan-result:end -->

> 4일마다 도는 `account-purge` 잡에 `MemberSessionService.purgeExpired`를 더한다. BE PR 1개이고 DB 구조, API, AWS 설정, 화면은 바뀌지 않는다.

## Context

`member_sessions`는 로그인하거나 토큰을 갱신할 때마다 한 줄씩 늘고, 지우는 코드가 없다. 성능 문제는 없다. 하려는 이유는 개인정보 파기다. 비밀번호 실패 기록, 알림, 접속 기록에는 보관 기간이 있는데 이 표만 없고 `docs/DATA-PROTECTION.md`에도 빠져 있다.

```mermaid
flowchart LR
  E["EventBridge<br/>4일마다 07:00 KST"] --> H["AccountPurgeJobHandler"]
  H --> A["기존 정리 8개<br/>탈퇴 계정, 알림, 접속 기록 등"]
  H -->|"이번에 더함"| S["MemberSessionService.purgeExpired"]
  S -->|"만든 지 93일 지난 줄만 삭제"| D[("member_sessions")]
```

### 확인한 사실 (2027-01-02, BE `origin/main` 2a227a64와 운영 읽기 전용 조회)

- 운영 1,164줄, 816 kB, 로그인 145개, 살아 있는 줄 4개. 가장 오래된 줄은 2026-09-28이다. DB 전체는 20 MB다.
- 93일로 지울 줄: 지금 87줄. 실행일 기준으로 1월 6일 149줄, 10일 180줄, 14일 208줄(KST, 그때까지의 누적). 셋 다 살아 있는 줄은 0개다.
- `member_sessions`의 내용은 백업에서 빠져 있다(`db-backup.yml:49`). 지운 줄은 되살릴 수 없다.
- 기존 `purgeExpired`는 모두 `AccountPurgeJobHandler.handle`이 부른다. 룰은 `cron(0 22 */4 * ? *)`(UTC)이다.

### 국내 기준 (같은 날 국가법령정보센터 현행 원문을 읽음)

- [통신비밀보호법 시행령](https://www.law.go.kr/법령/통신비밀보호법시행령) 제41조 제2항 제2호: 법 제2조 제11호 마목(인터넷 로그기록자료)과 사목(접속지 추적자료)은 _"3개월"_ 이상 보관한다. 우리가 이 법의 전기통신사업자인지는 판단하지 못했다.
- [개인정보 보호법](https://www.law.go.kr/법령/개인정보보호법) 제21조 제1항: _"불필요하게 되었을 때에는 지체 없이 그 개인정보를 파기하여야 한다"_.
- [안전성 확보조치 기준](https://www.law.go.kr/LSW/admRulInfoP.do?admRulSeq=2100000281400) 제8조 제1항의 1년 보관은 _"정보주체는 제외한다"_. 관리자의 접속 기록은 이미 `admin_access_logs`에 366일 둔다.

### 꼭 지킬 것 두 가지의 확인 결과

- **살아 있는 로그인의 첫 줄:** 로그인은 첫 줄부터 최대 30일이다(`SessionSite.maxLifetime`, 관리자 8시간). 어떤 줄이 93일 전에 만들어졌다면 그 로그인의 첫 줄은 같거나 더 오래됐으므로 적어도 63일 전에 끝났다. 그래서 만든 시각만 봐도 안전하다.
- **재사용 탐지:** `rotate`는 만료 검사(`MemberSessionService.kt:136`)를 탐지(`:140`)보다 먼저 한다. 만료된 줄은 지금도 탐지에 쓰이지 않는다. 지운 뒤에는 줄을 못 찾아(`:128`) 같은 문구의 `InvalidTokenException`으로 끝난다.
- **달라지는 것:** 93일 넘게 요청 없이 열어 둔 탭은 `TOKEN_EXPIRED` 대신 `INVALID_TOKEN`을 받는다. FE는 자동 갱신 없이 로그인 만료로 안내한다(FE `client.ts:454`). 이런 탭이 다른 탭의 로그인을 이어받을 때는 회원이 같은지 보는 비교(`requireSameMember`)도 건너뛴다. 원래 보안 경계가 아니라고 적힌 확인이고 아주 드물어 그대로 둔다.

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

### 사용자가 정한 것 (2027-01-02)

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 할지, 며칠부터 | 만든 지 93일 지난 줄 | 3개월(최대 92일)을 채우는 가장 짧은 기간. **30일**: 그 법이 적용되면 못 미친다. **1년**: 쓸 곳 없는 기록을 더 둔다. **지금은 안 하기**: 1년에 약 3,900줄, 2.7 MB(최근 7일로 추정)라 탈은 없지만 파기 기준이 계속 빈다 |
| 처음 지울 줄 | 배포 뒤 첫 정기 실행에 맡긴다 | **직접 SQL 실행**: 결과는 같고 손이 더 간다 |

### Claude가 정한 것

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 지우는 조건 | `created_at < now - 93일` | 알림·신고·접속 기록의 `deleteByCreatedAtBefore`와 같다. **로그인 단위로 끝났는지 보는 하위 조회**: 93일이 30일보다 긴 동안은 결과가 같고 쿼리만 어려워진다 |
| 30일과의 관계 지키기 | `SessionSite`의 모든 `maxLifetime`이 보관 기간보다 짧은지 보는 단위 테스트 | 누가 로그인 기간을 93일 이상으로 늘리면 CI가 막는다. 주석만으로는 놓친다 |
| 새 함수 `MemberSessionService.purgeExpired` | 기존 정리 함수와 같은 이름과 모양 | 세션을 지우는 기존 함수가 없다(BE `purgeExpired`·`DELETE FROM` 검색). 다른 서비스의 것은 저마다 자기 표만 지운다 |
| 부르는 곳 | `AccountPurgeJobHandler`에 한 줄 | **새 잡이나 룰**: infra PR이 더 필요하고 얻는 것이 없다 |
| 색인 | 더하지 않는다 | 1,000줄 안팎이고 4일에 한 번이다 |

공식 문서 확인: 해당 없음(저장소에 있는 삭제 방식을 그대로 쓴다).

## 세부 계획

BE 경로는 `src/main/kotlin/com/example/linksphere/` 기준이다. 워크트리를 만들어 작업한다.

| 위치 | 변경 내용 |
| --- | --- |
| `domain/auth/MemberSessionRepository.kt` | `deleteByCreatedAtBefore(cutoff)` 추가. `findFamilyStartedAt` 주석의 "정리하게 되면"을 실제 규칙으로 고침 |
| `domain/auth/MemberSessionService.kt` | `RETENTION = 93일`(이유 주석)과 `purgeExpired(now = Instant.now()): Int` 추가. 클래스가 `readOnly`라 `@Transactional`을 붙임 |
| `domain/purge/AccountPurgeJobHandler.kt` | `memberSessionService` 주입과 호출 한 줄, 상단 주석 |
| `src/test/.../auth/MemberSessionServiceIntegrationTest.kt` | 아래 통합 테스트 2개 |
| `src/test/.../auth/MemberSessionServiceTest.kt` | 보관 기간이 모든 `maxLifetime`보다 긴지 확인 |
| `src/test/.../purge/AccountPurgeJobHandlerTest.kt` | 세션 정리도 불리는지 확인(기존 단언은 그대로 두고 대상만 더함) |
| `docs/DATA-PROTECTION.md` | §5-2에 `member_sessions` 행, §7에 보존 93일(지워지기까지 최대 약 97일), §8 행 삭제, 일반 회원의 로그인 기록 문장, "남은 것" |
| `docs/BE-ARCHITECTURE.md`, `README.md` | `account-purge`가 지우는 목록 |
| `CHANGELOG.md` | `[Unreleased]` 항목 |
| `docs/plans/2027-01-02-member-session-retention.md` (신규) | 이 계획의 사본 |

## 영향 범위

- **읽는 쪽:** 인증 필터, 갱신, 로그아웃, 알림 발송(`findLiveFamilyIds`). 모두 살아 있는 줄만 필요하다.
- **FCM 토큰:** `session_family_id`는 외래 키가 아니고, 살아 있는 로그인만 비교하므로 결과가 같다.
- **동시 요청:** 93일 지난 줄은 만료돼 갱신이 쓰지 않는다.
- **실패할 때:** 잡이 오류로 끝나 기존 알람 메일이 오고 Lambda가 다시 시도한다. 여러 번 돌아도 결과가 같다.
- **되돌리기:** PR을 revert하면 더 지우지 않는다. 이미 지운 줄은 돌아오지 않는다.

## 검증 방법

완료 조건: 정기 실행 뒤 93일 지난 줄이 0개이고, 살아 있던 로그인이 그대로다. 바꾸면 안 되는 것은 로그인 기간, 재사용 탐지, 로그아웃이다.

1. 통합 테스트(실제 Postgres)
   - 93일에서 1초 지난 줄만 지우고 딱 93일과 최근 줄은 남긴다. 다른 테스트의 줄을 건드리지 않게 기준 시각을 과거로 둔다.
   - 지워진 refresh로 갱신하면 `InvalidTokenException`이고, 같은 회원의 살아 있는 로그인은 계속 갱신된다.
2. 새 테스트마다 구현을 일부러 깨서 실패하는지 한 번 확인한다(기간을 20일로 줄이기, 잡의 호출 지우기).
3. BE 저장소 지침의 로컬 검사와 PR CI 전체 통과를 확인하고, `plan-verifier`로 계획과 대조한다.
4. 병합은 사용자 승인 뒤에 하고, 배포 워크플로 성공과 `/api/actuator/health`를 확인한다.
5. 첫 정기 실행(1월 6일 07:00 KST, 그 전에 배포하지 못하면 1월 10일) 뒤에 읽기 전용 계정으로 전체 줄 수, 93일 지난 줄 수, 살아 있는 줄 수를 전후로 비교하고 잡 오류가 없는지 로그를 본다. 세션이 끝나도 잊지 않게 GitHub 이슈로 연다. 잡을 손으로 돌리지 않는다.

## 남은 것

- **앱 로그의 로그인 기록은 90일만 둔다.** 통신비밀보호법이 적용된다면 3개월(최대 92일)에 하루이틀 모자란다. 원래 있던 문제라 이번에 고치지 않고 `DATA-PROTECTION.md` "남은 것"에 적는다.
- **전기통신사업자인지, 개인정보처리자인지의 법적 판단**은 하지 못했다. 기존 문서와 같은 상태다.
