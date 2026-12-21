# 외부 서비스를 부르는 클래스 셋의 이름을 `*Client`로 맞춤

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #319 · 2026-12-21 대조 · 이탈 1 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 이탈(절차): 계획은 통합 테스트까지 마친 뒤 대조하기로 했지만, 통합 테스트가 끝나기 전에 대조를 맡김. 그 뒤 통합 테스트가 통과했고 코드는 바뀌지 않음
- 계획에 없던 변경(보강): 새 검사에 `*Service`를 최소 20개 찾아야 한다는 하한선을 둠. 스캔이 비어 조용히 통과하는 것을 막음
- 계획에 없던 변경(보강): `docs/BE-ARCHITECTURE.md` §3에 `*Storage`·`*Invoker`가 맞으면 그것을 쓴다는 기준과 `SupabaseStorageClient`가 `*Client`인 이유를 적음
- 대조 뒤 보완: 새로 적은 문서 문장 넷을 실제 코드에 맞게 고침

<!-- plan-result:end -->

> `GeminiService`·`MailService`·`SupabaseStorageService`를 `GeminiClient`·`MailClient`·`SupabaseStorageClient`로 바꾸고, `*Client`의 뜻을
> 문서에 넓혀 적고, `*Service`가 외부 호출 도구를 직접 쓰면 실패하는 검사를 더한다. API·DB·호출 순서는 그대로다. BE PR 하나와 FE 문서
> 3줄을 고치는 작은 PR 하나다.

## Context

