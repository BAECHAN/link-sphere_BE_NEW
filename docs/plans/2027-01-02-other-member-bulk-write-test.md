# 영구 삭제·탈퇴 취소·로그아웃이 남에게 번지지 않는지 확인하기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #385 · 2027-01-02 대조 · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 이탈·미구현·계획에 없던 변경 없음
- Notion 글 제목 바뀜(2027-01-02): 아래 원문의 "본인 확인을 지웠는데 왜 테스트가 모두 통과할까?"는 지금 "남의 폴더를 고칠 수 있게 망가뜨렸는데 왜 테스트는 통과할까?"다

<!-- plan-result:end -->

> id 없이 내 것 전체를 바꾸는 쿼리 16개 중 기존 테스트가 놓친 4개에서, 피해가 큰 3개에 테스트를 하나씩 더한다. BE 테스트와 문서만 바뀌고 서비스 동작은 그대로다.

## Context

#382는 id를 받는 API와 내 것을 조회하는 API까지 확인했고, id 없이 내 것 전체를 바꾸는 API는 범위 밖으로 남겼다. 기존 테스트가 그 실수를 잡는지 쟀다(2027-01-02, 임시 복제본).

- 쿼리 16개의 "이 회원의 것만" 조건을 하나씩 무력화하고 관련 통합 테스트 173개를 돌렸다. **12개는 잡고 4개는 놓쳤다.**
- 놓친 4개를 한꺼번에 깨고 단위·통합 테스트 2,009개를 모두 돌려도 전부 통과했다.

지금 운영 코드에는 네 곳 모두 조건이 들어 있다. 조건이 사라졌을 때 알려 줄 테스트가 없을 뿐이다.

| 놓친 곳 | 조건이 빠지면(코드로 확인) | 이번에 |
|---|---|---|
| 영구 삭제 확정 `MemberRepository.claimForPurge` | 기한이 지난 탈퇴 회원 모두가 "삭제 완료"로 표시된다. 실제로 지워진 것은 한 명뿐이고 나머지는 다음 실행에서도 빠져 개인정보가 남는다 | 더함 |
| 탈퇴 신청 취소 `MemberRepository.cancelDeletionRequest` | 한 명이 로그인하면 다른 사람의 탈퇴 신청까지 취소된다 | 더함 |
| 이 기기 로그아웃 `MemberSessionRepository.revokeActiveInFamily` | 한 명이 로그아웃하면 모두 로그아웃된다 | 더함 |
| 관리자 로그인 중간 단계 `MemberActionTokenRepository.consumeAllForMember` | 다른 관리자가 로그인을 처음부터 다시 한다 | 둠 |

잡은 12개는 `AccountPurgeResidueIntegrationTest`가 본다. 떠나는 회원(`leaver`)과 남는 회원(`stayer`)에게 같은 데이터를 넣고 남는 쪽이 그대로인지 본다. 놓친 이유는 이 준비에서 **탈퇴를 신청한 회원이 한 명뿐**이어서다. 번져도 바뀔 사람이 없다.

```mermaid
flowchart LR
    subgraph 지금
        A1["떠나는 회원: 탈퇴 신청"] --> B1["영구 삭제"]
        C1["남는 회원: 신청 안 함"] -. "조건이 빠져도<br/>해당하지 않아 그대로" .-> D1["통과 (못 잡음)"]
    end
    subgraph 개선 후
        A2["회원 1: 탈퇴 신청"] --> B2["회원 1만 영구 삭제"]
        C2["회원 2: 탈퇴 신청"] -. "조건이 빠지면<br/>함께 표시됨" .-> D2["실패 (잡음)"]
    end
```

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

사용자가 정한 것은 세 곳에 테스트를 더하고 관리자 로그인 한 곳은 두는 것이다. 아래는 그 안에서 Claude가 정했다.

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| 놓을 자리 | `AccountPurgeResidueIntegrationTest`에 세 개를 더한다 | 두 회원과 세션, 필요한 서비스가 모두 준비돼 있다. 새 파일은 같은 준비와 컨테이너를 하나 더 만든다. `SessionRevocationConcurrencyIntegrationTest`는 요청이 겹치는 순간만 보고 회원도 한 명이다 |
| 로그아웃도 이 파일에 두기 | 둔다. 클래스 주석에 한 줄 더한다 | 파일 이름은 탈퇴지만 이미 "남의 데이터를 건드리지 않는지도 함께 본다"고 적혀 있고 탈퇴 때의 세션 끊기도 여기서 본다 |
| 부르는 함수 | `accountDeletionService.purge`, `memberService.cancelPendingDeletion`, `memberSessionService.revokeByRefreshToken` | 실제 경로가 그대로 부르는 공개 함수다(`AuthService.kt:192`, `:241`). `AuthService`까지 띄우면 메일 등 가짜가 늘어나는데 확인하는 쿼리는 같다 |
| 확인하는 결과 | "두 번째 회원도 나중에 제대로 처리되는가"까지 본다 | 표시 여부만 보면 구현에 묶인다. 실제 피해는 두 번째 회원이 익명화되지 않는 것이다 |
| 새로 만드는 함수 | 없음. `liveSessions`, `MemberRepository`, `jdbc`를 그대로 쓴다 | — |

