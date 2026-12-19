# BE 저장소에도 "계획에 없던 변경" 검사 넣기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #279 · 2026-12-19 대조 · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 범위: 이 줄까지는 Phase 1(BE PR)의 대조다. Phase 2(규칙셋)와 Phase 3(FE 문서 PR)은 이 PR을 병합한 뒤에 한다
- 계획에 없던 변경(필수): 파일 인자도 `PR_BODY`도 없이 실행하면 통과하던 것을 사용법을 알리고 실패하게 함. FE 검사에서 필수 절을 빼면서 생긴 문제
- 계획에 없던 변경(보강): 템플릿에 계획을 거치지 않은 PR은 절 제목까지 지우라는 안내, 빈 본문 테스트 사례
- 계획에 없던 변경(보강): 필수 체크 하나만 되돌리는 방법, `.claude/CLAUDE.md`의 필수 체크 목록, `docs/DEPLOY.md`의 워크플로 표에 빠져 있던 `serving-path`와 `pr-body`

<!-- plan-result:end -->

> 계획을 거친 BE PR에 승인받지 않은 변경이 남아 있으면 필수 체크 `pr-body`가 실패해 병합을 막는다. FE #729와 같은 규칙이다.

## Context

FE는 2026-12-15(#729)부터 계획에 없던 변경마다 판정을 적게 하고, "승인 없음"이 남으면 병합을 막는다. 2026-12-19에 [#727](https://github.com/BAECHAN/link-sphere_FE_NEW/issues/727)에서 돌아본 결과는 이렇다.

- 계획 PR 38개 중 5개에서 "승인 없음" 행 7개를 잡았다. 잘못 막은 것은 없다.
- 그래서 BE에도 넣기로 했다(사용자 결정).

BE에는 본문 검사가 없다. 검사가 생긴 12-15 뒤에 병합된 BE PR 40개(dependabot 제외)에 FE 규칙을 돌려 보았다(직접 측정).

| FE 검사의 부분 | 결과 | 이유 |
| --- | --- | --- |
| 계획에 없던 변경 표 | 계획 PR 27개 중 23개 통과 | 실패 4개(#238, #247, #252, #276)는 형식 문제. 판정 칸에 시각을 함께 적음, 시각이 없음, 표 대신 문장 |
| 필수 절 4개 | 40개 중 37개 실패 | BE 템플릿은 `Summary`·`Test plan`을 쓰고 영향 범위 절이 없음 |

```mermaid
flowchart TD
  ev["PR 열기 · 본문 수정 · push"] --> bot{"dependabot PR?"}
  bot -->|"예"| skip["건너뜀(통과로 보임)"]
  bot -->|"아니오"| has{"'계획 대비 구현' 절이 있나"}
  has -->|"없음"| ok["통과"]
  has -->|"있음"| row{"모든 행에 판정이 있고<br/>승인 없음이 없나"}
  row -->|"예"| ok
  row -->|"아니오"| fail["실패 → 병합 막힘<br/>고칠 행을 체크 화면에 표시"]
  fail -->|"본문을 고침"| ev
```

## 판단이 필요했던 항목

| 항목 | 결정 | 정한 사람 | 근거·기각한 대안 |
| --- | --- | --- | --- |
| 검사 범위 | 계획에 없던 변경 표만 | 사용자 | 필수 절까지 넣으면 템플릿을 바꾸고 작은 문서 PR도 네 절을 채워야 한다. #727에서 효과를 본 것은 표 검사다 |
| 병합 차단 | 필수 체크 | 사용자 | FE와 같다. 알림만 두면 승인 없이 병합할 수 있다 |
| 규칙을 두는 곳 | FE 코드에서 이 검사에 필요한 부분만 BE에 복사 | Claude | 워크플로가 FE 저장소를 받아 실행하는 안은 BE 병합이 FE 저장소에 묶이고, FE 스크립트가 필수 절까지 함께 본다. 대신 한쪽만 고칠 위험이 남아 두 파일의 주석과 문서에 서로를 적는다. "docs/plans 불변성 확인"도 두 저장소에 따로 있다 |
| 언어 | Node `.mjs`, 외부 패키지 없음 | Claude | BE 스크립트는 Python·셸이지만, 다시 쓰면 같은 규칙이 두 구현으로 갈린다. BE에 `package.json`이 없어 `.mjs`로 둔다 |
| 테스트 | FE 테스트를 `node --test`로 옮겨 같은 워크플로에서 먼저 실행 | Claude | Gradle 테스트에 끼우면 본문만 고쳐도 전체 테스트가 필요해진다 |
| 워크플로 | `ci.yml`과 나눈 `pr-body.yml` | Claude | 본문을 고칠 때마다 전체 테스트가 다시 돌지 않게 한다. FE와 `api-compat.yml`이 같은 이유로 나눴다 |

**위험**

- 필수 체크를 병합보다 먼저 걸면 모든 PR이 "Expected"로 멈춘다. 그래서 병합한 뒤에 건다.
- 건 뒤에는 체크가 한 번도 돌지 않은 열린 PR이 막힌다. 2026-12-19에 열린 BE PR은 0개다. 걸기 직전에 다시 보고, 있으면 본문을 고쳐 돌린다.

## 세부 계획

### Phase 1 — BE PR

| 위치 | 변경 내용 |
| --- | --- |
| `scripts/lib/unplanned-changes.mjs` (신규) | FE `scripts/lib/pr-body.js`의 `findUnplannedChangeProblems`와 그것이 쓰는 함수만 옮김. 판정 규칙과 안내 문구는 글자까지 같음 |
| `scripts/check-pr-body.mjs` (신규) | `PR_BODY` 환경변수나 파일 인자를 받아 검사. FE `scripts/check-pr-body.js`에서 필수 절 부분을 뺀 것 |
| `scripts/lib/unplanned-changes.test.mjs` (신규) | FE `src/test/scripts/pr-body.test.ts`의 `findUnplannedChangeProblems` 묶음을 `node:test`로 옮김 |
| `.github/workflows/pr-body.yml` (신규) | 잡 이름 `pr-body`. `opened`·`edited`·`synchronize`·`reopened`, dependabot 제외, `contents: read`, 경로 필터 없음. 테스트 → 본문 검사 순서. 본문은 환경변수로만 넘김. 액션은 `checkout` 하나이고 BE가 이미 쓰는 SHA |
| `.github/pull_request_template.md` | "계획 대비 구현" 주석에 표 형식, `계획에 없던 변경: 없음`, 승인 시각은 셋째 칸에 적는다는 안내를 더함. 절 이름은 그대로 |
| `.claude/CLAUDE.md` "계획과 PR 본문" | 검사가 보는 것, PR을 열기 전 `node scripts/check-pr-body.mjs <본문 파일>` 실행, 규칙 정본(FE `docs/PR-BODY-CHECK.md` §5.3) |
| `docs/CI-CHECK-GATE.md` | §4.4 `pr-body` 신설, §5 표에 트리거 행과 규칙셋 행의 필수 체크 추가, 검토 날짜 |
| `docs/plans/2026-12-19-be-unplanned-change-check.md` (신규) | 이 계획과 구현 결과 블록 |

`CHANGELOG.md`는 고치지 않는다. 앱 동작이 바뀌지 않는 `ci` 변경이다. `deploy.yml`의 경로 필터에 걸리는 파일이 없어 운영 배포도 돌지 않는다.

### Phase 2 — 필수 체크 (BE PR 병합 뒤)

1. 열린 BE PR을 다시 본다.
2. 규칙셋 `Main Branch Protect`(id 25000908)를 읽어 사본을 스크래치패드에 남긴다.
3. `required_status_checks`에 `{"context": "pr-body", "integration_id": 15368}`만 더해 `PUT`한다. `api-compat`·`serving-path`를 더할 때와 같은 방식이다.
4. 다시 읽어 `check`·`api-compat`·`serving-path`·`pr-body` 네 개이고 나머지 설정이 그대로인지 사본과 비교한다.

되돌릴 때는 같은 배열에서 `pr-body`만 뺀다.

### Phase 3 — FE 문서 PR

| 위치 | 변경 내용 |
| --- | --- |
| `docs/PR-BODY-CHECK.md` §11 | "돌아보기"에 #727 결과, "BE 레포"에 표 검사만 들어갔다는 것을 적음. "의도 대비 결과로 쓴 계획 PR"은 38개 기준 0건으로 고침. 검토 날짜 |
| `docs/TESTING.md` | PR CI 필수 체크 그림의 BE·FE 목록을 실제 규칙셋에 맞춤(지금 BE `serving-path`, FE `pr-body`도 빠져 있음) |
| `scripts/lib/pr-body.js` 머리 주석 | 같은 규칙이 BE `scripts/lib/unplanned-changes.mjs`에도 있으니 함께 고친다는 한 줄 |

## 영향 범위

- **바뀌는 것**: 앞으로 여는 BE PR 중 `## 계획 대비 구현` 절이 있는 것.
- **그대로인 것**: 계획을 거치지 않은 PR, dependabot PR, 이미 병합된 PR, API, DB, 운영 배포, FE 검사 규칙.
- **바꾸면 안 되는 것**: 기존 필수 체크 세 개와 규칙셋의 삭제·강제 push 금지.

## 검증 방법

1. `node --test scripts/lib/unplanned-changes.test.mjs` 통과. "승인 없음" 판정을 일부러 깨면 실패하는지 한 번 확인한다.
2. 위 BE PR 40개 본문에 새 스크립트를 돌려 FE 규칙과 결과가 같은지 비교한다(실패 #238, #247, #252, #276).
3. BE PR에서 한 행을 잠깐 "승인 없음"으로 바꿔 `pr-body`가 실패하고, 되돌리면 통과하는지 본다. 두 실행의 링크를 PR에 남긴다.
4. 본문만 고쳤을 때 `ci.yml`이 다시 돌지 않는지 본다.
5. Phase 2 뒤 `gh api repos/BAECHAN/link-sphere_BE_NEW/rules/branches/main`에 네 체크가 나온다.
6. FE PR은 `pnpm check`, `pnpm check:docs`, `pnpm test`를 돌린다.
7. PR마다 plan-verifier로 대조하고 CI 결과를 본 뒤 병합 승인을 받는다.

**완료 조건**: 두 PR이 병합됐고, 3번의 실패·통과 실행이 있고, 규칙셋에 `pr-body`가 있다.

## 남은 것

- 계획을 거쳤는데 절을 쓰지 않은 PR은 잡지 못한다. FE와 같은 한계다. 12-15 뒤 BE에서 계획 파일을 건드리고 절이 없던 PR 7개는 줄 수로 보아 모두 기존 계획에 몇 줄을 더한 것이다.
- 판정과 승인 시각이 사실인지는 검사하지 않는다. 대조와 병합 승인 때 본다.
