# 서버 상태 주소는 헬스 체크 하나만 열기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #376 · 2026-12-31 대조 · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 계획에 없던 변경(보강): 주석과 문서 동기화 — `application.yml`의 `include` 줄과 `SecurityConfig`의 헬스 체크 줄에 주석, `docs/BE-ARCHITECTURE.md`의 "마지막 검토" 줄
- 바로잡음: "영향 범위"의 "나중에"는 접근 규칙을 더해야 열린다고 적었지만, 규칙을 정하지 않으면 로그인한 회원 모두에게 열린다. 문서와 주석에는 이렇게 적었다

<!-- plan-result:end -->

> 서버 상태를 보는 주소(Spring Boot Actuator) 가운데 헬스 체크(`/actuator/health`)만 로그인 없이 열어 두고, 쓰지 않는 안내 목록(`/actuator`)은 끈다. 화면과 업타임 검사는 그대로다. OWASP 점검 후속(심각도 "하")의 여덟 번째 항목이다.

## Context

Actuator는 서버가 살아 있는지, 설정이 무엇인지 같은 것을 주소로 보여 주는 Spring Boot의 기능이다. 우리는 헬스 체크 하나만 쓴다. 그런데 쓰지 않는 안내 목록이 기본값으로 켜져 있어 서버 쪽 주소가 응답에 실리고, 접근 규칙은 `/actuator/**` 전체를 로그인 없이 열어 둔다. 지금은 다른 기능이 꺼져 있어 새는 것이 거의 없지만, 나중에 설정 한 줄로 기능을 더 켜면 로그인 없이 바로 열린다.

```mermaid
flowchart LR
    subgraph 지금
        A1["/actuator/health"] --> O1[열림]
        A2["/actuator<br/>안내 목록"] --> O2[열림]
        A3["/actuator/그 밖<br/>지금은 꺼져 있음"] --> O3["접근 규칙은 열림"]
    end
    subgraph 고친 뒤
        B1["/actuator/health"] --> P1[열림]
        B2["/actuator<br/>안내 목록 끔"] --> P2["로그인 전 401, 로그인 뒤 404"]
        B3["/actuator/그 밖"] --> P3["로그인 전 401, 로그인 뒤 404"]
    end
```

### 확인한 사실

| 사실 | 확인 방법 |
| --- | --- |
| 운영에서 `/actuator`와 `/actuator/health`는 200, `info`·`env`·`metrics`·`prometheus`는 404다 | 운영에 조회 요청(2026-12-31) |
| 안내 목록에 실리는 서버 쪽 주소로 직접 들어가면 403이다. CloudFront를 거치지 않은 요청은 막혀 있다 | 운영에 조회 요청(2026-12-31) |
| 헬스 체크를 쓰는 곳은 업타임 검사(FE `uptime-check.yml`), 5분마다 도는 워밍 핑(infra `baseline-stack.ts`), 기동 워밍업(`LambdaHandler.kt`), 운영 경로 검사(`scripts/serving-path-experiment`)이고 모두 `/api/actuator/health`만 부른다 | 네 저장소 검색 |
| 안내 목록을 쓰는 곳은 없다 | 네 저장소 검색 |
| 안내 목록은 `management.endpoints.web.discovery.enabled`로 끄며 기본값은 켜짐이다 | 설치본 `spring-boot-actuator-autoconfigure` 4.2.1의 설정 목록 |
| 우리 규칙은 공개 경로를 와일드카드가 아니라 하나씩 적는 것이다 | `docs/BE-ARCHITECTURE.md` §5 |

### 기준

- 국내: KISA 「주요정보통신기반시설 기술적 취약점 분석·평가 방법 상세가이드」(2026) 웹 5번 "정보 누출"은 *"서버 사이드의 구조를 파악할 수 있는 과도한 정보가 노출되는 경우"*를 취약으로 보고, 불필요한 정보를 제공하는 요소를 삭제하라고 한다(708쪽).

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

### 사용자가 정한 것

없음. 사용자가 체감하는 동작이 바뀌지 않아 질문 카드로 묻지 않았다.

