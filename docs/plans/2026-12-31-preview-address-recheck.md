# 링크를 읽은 뒤 주소를 한 번 더 검사하기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #370 · 2026-12-31 대조 · 이탈 1 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 이탈(공개 저장소): 이 사본의 "남은 것" 첫 줄을 줄여 씀. 결정과 할 일은 원문 그대로임
- 계획에 없던 변경(보강): 문서 동기화 — `docs/OG-THUMBNAIL.md`의 마지막 검토 날짜, `docs/BE-ARCHITECTURE.md` "남은 것"의 목록 단계

<!-- plan-result:end -->

> 서버가 남의 사이트를 대신 읽을 때, 접속한 직후 주소를 한 번 더 검사해 내부 주소였으면 읽은 내용을 버린다. 화면과 걸리는 시간은 그대로다. OWASP 점검 후속(심각도 "하")의 네 번째 항목이다.

## Context

링크 미리보기를 만들 때 서버가 그 사이트를 대신 읽는다. 내부 주소를 읽지 못하게 접속 전에 이름을 IP로 바꿔 검사한다(`SafeUrlValidator`). 그런데 접속할 때 이름을 다시 IP로 바꾸므로, 두 번의 답이 다르면 검사한 곳과 접속한 곳이 달라질 수 있다(DNS 바꿔치기, DNS rebinding). `docs/BE-ARCHITECTURE.md` "남은 것"에 위험 후보로 적어 둔 항목이다.

```mermaid
flowchart LR
    A["주소 검사<br/>(지금 있음)"] --> B[접속하고 응답 받기]
    B --> C{"주소 다시 검사<br/>(새로 더함)"}
    C -- 바깥 주소 --> D{다른 주소로 넘기나}
    C -- 내부 주소 --> X[응답을 버리고 실패로 처리]
    D -- 예 --> A
    D -- 아니오 --> E[제목과 본문을 씀]
```

### 확인한 사실

| 사실 | 확인 방법 |
| --- | --- |
| 남이 정한 주소에 접속하는 코드는 `UrlMetadataExtractor.followValidatedRedirects` 한 곳을 지난다. 미리보기, 피드 읽기, 피드 찾기, 그림 사본이 모두 이것을 쓴다 | `safeConnect`와 `safeConnectImage`의 사용처 검색 |
| Java는 이름의 답을 30초 기억한다. 접속할 때 새로 물어본 답도 다시 30초 기억한다 | JDK 17 `InetAddressCachePolicy.java:49`, Lambda Java 17 이미지에서 값 출력(30) |
| 링크 하나를 읽는 시간은 합쳐서 10초까지라, 재검사는 접속에 쓴 답을 본다 | `TOTAL_TIMEOUT_MILLIS` |
| 두 답이 다를 수 있고, 재검사가 이를 잡는다 | 로컬에서 같은 jsoup과 JDK 17로 재현(2026-12-31, 내 컴퓨터 안의 임시 서버만 사용) |

### 기준

- 국내: KISA 「주요정보통신기반시설 기술적 취약점 분석·평가 방법 상세가이드」(2026) 719~721쪽 "서버사이드 요청 위조(SSRF)"는 _"내부 네트워크 대역 및 관리용 포트에 대한 요청을 감지하고 차단"_ 하라고 한다. DNS 바꿔치기는 따로 다루지 않는다.
- OWASP: _"HTTP 클라이언트가 검증한 주소에만 접속하게 하라"_ (번역, [SSRF Prevention Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Server_Side_Request_Forgery_Prevention_Cheat_Sheet.html)). 이번 변경은 여기까지 가지 않는다(아래 "남은 것").

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

### 사용자가 정한 것 (질문 카드 2026-12-31)

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 막는 범위 | 읽은 뒤 한 번 더 검사한다 | 접속 도구를 Apache HttpClient로 바꾸면 접속 자체를 막지만, 10초 한도와 크기 제한, 글자 인코딩을 다시 맞춰야 하고 접속 방식이 달라져 일부 사이트가 막힐 수 있다. 기록만 하면 내용이 새는 것을 막지 못한다 |

