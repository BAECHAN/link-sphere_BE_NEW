# Lambda 런타임을 `java17`에서 `java17.al2023`으로 바꾸기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #391 · 2027-01-02 대조(Phase 1·2의 코드까지, 운영 적용 전) · 이탈 0 · 미구현 0 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 계획에 없던 변경(보강): 문서 동기화 — `docs/DEPLOY.md`의 마지막 검토 날짜

<!-- plan-result:end -->

> `link-sphere-api`의 운영체제를 Amazon Linux 2에서 2023으로 바꾼다. Java 17과 앱 코드는 그대로다.

## Context

AWS가 2027-06-30에 `java17`(Amazon Linux 2) 런타임 지원을 끝낸다. 그날부터 보안 패치가 없고, 2027-08-31부터는 함수를 업데이트할 수 없어 BE 배포가 막힌다. 호출은 계속된다([런타임 표](https://docs.aws.amazon.com/lambda/latest/dg/lambda-runtimes.html), [지원 정책](https://docs.aws.amazon.com/lambda/latest/dg/runtime-support-policy.html)).

2027-01-02에 조회한 상태:

| 함수 | 리전 | 런타임 | 조치 |
|---|---|---|---|
| `link-sphere-api`(시험, 호출하지 않음) | 서울 | `java17` | 바꾼다(알림 메일의 대상) |
| `link-sphere-api`(운영) | 도쿄 | `java17`, arm64, SnapStart | 바꾼다(받은 메일에는 없음) |
| `link-sphere-image-processor` | 서울·도쿄 | `nodejs24.x` | 해당 없음 |

런타임은 infra 코드 한 줄이 두 리전에 함께 정한다. 병합하면 `$LATEST`만 바뀌고, 다음 BE 배포가 새 버전을 발행할 때 `prod`에 적용된다.

```mermaid
flowchart TD
  A["① BE PR: serving-path 검사를 새 OS 이미지로<br/>+ 썸네일 코드 1회 확인"] -->|"통과, 병합"| B["② infra PR: runtime 한 줄"]
  B --> C["서울 시험 함수에 적용"]
  C -->|"거절되면 멈춤, 운영 그대로"| X["원인 확인 후 보고"]
  C -->|"성공"| D["도쿄 $LATEST만 바뀜<br/>prod는 옛 버전 그대로"]
  D --> E["③ BE 배포 수동 실행<br/>새 버전 발행, 스냅샷 생성"]
  E --> F{"공개 전 검사<br/>(연속 호출, 로그인)"}
  F -->|"실패"| Y["승격 안 됨, prod는 옛 버전"]
  F -->|"통과"| G["prod 승격 → ④ 운영 확인, 문서"]
```

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| 새 런타임 | `java17.al2023` (**사용자 결정**, 2027-01-02) | 공식 방법 그대로: [AWS 공지](https://aws.amazon.com/about-aws/whats-new/2026/07/aws-lambda-java-amazon-linux/)가 Java 버전을 올리지 않고 옮기는 길로 안내한다. AWS가 선호하는 길은 Java 21·25다. Lambda 지원 종료는 셋 다 2029-06-30이고, Java 25를 함께 올리면 문제가 났을 때 OS와 Java를 갈라 봐야 해서 기각 |
| 순서 | BE 검사 → infra → BE 배포 (Claude) | 앱이 새 OS에서 뜨는지를 운영 설정을 바꾸기 전에 안다. 반대로 하면 그 사이의 BE 배포가 확인 안 된 런타임으로 나간다 |
| 바꾸는 경로 | infra PR + BE 배포 수동 실행 (Claude) | 저장소의 기존 방식(infra `README.md` "Lambda 설정 바꾸기"). 콘솔에서 바꾸면 드리프트 확인이 모든 infra 배포를 막는다 |
| 썸네일 확인 | 스크래치패드의 1회용 스크립트 (Claude) | `OGThumbnailResizerTest`는 빌드 기계의 JDK에서 돌아 Lambda 이미지를 확인하지 못한다. 상시 검사는 OS를 바꿀 때만 쓸모가 있어 더하지 않는다 |

**위험과 막는 방법**

| 위험 | 막는 방법 |
|---|---|
| SnapStart가 `java17.al2023`을 안 받을 수 있다. [문서](https://docs.aws.amazon.com/lambda/latest/dg/snapstart.html)는 "Java 11 and later"라고만 적는다 | 서울 배포가 먼저 걸러 낸다. 스냅샷 생성은 BE 배포의 "SnapStart 최적화 완료 대기"에서 확인하고, 실패하면 승격되지 않는다 |
| Java 그래픽(ImageIO·AWT)이 OS 라이브러리가 없어 실패할 수 있다 | 1단계에서 새 이미지로 직접 돌린다. 실패하면 infra PR을 열지 않고 보고한다 |
| 새 이미지에 Java 컴파일러가 없으면 가짜 Parameter Store(소스 파일을 바로 실행)가 안 뜬다 | 1단계 CI에서 드러난다. 그러면 그 컨테이너만 JDK 이미지로 바꾼다 |
| `java17.al2023`에는 Log4Shell 방어 패치가 없다([문서](https://docs.aws.amazon.com/lambda/latest/dg/java-customization.html)) | 새로 빌드한 JAR에 `log4j-core` 클래스가 없는지 본다(2026-09 빌드에는 없었다) |
| 콜드 스타트가 느려질 수 있다 | 전후 로그의 `Restore Duration`과 첫 요청 시간을 비교해 보고한다 |

## 세부 계획

워크트리는 레포마다 새로 만든다. 병합은 매번 사용자 확인을 받는다.

### Phase 1 — BE PR

| 위치 | 변경 내용 |
|---|---|
| `scripts/serving-path-experiment/run.sh:23` | `IMAGE`를 `public.ecr.aws/lambda/java:17.al2023`으로 |
| `docs/DEPLOY.md:406` | 함수 생성 명령의 `--runtime`을 `java17.al2023`으로 |
| `docs/plans/2027-01-02-lambda-al2023-runtime.md` (신규) | 이 계획 사본 |

- 지난 측정 기록(`PERFORMANCE.md:19`, `LAMBDA-CONFIG-ROLLBACK.md:32`, `OG-THUMBNAIL.md:251`)은 당시 값이라 고치지 않는다.
- 빌드용 JDK 17과 `build.gradle.kts`는 바꾸지 않는다.

### Phase 2 — infra PR

| 위치 | 변경 내용 |
|---|---|
| `test/guards.test.ts:358` | 기대값 `Runtime: 'java17.al2023'` (먼저 고쳐 실패를 확인) |
| `lib/baseline-stack.ts:178` | `runtime: 'java17.al2023'` |

CI의 "운영과의 차이"에 `Runtime` 외의 변경이나 `requires replacement`가 보이면 멈춘다.

### Phase 3 — 운영 적용

infra Deploy의 `deploy-prod`가 성공한 뒤 실행한다.

```bash
gh workflow run "Deploy to AWS Lambda (SnapStart)" --repo BAECHAN/link-sphere_BE_NEW --ref main
```

### Phase 4 — FE 문서 PR

| 위치 | 변경 내용 |
|---|---|
| `docs/SYSTEM-ARCHITECTURE.md:231` | 런타임 `java17` → `java17.al2023` |

## 영향 범위

- **사용자:** 화면과 API는 그대로다. 새 버전은 검사를 통과한 뒤에만 공개된다.
- **데이터·환경변수:** 안 바뀐다. 환경변수 8개는 이미 infra 코드에 있어 함수 갱신 때 지워지지 않는다. 전후 이름 목록을 비교한다.
- **다른 BE 배포:** Phase 2와 3 사이에 다른 PR이 병합되면 그 배포가 새 런타임을 먼저 적용한다. 같은 검사를 거치므로 막지 않는다.
- **되돌리기:** `prod`를 직전 버전으로 옮긴다. 발행된 버전은 자기 런타임을 유지한다. 명령은 배포 실행 화면 "되돌리기"에 나오고, 로컬 키에 권한이 없어 사용자가 CloudShell에서 실행한다. 이어서 infra 되돌리기 PR을 병합한다.

## 검증 방법

| 단계 | 확인 | 통과 기준 |
|---|---|---|
| 1 | PR의 `serving-path` 체크 | Tomcat과의 차이가 기존 허용 목록과 같음 |
| 1 | 빌드한 클래스로 `OGThumbnailResizer.resize`를 옛 이미지와 새 이미지(arm64)에서 실행. 입력은 JPEG, 불투명 PNG, 투명 PNG, GIF | 네 입력 모두 두 이미지의 형식·크기가 같음 |
| 1 | `unzip -l <JAR>`에서 `log4j/core/**/*.class` 검색 | 0건 |
| 2 | `pnpm type-check && pnpm test && pnpm synth`, CI 차이 요약 | 통과, 바뀌는 속성은 `Runtime` 하나 |
| 2 | 두 리전에서 `aws lambda get-function-configuration` | `$LATEST`가 `java17.al2023`, 환경변수 이름 8개 그대로(도쿄) |
| 3 | 배포 run | 공개 전 검사 통과, 승격 성공 |
| 4 | `aws lambda get-function-configuration --function-name link-sphere-api:prod --region ap-northeast-1` | `java17.al2023`, SnapStart `On` |
| 4 | 운영 사이트 조회, 배포 뒤 ERROR 로그 | 정상 응답, 새 오류 없음 |
| 4 | 다음 새 글의 썸네일 작업 로그 | 사본 생성 성공 |
| 4 | 콜드 스타트 로그 전후 비교 | 수치를 보고(합격선 없음, 표본 수를 함께 적음) |

**완료 조건:** 서울·도쿄의 `$LATEST`와 도쿄 `prod`가 모두 `java17.al2023`이고, 운영에서 썸네일이 한 번 이상 만들어졌다. 바꾸면 안 되는 것은 Java 버전, 메모리, 환경변수, API 응답이다.

## 남은 것

- **Java 25로 올리기:** 이번 범위가 아니다. 정하게 되면 콜드 스타트부터 재고 따로 계획한다.
- **옛 발행 버전:** 이미 발행된 `java17` 버전은 그대로 남는다. AWS 알림은 `$LATEST`만 보므로 지우지 않는다.