## 세부 계획

BE 저장소 PR 하나다.

| 위치 | 변경 내용 |
|---|---|
| `src/test/kotlin/com/example/linksphere/domain/member/AccountPurgeResidueIntegrationTest.kt` | 아래 테스트 세 개. `MemberService`·`MemberSessionService`를 `@Autowired`로 받음(이미 `@Import`에 있음). 클래스 주석 한 줄 |
| `docs/BE-ARCHITECTURE.md` §8 표 "남의 것 접근" | 내 것 전체를 바꾸는 일(로그아웃·탈퇴)은 `AccountPurgeResidueIntegrationTest`가 본다고 더함. "마지막 검토"도 맞춤 |
| `docs/plans/2027-01-02-other-member-bulk-write-test.md` (신규) | 이 계획의 사본 |

`CHANGELOG.md`는 쓰지 않는다(사용자에게 닿는 변경이 없는 `test` 커밋).

| 테스트 | 하는 일 | 기대 |
|---|---|---|
| `유예가 끝난 회원이 둘이면 한 명을 영구 삭제해도 다른 한 명은 다음 차례에 지워진다` | 둘 다 탈퇴 신청 → `leaver` 영구 삭제 → `stayer` 영구 삭제 | 첫 삭제 뒤 `stayer`의 이메일은 그대로. 두 번째 `purge`도 `true`이고 `stayer`의 이메일이 익명 값으로 바뀜 |
| `탈퇴 신청을 취소해도 남의 신청은 그대로다` | 둘 다 탈퇴 신청 → `leaver`만 취소 | `leaver`는 취소되고(`true`) `stayer`의 신청 시각은 남음 |
| `이 기기에서 로그아웃해도 내 다른 기기와 남의 로그인은 그대로다` | `leaver`에게 세션을 하나 더 만들고 그 쿠키로 로그아웃 | `leaver`의 살아 있는 세션이 2 → 1, `stayer`는 1 |

테스트는 한 트랜잭션 안에서 돌아 읽어 둔 회원 객체가 남는다. 단계 사이에 `entityManager.flush()`와 `clear()`를 불러 운영처럼 DB에서 다시 읽게 한다.

### 순서

1. BE 워크트리를 만든다(`worktree-procedure` skill).
2. 테스트 세 개를 더하고 통과하는지 본다. 지금 코드에서 실패하면 실제 결함이므로 고치지 않고 **멈춰서 알린다**.
3. 아래 "일부러 깨 보기"를 하고 되돌린다.
4. 문서를 고치고 계획 사본을 넣는다.
5. `plan-verifier`로 대조하고 PR을 연다. CI를 확인한 뒤 병합은 사용자 승인을 받는다.
6. 병합·배포를 확인하고 워크트리를 정리한다. Notion 글 "본인 확인을 지웠는데 왜 테스트가 모두 통과할까?"의 "남은 한계"를 맞추고 이번에 잰 결과를 짧게 더한다.

## 영향 범위

- **화면·API·DB**: 바뀌지 않는다. `src/main`은 고치지 않는다.
- **기존 단언**: 바꾸지 않는다. 기존 준비 데이터도 그대로 쓴다.
- **배포**: `src/**`가 바뀌어 병합하면 같은 운영 코드가 다시 배포된다.
- **CI 시간**: 이미 띄우는 컨테이너에 테스트 세 개가 는다.

## 검증 방법

| 확인 | 방법 | 기대 |
|---|---|---|
| 바꾼 테스트 | `./gradlew integrationTest --tests '*AccountPurgeResidueIntegrationTest'` (Docker 필요) | 기존 4개와 새 3개 통과 |
| 형식 | `./gradlew ktlintCheck` | 통과 |
| 전체 | PR CI | 통과 |
| 배포 | 병합한 커밋의 "Deploy to AWS Lambda (SnapStart)"와 운영 헬스 체크 | 성공, 200 |

**일부러 깨 보기** — 하나씩 깨고 실패 출력을 PR에 남긴 뒤 되돌린다.

| 깨는 것 | 실패해야 하는 것 |
|---|---|
| `claimForPurge`의 회원 조건 | 영구 삭제 테스트 |
| `cancelDeletionRequest`의 회원 조건 | 탈퇴 취소 테스트 |
| `revokeActiveInFamily`의 로그인 묶음 조건 | 로그아웃 테스트 |
| `revokeActiveInFamily`를 회원 전체의 세션을 끊도록 바꿈 | 로그아웃 테스트(내 다른 기기까지 끊기는 경우) |

**완료 조건**: 새 테스트가 통과하고, 네 가지를 깼을 때 모두 기대한 대로 실패하며, `git diff origin/main -- src/main`이 비어 있고, PR CI와 배포가 성공한다.

## 남은 것

- **그대로 두는 것**: 관리자 로그인 중간 단계 끊기. 피해가 다시 로그인하는 정도다.
- **자동으로 못 찾는 것**: 내 것 전체를 바꾸는 API를 새로 만들고 이런 테스트를 빠뜨려도 알려 주는 검사는 없다. 회원 번호가 든 표를 새로 만들 때는 이미 있는 검사가 탈퇴 때 지울지를 정하게 한다.