### Claude가 정한 것

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 검사하는 자리 | 응답을 받은 직후, 다른 주소로 넘기는지 보기 전 | 마지막에 한 번만 보면 중간에 거친 주소를 놓친다 |
| 새로 만드는 함수 | 없음. 있는 `SafeUrlValidator.validate`를 다시 부른다 | 같은 기준으로 봐야 한다 |
| 실패했을 때 | 지금 내부 주소를 넣었을 때와 같은 예외를 던진다 | 호출하는 쪽의 처리와 화면 문구를 바꾸지 않아도 된다 |

### 위험 관리

| 위험 | 막는 방법 |
| --- | --- |
| 정상 사이트가 재검사에서 실패 | 기억해 둔 답을 쓰므로 거의 없다. 기억이 끝난 순간에 DNS도 실패하면 그 한 번만 실패한다. 배포 뒤 오류 로그를 본다 |
| Java가 답을 기억하는 시간을 10초 아래로 줄이면 재검사가 접속에 쓴 답을 못 볼 수 있다 | 코드 주석에 적는다. 지금은 이 설정을 바꾸는 코드가 없다 |

## 세부 계획

BE PR 하나다. DB 구조, API 응답, 설정은 바뀌지 않는다.

| 위치 | 변경 내용 |
| --- | --- |
| `domain/linkpreview/UrlMetadataExtractor.kt` `followValidatedRedirects` | `execute` 바로 뒤에 `safeUrlValidator.validate(currentUrl)` 한 줄과 이유 주석. 함수 설명 갱신 |
| `domain/linkpreview/SafeConnectTest.kt` | 아래 "검증 방법" 1의 테스트 |
| `docs/BE-ARCHITECTURE.md` "남은 것" | 위험 후보 문장을 막은 것과 남은 것으로 고침 |
| `docs/OG-THUMBNAIL.md` §5-3 | 받기 규칙에 접속 뒤 재검사를 더함 |
| `CHANGELOG.md` `[Unreleased]` `Security` | 변경 이력 |
| `docs/plans/2026-12-31-preview-address-recheck.md`(신규) | 이 계획의 사본 |

구현 뒤 `plan-verifier`로 대조하고, CI 통과 뒤 병합 승인을 따로 받는다. 배포를 확인하면 워크트리를 정리하고 점검 메모를 갱신한다.

## 영향 범위

- **회원**: 보이는 것이 없다. 링크 미리보기, 글 등록, 그림 사본이 지금과 같다.
- **봇과 관리자 사이트의 피드 추가**: 같은 코드를 지나 함께 보호된다. 동작은 같다.
- **바꾸지 않는 것**: 막는 주소 대역, 10초 한도, 미리보기 횟수 한도, CloudFront WAF 규칙, FE와 infra.

## 검증 방법

1. **새 테스트**: 고치기 전에 실패하는 것을 먼저 본다. 첫 검사는 통과하고 접속 뒤 검사에서 거부되면 `safeConnect`와 `safeConnectImage`가 응답을 돌려주지 않고 `URL_NOT_ALLOWED` 예외를 던진다. 다른 주소로 넘기는 응답이면 넘어간 주소로 접속하지 않는다.
2. **실제 DNS 답이 바뀌는 재현**: 스크래치패드의 스크립트로 고친 클래스를 직접 부른다. 고치기 전에는 임시 서버의 내용을 돌려주고, 고친 뒤에는 거부하는지 본다. 약 30초가 걸리고 JVM 전체 설정을 바꿔야 해서 테스트 묶음에는 넣지 않는다.
3. **BE 전체**: `./gradlew ktlintFormat check integrationTest shadowJar`, `GATE=1 ./scripts/serving-path-experiment/run.sh`.
4. **배포 뒤**: 배포 성공, health `UP`, ERROR 로그를 본다. 사용자에게 링크 미리보기를 한 번 열어 보기를 부탁하고, 로그에 크롤링 실패가 없는지 확인한다.

### 완료 조건

위 1~4를 모두 확인한다. 기존 테스트의 기대값은 바꾸지 않는다.

## 남은 것

- 내부 주소로 읽기 요청이 나가는 것 자체는 막지 않는다. 접속할 때 주소를 검사해야 닫힌다.
- 접속할 때 검사하는 방식은 Java 18부터 있는 기능이 필요하다. Lambda `java17`은 [2027-06-30에 지원이 끝날 예정](https://docs.aws.amazon.com/lambda/latest/dg/lambda-runtimes.html)이라, Java를 올리는 계획을 따로 세울 때 함께 넣을지 묻는다.