### Claude가 정한 것

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 고칠지 | 고친다 | 심각도는 낮지만 설정 두 줄이고 읽기 부담이 없다. 국내 기준과 우리 규칙(§5)에 모두 어긋난다. 기록만 하면 나중에 기능을 더 켤 때 알아차리기 어렵다 |
| 막는 자리 | 안내 목록을 끄는 것과 접근 규칙을 좁히는 것을 둘 다 한다 | 규칙만 좁히면 로그인한 회원에게는 안내 목록이 보인다. 목록만 끄면 나중에 켠 기능이 로그인 없이 열린다 |
| 헬스 체크의 공개 | 그대로 둔다 | 업타임 검사가 로그인 없이 부른다. 응답은 `UP`/`DOWN`뿐이다(`show-details: never`) |
| 문서에 적힌 서버 쪽 주소 | 그대로 둔다 | 공개 문서(`docs/LAMBDA-CONFIG-ROLLBACK.md`)에 이미 있지만 직접 들어가면 403이다. 되돌리기 절차에 필요하다 |

## 세부 계획

BE PR 하나다. DB 구조와 앱이 쓰는 API는 바뀌지 않는다.

| 위치 | 변경 내용 |
| --- | --- |
| `src/main/resources/application.yml` `management.endpoints.web` | `discovery.enabled: false`를 더하고 이유를 주석으로 적는다 |
| `global/config/SecurityConfig.kt` 공개 경로 목록 | `/actuator/**`를 `/actuator/health`로 바꾼다 |
| `global/config/ActuatorExposureTest.kt`(신규) | 실제 `SecurityConfig`와 `application.yml`로 본다. 로그인 없이 헬스 체크는 200, 안내 목록과 그 밖의 주소는 401. 로그인한 회원에게도 안내 목록은 404. `CorsOriginTest`의 방식을 본뜬다 |
| `scripts/serving-path-experiment/requests.json` | 로그인 없이 `/api/actuator`를 부르면 401인지 보는 요청을 더한다. 헬스 체크 요청은 이미 있다 |
| `docs/BE-ARCHITECTURE.md` §5 | 공개 경로를 하나씩 적는 규칙에 Actuator의 예를 더한다. 기능을 더 켤 때 접근 규칙도 함께 정해야 한다고 적는다 |
| `CHANGELOG.md` `[Unreleased]` `Security` | 변경 이력 |
| `docs/plans/2026-12-31-actuator-health-only.md`(신규) | 이 계획의 사본 |

구현 뒤 `plan-verifier`로 대조하고, CI 통과 뒤 병합 승인을 따로 받는다. 배포를 확인하면 워크트리를 정리하고 점검 메모를 갱신한다.

## 영향 범위

- **회원과 관리자 화면**: 바뀌는 것이 없다.
- **헬스 체크**: 주소와 응답이 그대로다. 업타임 검사, 워밍 핑, 기동 워밍업도 그대로 돈다.
- **안내 목록 `/api/actuator`**: 200에서 401(로그인 전) 또는 404(로그인 뒤)로 바뀐다.
- **꺼져 있는 그 밖의 주소**: 로그인 전 응답이 404에서 401로 바뀐다. 없는 주소를 부를 때와 같다.
- **위험**: 헬스 체크까지 막으면 업타임 검사가 이슈를 열고 워밍 핑이 DB 연결을 데우지 못한다. 새 테스트와 운영 경로 검사가 200을 확인하고, 배포 뒤에도 본다.
- **나중에**: Actuator 기능을 더 켜면 접근 규칙도 직접 더해야 열린다. 의도한 것이다.

## 검증 방법

1. **새 테스트**: 고치기 전 코드에서 실패하는 것을 먼저 본다. 고친 뒤 통과하고, 기존 테스트의 기대값은 바꾸지 않는다.
2. **BE 전체**: `./gradlew ktlintFormat check integrationTest shadowJar`, `GATE=1 ./scripts/serving-path-experiment/run.sh`.
3. **배포 뒤 운영 확인**(조회 요청만): `/api/actuator/health`는 200 `UP`, `/api/actuator`는 401이다. ERROR 로그를 보고, 워밍 핑이 배포 뒤에도 성공하는지 로그로 본다.

### 완료 조건

위 1~3을 모두 확인한다.

## 남은 것

없음