BE 이름 규칙을 하나씩 정하는 중이고, 이 계획은 여덟 항목 중 ⑥ "역할 접미사와 어노테이션"의 둘째 세부다(2026-12-21 대화). 첫 세부는
`@Service`와 `@Component`를 이름으로 가르는 것(#317)이다.

- **지금 상황** — `docs/BE-ARCHITECTURE.md` §3 표와 §10 체크리스트는 외부 API를 부르는 클래스를 `*Client`로 적으라고 하는데, 따르는 것은
  `YoutubeVideoClient` 하나다.
- **막으려는 것** — 우리 규칙은 "외부 호출을 기다리는 동안 트랜잭션을 열어 두지 않는다"(§6)다. `geminiService.…`는 우리 안의
  `postService.…`와 똑같이 보여 밖으로 나가는 느린 호출인지 이름으로 알 수 없다. 이름 때문에 생긴 버그는 확인된 것이 없다.

```mermaid
flowchart TD
    A[최신 main에서 워크트리 · 계획 사본] --> B[검사를 먼저 더함]
    B --> C[옛 이름 셋을 짚으며 실패하는지 확인]
    C --> D[이름 변경 · Component로 바꿈 · 문서]
    D --> E[로컬 검사 · 통합 테스트 · 옛 이름 검색]
    E --> F[plan-verifier 대조 → BE PR → CI]
    F --> G[사용자 병합 승인 → 배포 · 운영 확인]
    G --> H[FE 문서 PR → CI → 사용자 병합 승인]
```

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

| 항목 | 결정 | 근거·기각한 대안 | 정한 사람 |
|---|---|---|---|
| 이름 | 셋 다 `*Client` | 기각: HTTP를 직접 부르는 둘만 — 메일도 밖으로 나가는 호출인데 이름이 갈린다. 기각: 그대로 두고 문서를 고침 — 새로 만들 때 기준이 없다 | 사용자 |
| `*Client`의 뜻 | "외부 HTTP API 호출"에서 "외부 서비스 호출"로 넓힌다 | 메일은 AWS SDK로 보낸다 | 사용자 |
| `FcmService` | 그대로 둔다 | 알림을 보내면서 DB의 토큰도 지우는 업무 처리다(`FcmService.sendToUser`·`deleteStaleTokens`). 문서에 이유를 적는다 | 사용자(질문 본문에 밝힘) |
| 어노테이션 | `@Component` | #317의 규칙이고 `NamingRulesTest`가 막는다 | 사용자(#317) |
| 재발 막기 | `*Service`가 `RestClient`, `software.amazon.awssdk`, `java.net.http`를 직접 쓰면 실패하는 검사를 `NamingRulesTest`에 더한다 | 문서에 적혀 있었는데도 어긋났다. 지금 이 도구를 직접 쓰는 `*Service`는 이번에 바꾸는 셋뿐이다. Firebase는 `FcmService` 때문에 넣지 않는다. 외부 페이지를 읽는 Jsoup도 HTML 정리에 함께 쓰여 넣지 않는다 | Claude |
| 로그 앞머리 `[MailService]`·`[GeminiService]` | 새 클래스 이름으로 바꾼다 | 없어진 클래스 이름이 로그에 남으면 코드를 찾기 어렵다. 이 글자로 찾으라는 문서나 경보는 없다(`docs/`·infra 검색 0건). ⑤에서 그대로 둔 앞머리는 문서가 찾으라고 안내하던 것이라 다르다 | Claude |
| 패키지 위치 | `SupabaseStorageClient`는 `global/common`에 그대로 | §3 "패키지 위치 예외"에 옮기지 않기로 적혀 있다 | 기존 결정 |
| CHANGELOG | 쓰지 않는다 | 사용자에게 닿지 않는 `refactor` | Claude |

비슷한 이름 확인: 라이브러리의 `SesClient`(`MailClient` 안의 `sesClient`)·`RestClient`와 낱말이 같지만 범위가 달라 섞이지 않는다.
우리 클래스 중 겹치는 이름은 없다.

## 세부 계획

### 백엔드

| 위치 | 기존 | 신규 |
|---|---|---|
| `src/main/kotlin/com/example/linksphere/infra/ai/GeminiService.kt` | `GeminiService`, `geminiService` | `GeminiClient`, `geminiClient` |
| `src/main/kotlin/com/example/linksphere/infra/mail/MailService.kt` | `MailService`, `mailService` | `MailClient`, `mailClient` |
| `src/main/kotlin/com/example/linksphere/global/common/SupabaseStorageService.kt` | `SupabaseStorageService`, `supabaseStorageService` | `SupabaseStorageClient`, `supabaseStorageClient` |
| `GeminiServiceHttpTest`, `SupabaseStorageServiceTest` | 옛 이름 | `GeminiClientHttpTest`, `SupabaseStorageClientTest` |

쓰는 곳은 운영 파일 18개와 테스트 파일 39개다(위 파일 포함). 셋 다 `@Service`를 `@Component`로 바꾼다. 로그 앞머리 3곳과 그 문구를 예로
쓰는 `EmailMaskingLogCustomizerTest`의 입력·기대값 글자도 맞춘다(이메일을 가리는지 보는 단언의 뜻은 그대로다).

| 위치 | 변경 내용 |
|---|---|
| `src/test/kotlin/com/example/linksphere/architecture/NamingRulesTest.kt` | `이름이 Service로 끝나는 클래스는 외부 호출 도구를 직접 쓰지 않는다` 검사를 더한다. 기존 `classes`를 그대로 쓴다 |
| `docs/BE-ARCHITECTURE.md` §3 "역할 접미사" | `*Client`의 뜻을 넓히고 예를 더한다. 표 아래에 외부 호출이면 `*Client`, 자기 DB도 함께 다루면 `*Service`(`FcmService`)라는 기준을 적는다 |
| 같은 문서 §2 검사 표, §10 "새 외부 클라이언트", "마지막 검토" 줄 | 새 검사 한 줄, 체크 항목 맞춤, 이번에 고친 곳 |
| `README.md`, `docs/`의 `AI-ASYNC-PROCESSING`·`BE-ARCHITECTURE`·`DATA-PROTECTION`·`DEPLOY`·`PAGINATION`·`PERFORMANCE`, 주석(`build.gradle.kts:281`, `.github/workflows/db-backup.yml:107`) | 바뀐 이름을 맞춘다 |
| `docs/plans/2026-12-21-external-client-naming.md`(신규) | 이 계획의 사본. 대조 뒤 결과 블록을 붙인다 |

고치지 않는 기록: `CHANGELOG.md`, 기존 `docs/plans/*`.

### 프론트엔드

| 위치 | 변경 내용 |
|---|---|
| `docs/SERVICE-GLOSSARY.md:421`·`:460`, `docs/SYSTEM-ARCHITECTURE.md:325` | BE 클래스 이름을 새 이름으로 |

코드 지도(`pages-site/floorplan`)와 지난 계획 문서는 고치지 않는다.

### 절차

- #317 배포를 확인하고 그 워크트리를 정리한 뒤 시작한다.
- 커밋은 하나: `refactor(infra): 외부 서비스를 부르는 클래스 셋의 이름을 Client로 맞춤`.
- 병합은 BE·FE PR마다 사용자 승인 뒤 squash로 한다.

## 영향 범위

- **바뀌지 않는 것**: API 스펙, DB, 외부로 보내는 요청 내용·시간 제한·실패 처리.
- **바뀌는 것**: 로그의 logger 이름과 앞머리 3곳. infra 저장소에서 옛 이름을 쓰는 곳은 0건이다.
- **깨질 수 있는 것**: 빠뜨린 코드 이름은 컴파일 오류로 드러난다. 이름으로 빈을 찾는 곳은 없다.
- **다른 작업과 겹침**: 열린 BE PR #318(다른 세션)이 `FcmService`와 문서를 고친다. 이 계획은 `FcmService`를 건드리지 않아 "마지막 검토" 줄에서만
  충돌할 수 있다.

## 검증 방법

완료 조건은 "옛 이름이 지난 기록 밖에 없고, `*Service`가 외부 호출 도구를 직접 쓰면 테스트가 막으며, 동작·API·DB는 그대로"다.

1. 이름을 바꾸기 전에 새 검사가 셋을 짚으며 실패하고, 바꾼 뒤 통과한다.
2. `./gradlew ktlintCheck test shadowJar` 통과(가짜 서버로 요청 내용을 보는 `GeminiClientHttpTest`·`SupabaseStorageClientTest` 포함).
3. 관련 통합 테스트 통과: `QueryCountBaselineIntegrationTest`, `PostAIJobConcurrencyIntegrationTest`, `AccountPurgeResidueIntegrationTest`.
4. 추적 파일 전체에서 옛 이름이 `CHANGELOG.md`와 `docs/plans/` 밖에 0건(대소문자·확장자를 가리지 않음).
5. CI 필수 체크 `check`·`api-compat`·`serving-path`·`pr-body` 통과.
6. 배포 성공 뒤 운영에서 글 목록 200, 뜻이 비슷한 글을 찾는 검색 한 번(`GeminiClient`를 지남). 메일은 실제로 보내 보지 않고 테스트로만 확인한다.
7. FE PR: `pnpm check:docs`와 CI 통과.

## 남은 것

- ⑥은 이것으로 끝난다. ⑦ 이벤트 이름·위치·리스너 함수 이름, ⑧ 크기 기준은 이 PR 뒤에 하나씩 정한다.
