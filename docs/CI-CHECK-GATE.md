# Link-Sphere BE — CI 검사 게이트 정비 (2026-09-03)

> 마지막 검토: 2027-01-03 (5장 표의 PR 검사 커맨드 행과 7.5절의 ktlint 플러그인 버전만 고침). 2027-01-02 (4.3절과 6장의 링크만 고침). 같은 날 앞서 (4.1절과 5장 표의 oasdiff 행만 고침 — 오류 응답도 비교하고, 응답 목록에서 값을 빼는 것을 막음). 2026-12-21 (5장 표의 Gradle 캐시 키 행에 `deploy` 작업은 저장하지 않는다는 것을 더함). 같은 날 앞서 (6장에 배포도 Firebase 키 파일이 필요 없게 됐다는 문장만 더함). 같은 날 앞서 (5장 표의 배포 게이트 커맨드 행에 재검사 건너뛰기를 더하고 "재검사 건너뛰기 판정" 행을 더함). 2026-12-20 (4.3절에 Lambda 대상이 가짜 Parameter Store에서 비밀값을 읽는다는 것만 더함). 2026-12-19 (4.4절 `pr-body`와 5장 표의 해당 행을 더하고, 5장 표의 Gradle 캐시 키 행을 고침). 2026-12-16 (5장 표에 배포 작업 나누기와 DB 마이그레이션 규칙만 더함). 2026-11-10

## 1. 쉬운 설명

공장에 불량품을 걸러내는 검사 벨트가 있다고 하자. 그런데 그 벨트가 조립 라인
끝에 연결돼 있지 않고, 창고 구석에 따로 놓여 있어서 **누가 생각날 때마다
수동으로 상자를 들고 가서 돌려봐야만** 작동했다면? 라인은 평소처럼 잘 돌아가는
것처럼 보이지만, 실제로는 불량품이 걸러지지 않은 채 계속 나가고 있어도 아무도
모른다.

이 레포의 테스트(`./gradlew test`, 22개 파일)가 정확히 그 상태였다. 코드는
있고 로컬에서 돌리면 통과하지만, **PR에도 배포 파이프라인에도 연결돼 있지
않아서** 테스트가 실제로 깨지는 변경이 들어와도 아무도 자동으로 알 수 없었다.
이번 작업은 그 검사 벨트를 실제 조립 라인(PR·배포)에 연결한 것이다.

## 2. 사용한 도구·기술

**기능 자체를 이루는 것**

- **GitHub Actions** — PR 시점 검사(`ci.yml`, 신규)와 배포 시점 검사
  (`deploy.yml` 수정) 양쪽 다 기존에 쓰던 플랫폼 그대로
- **ktlint**(`org.jlleitschuh.gradle.ktlint`) — 기존에 이미 쓰던 스타일 검사,
  변경 없음
- **Gradle `test` task**(JUnit5) — 기존에 이미 있던 22개 테스트 파일, 새로
  작성한 테스트는 없음. "실행되게 만든 것"이 이번 작업의 전부

**만들고 검증하는 과정에서 쓴 도구**

- **`gh` CLI**(`gh run list`, `gh run watch`) — 새 워크플로우가 실제로
  트리거되고 끝까지 성공하는지 실시간으로 확인
- **`git worktree`** — 이 레포는 여러 Claude 세션이 동시에 도는 전제라, 코드를
  건드리는 작업은 항상 격리된 워크트리 안에서 진행(`.claude/CLAUDE.md` 기존
  규칙)
- **로컬 Gradle 시뮬레이션** — `firebase-service-account.json`을 잠시 치운
  채 `./gradlew test --rerun-tasks`를 돌려, CI 환경(그 파일이 원래 없는 환경)
  에서도 테스트가 통과하는지 미리 확인 (7장)

## 3. 왜 만들었나

기존 `deploy.yml`(`push: main` 트리거)의 5번째 스텝은 `ktlintCheck shadowJar`만
실행했다. 테스트는 커맨드에 아예 없었다 — `./gradlew test`가 로컬에서 도는
스크립트나 IDE 실행 버튼으로만 존재하고, CI 어디에도 연결돼 있지 않았다.

거기에 더해 **PR에 대해 도는 워크플로우 자체가 없었다.** `.github/workflows/`
에는 `deploy.yml`(push:main 전용), `history-dispatch.yml`,
`prod-alias-drift-check.yml`, `release.yml`뿐이었다 — 전부 `main`에 코드가
들어간 *이후*에 반응하는 것들이지, 들어가기 *전에* 걸러주는 게 없었다.

즉 테스트가 깨지는 걸 발견하는 유일한 방법이 "누군가 로컬에서 우연히 실행해보는
것"이었다. 이 문제는 FE 레포(`link-sphere_FE_NEW`)의 `docs/CI-CHECK-GATE.md`에서
발견한 것과 같은 구조 — FE는 `pnpm check`(lint+format)가 같은 상태였고, 그쪽에서
실제로 유령 오류 2,370건이 몇 달째 안 걸리고 쌓였다. BE는 아직 그 정도로 곪지는
않았지만(테스트 22개 전부 통과 상태) 구조적으로 똑같은 구멍이었다.

## 4. 구조 — PR 게이트 신설 + 배포 게이트 보강

```
[변경 전]
PR                     →  (검사 없음, 바로 머지 가능)
push to main            →  ktlintCheck → shadowJar → 배포
                            (test 미실행)

[변경 후]
PR                     →  ci.yml: ktlintCheck → test   ← 신규
push to main            →  ktlintCheck → test → shadowJar → 배포
                                          ↑ 추가
```

새 `ci.yml`은 기존 `deploy.yml`의 체크아웃·JDK 17 셋업·Gradle 캐시 스텝을
그대로 재사용했다(선례 그대로 — 새 방식을 발명하지 않음). 차이는 딱 하나,
빌드·배포 스텝 없이 `ktlintCheck test`에서 끝난다는 것.

`deploy.yml`은 기존 5번째 스텝(`ktlintCheck shadowJar`)에 `test`만 끼워
넣었다 — 별도 스텝을 추가하지 않고 같은 스텝 안에 넣은 이유는, 어차피 같은
Gradle 프로세스 안에서 컴파일 캐시를 공유하는 게 더 빠르고, 기존 스텝 이름
("Ktlint check & Build Shadow JAR")이 이미 "빌드 전 검사"라는 의도를 담고
있어서 자연스럽게 확장했다.

### 4.1 API 호환성 게이트 `api-compat` (2026-10-30 추가)

FE를 깨는 API 변경(응답 필드 삭제·타입 변경·필수 요청 필드 추가 등)을 병합 전에 잡는다. 그 전까지는 FE
`openapi-drift-check.yml`(매일 cron)이 운영에 배포된 **뒤에** 이슈로 알려 줬다. 계획과 대안 비교는
`docs/plans/2026-10-29-api-contract-checks.md`.

```mermaid
flowchart TD
  pr["PR 열림·푸시·라벨 변경"] --> gen["./gradlew openApiSpec<br/>OpenApiSpecExportTest가 앱을 띄워<br/>build/openapi/openapi.json 생성"]
  gen --> norm["운영 /api/v3/api-docs curl<br/>양쪽 jq -S 'del(.servers)'"]
  norm --> sum["oasdiff changelog → Job Summary (정보용)"]
  sum --> brk{"oasdiff breaking --fail-on ERR"}
  brk -- "0: 깨지는 변경 없음" --> ok["✅"]
  brk -- "1 + breaking-api 라벨" --> warn["경고 남기고 ✅"]
  brk -- "1, 라벨 없음" --> fail["❌"]
  brk -- "그 밖(102 = 스펙 못 읽음)" --> fail
```

- **스펙 생성**: `OpenApiSpecExportTest`(`@Tag("openapi")`)가 `@SpringBootTest`로 앱 전체를 띄우고 MockMvc로
  `/v3/api-docs`를 받아 파일로 쓴다. CI에는 `application-secret.yml`이 없어 `@ActiveProfiles("openapi-spec")`가
  yml의 `secret` 프로필을 대신하고, 기본값 없는 `gemini.*`·`supabase.*`는 더미 값으로 채운다. DB는 통합 테스트의
  pgvector 컨테이너(`PostgresTestContainers`)를 쓴다. `test`·`integrationTest`에서는 이 태그를 빼고
  `./gradlew openApiSpec`에서만 돈다.
- **비교 기준은 운영 스펙**이다. main 병합이 곧 배포라, 배포가 DB 승인을 기다리거나 실패한 때가 아니면
  운영이 main과 같다. 정규화(`servers` 삭제·키 정렬)는 FE
  `scripts/lib/openapi-spec.js`와 같다.
- **`breaking-api` 라벨**은 검사를 건너뛰지 않는다. 깨지는 변경 보고는 그대로 남기고, 종료 코드 1(깨지는 변경
  있음)만 통과시킨다. 102처럼 스펙을 못 읽은 경우는 라벨이 있어도 실패한다. 의도한 깨지는 변경이면 라벨을 붙이고
  FE 동기화 PR을 함께 준비한다.
- **`ci.yml`과 워크플로를 나눈 이유**: 라벨을 붙이고 뗄 때 다시 돌려면 `labeled`·`unlabeled` 이벤트가 필요한데,
  `ci.yml`에 넣으면 라벨마다 ktlint·테스트 전체가 다시 돈다. 필수 잡 `check`에 `if:`로 이 검사만 건너뛰게 하면
  GitHub이 건너뛴 잡을 성공으로 보고해 라벨 하나로 빨간 `check`가 초록이 될 수 있다.
- **oasdiff는 액션이 아니라 이미지 digest로 고정**한다. 공식 액션(`oasdiff/oasdiff-action`)도 `review: false`로
  외부 업로드를 끄면 쓸 수 있지만, 이미지 digest는 바뀌지 않고 로컬에서 같은 `docker run` 명령으로 재현된다. 대신
  Dependabot이 올리지 않아 갱신은 `docs/DEPLOY.md` "액션 버전 관리"의 수동 절차를 따른다.
- **로컬 재현**: `./gradlew openApiSpec` 뒤 아래를 실행한다(파일은 `build/openapi/`에 둔다).

  ```bash
  curl -fsS https://linksphere.click/api/v3/api-docs | jq -S 'del(.servers)' > build/openapi/prod.json
  jq -S 'del(.servers)' build/openapi/openapi.json > build/openapi/pr.json
  docker run --rm -v "$PWD/build/openapi:/specs:ro" \
    -v "$PWD/.github/oasdiff-levels.txt:/oasdiff-levels.txt:ro" \
    tufin/oasdiff:v1.35.0@sha256:82b1840a77335562bb11ce95f77ad31745a0c6f3a770929333ed1c5ef466e400 \
    breaking /specs/prod.json /specs/pr.json --fail-on ERR --severity-levels /oasdiff-levels.txt \
    --format githubactions
  ```

- **응답 목록의 값**(2027-01-02): 오류 code, 알림 종류, 숨긴 이유처럼 값이 정해진 응답은 값을 더해도, 빼도 실패한다. 더하는 것은
  oasdiff가 처음부터 막고, 빼는 것은 `.github/oasdiff-levels.txt`가 막는다
  ([설정 방법](https://github.com/oasdiff/oasdiff/blob/main/docs/BREAKING-CHANGES.md)). 직접 측정(v1.35.0, 스펙 사본을 `jq`로 고쳐 비교):

  | 변경                         | 설정 없이 | 설정을 넣고 |
  | ---------------------------- | --------- | ----------- |
  | 오류 code 하나를 뺌          | exit 0    | exit 1      |
  | 알림 종류 하나를 뺌          | exit 0    | exit 1      |
  | 오류 code 하나를 더함        | exit 1    | exit 1      |
  | 알림 종류 하나를 더함        | 재지 않음 | exit 1      |

- **오류 code를 더하거나 뺄 때**: 오류 응답은 모든 API에 실려, code 하나만 바꿔도 API 수만큼 같은 줄이 나온다(91개 API면 91줄).
  `breaking-api` 라벨은 그 PR의 깨지는 변경을 모두 통과시키므로, 붙이기 전에 위 로컬 명령의 출력에서
  `::error`로 시작하는 줄 가운데 `schemas/ErrorCode`가 없는 줄이 있는지 먼저 본다. 있으면 다른 변경도 섞인 것이다.

- **보지 못하는 것**: 어느 API가 어느 오류 code를 내는지는 스펙에 없다. 오류 응답은 모든 API에 같은 모양(`default`)으로 실린다. 경로 변수 이름만 바뀌는 변경
  (`{id}` → `{postId}`)은 요청 URL이 그대로라 기본 설정에서 깨지는 변경으로 보지 않는다 — 직접 측정(2026-10-30, v1.35.0):
  운영 스펙의 `/post/{id}`를 `/post/{postId}`로 바꾼 사본은 기본 설정에서 `No breaking changes to report` exit 0,
  `--include-path-params`를 주면 `api-path-removed-without-deprecation` 3건으로 exit 1이었다.
- **통과시키는 요청 변경**: 요청 제약은 조이는 쪽만 막는다. 직접 측정(2026-11-07, v1.35.0, `breaking --fail-on ERR`): FE에
  커밋된 스펙 사본을 `jq`로 고쳐 원본과 비교했다. 표본은 폴더 `name`, 가입 `password`, 댓글 `images`·`content`다.

  | 변경                                                                      | 결과               |
  | ------------------------------------------------------------------------- | ------------------ |
  | `maxLength`·`maxItems` 내림, `minLength` 올림, 필수 필드 추가·개명        | ERR, exit 1        |
  | `pattern` 변경, 선택 필드 삭제                                            | WARN, exit 0       |
  | `maxLength`·`maxItems` 올림·제거, `minLength` 내림·제거, `pattern` 제거   | 보고 없음, exit 0  |
  | `x-max-bytes` 올림·내림·제거                                              | 보고 없음, exit 0  |

  통과한 변경은 운영 배포 뒤 FE `openapi-drift-check.yml`(매일, 스펙 전체 비교)이 이슈로 알리고, FE가 스펙을 갱신하면
  계약 테스트가 실패한다. 그 사이에는 `pattern`을 바꾸거나 `x-max-bytes`를 내린 경우 FE 폼을 통과한 입력을 BE가 거부할 수
  있다. 의도한 변경이면 FE 동기화 PR을 함께 준비한다.

### 4.2 커버리지 보고 (2026-10-31 추가, 정보용)

PR이 바꾼 Kotlin 파일 중 테스트가 실행하지 않는 줄을 PR에서 보이게 한다. 머지를 막지 않는다 — 목표치(violationRules)도
없다. FE `ci.yml`의 `mutation` 잡(바뀐 로직 파일만, Step Summary와 PR 댓글 하나)과 같은 모양이다. BE는 뮤테이션을 쓰지
않는다 — Kotlin용 PIT는 상용 플러그인이 필요하다(claude-base `DECISIONS.md` 2026-10-13).

```mermaid
flowchart TD
  t["check 잡: ktlintCheck test integrationTest shadowJar<br/>(jacoco 에이전트가 실행 데이터를 남김)"] -->|"통과 + pull_request"| tg["scripts/coverage-report.py --targets base SHA<br/>바뀐 src/main/kotlin/**/*.kt"]
  tg -->|"대상 있음"| rep["./gradlew coverageReport<br/>test.exec + integrationTest.exec → XML·HTML"]
  tg -->|"대상 없음"| md
  rep --> md["--report: 파일별 line·branch %<br/>바꾼 줄 중 안 닿음·갈래 일부만 지남"]
  md --> out["Step Summary + PR 댓글 1개(표식 주석으로 갱신)"]
```

- **왜 두나**: 2026-10-31 1회 측정(claude-base `docs/METRICS.md` "커버리지 1회 측정")에서 북마크 목록 조회
  `BookmarkRepositoryImpl.findBookmarkedPosts`(90줄)를 단위·통합 어느 테스트도 실행하지 않는 것을 찾았다. 서비스 단위
  테스트는 저장소를 목으로 바꿔서 이런 공백이 테스트 개수로는 보이지 않는다.
- **무엇을 보나**: 파일 전체 비율보다 **이 PR이 바꾼 줄 중 안 닿은 줄**이 본론이다. 비율은 목표가 아니다(claude-base
  `CLAUDE.md` `## 테스트`).
- **실패해도 통과**: 스텝이 `continue-on-error`라 리포트 생성·댓글이 실패해도 `check`는 초록이다. 테스트가 실패하면 이
  스텝은 돌지 않는다(실행 데이터가 모자라 비율이 틀린다). Dependabot PR은 토큰이 읽기 전용이라 댓글은 실패하고 Step
  Summary만 남는다.
- **배포에도 에이전트가 붙는다**: `jacoco` 플러그인은 `test`·`integrationTest` 태스크 자체에 붙어 `deploy.yml`의
  테스트도 실행 데이터를 남긴다. 1회 측정 기준 `test` 27~28초 → 30초, `integrationTest` 16~18초 → 19초(로컬 Java 21,
  CI는 Corretto 17). 리포트는 `coverageReport`를 부를 때만 만든다.
- **로컬 재현**: `./gradlew test integrationTest coverageReport` → `build/reports/jacoco/coverageReport/html/index.html`.
  PR과 같은 마크다운은 `python3 scripts/coverage-report.py --targets origin/main > /tmp/t.txt` 뒤
  `python3 scripts/coverage-report.py --report build/reports/jacoco/coverageReport/coverageReport.xml /tmp/t.txt origin/main`.

### 4.3 서빙 경로 비교 검사 `serving-path` (2026-11-10 추가)

Lambda가 요청을 처리하는 경로(`LambdaHandler`)가 표준 Tomcat과 다르게 읽는 곳이 새로 생기면 병합 전에 잡는다. 공백을
`+`로 보낸 검색이 한 단어로 처리된 버그(#177)는 이런 비교가 없어 3개월 넘게 남았다. 하네스는 운영 요청 경로 비교
실험(#180)에서 만든 `scripts/serving-path-experiment/`를 그대로 쓰고, 계획은 `docs/plans/2026-11-10-serving-path-switch.md`다.

```mermaid
flowchart TD
  pr["모든 PR<br/>(경로 필터 없음, 필수 체크)"] --> build["run.sh GATE=1<br/>HEAD를 한 번 빌드"]
  build --> up["같은 빌드를 두 컨테이너로<br/>Tomcat(LinkSphereBeApplicationKt) · Lambda RIE(LambdaHandler)<br/>임시 Postgres, 더미 환경변수, 가짜 Parameter Store"]
  up --> send["requests.json 요청을 같은 순서로 보냄<br/>DB 중단·DB 없이 기동 단계 포함"]
  send --> judge{"compare.py report --gate"}
  judge -- "기대값 실패 0 · 차이가 허용 목록과 같음" --> ok["✅"]
  judge -- "목록에 없는 차이 · 사라진 차이 · 미실행" --> fail["❌ 지금 차이를 JSON으로 출력"]
```

- **무엇을 비교하나**: 요청마다 상태·헤더·쿠키·본문을 Tomcat 응답과 맞춘다. 시각·토큰·`Expires` 같은 값은 정규화한다
  (`compare.py` `canonical`). Lambda 전용 요청(내부 작업·워밍 핑 등)은 Tomcat이 받지 않아 기대값과 로그 확인만 본다.
- **허용 목록**: `accepted-differences.json`에 요청 id별로 이유와 차이 문자열을 글자 그대로 적는다. 목록에 있는데 차이가
  사라져도 실패다 — 동작을 일부러 바꾼 PR이 목록을 같이 고치게 해서 리뷰에 드러나게 한다. 실패하면 지금 차이가 JSON으로
  찍히므로 그대로 옮겨 적으면 된다. Lambda 전용 요청 id를 적으면 Tomcat 비교를 안 하므로 그 자체로 실패한다.
- **잡지 못하는 것**: Tomcat도 같은 HEAD로 빌드하므로 양쪽에 똑같이 생긴 변화는 차이로 나오지 않는다. 기대값이 없는
  Lambda 전용 요청(`l-ext-hook`·`d-ping`)은 실행됐는지만 본다. 허용 목록에 있는 요청의 본문은 첫 차이 앞뒤(`snippet`)와
  JSON 경로만 비교하므로, Tomcat 본문이 HTML·빈 본문인 항목은 그 창 밖의 변화를 놓친다. CI는 1회만 돈다.
- **필수 체크다(2026-11-10 사용자 결정)**: 규칙셋 `Main Branch Protect`의 필수 체크에 잡 이름 `serving-path`를 걸어, 실패하면 병합이
  막힌다. 경로 필터가 있는 검사를 필수로 걸면 해당 없는 PR이 "Expected"로 멈추므로(`api-compat.yml` 머리말 주석) `ci.yml`처럼
  모든 PR에서 돈다. 한 번에 약 2분 40초다(#191 CI, 직접 측정). 처음(#191)에는 서빙 경로 파일이 바뀐 PR에서만 도는 비필수 검사였다.
- **비밀값(2026-12-20)**: Lambda 대상은 운영처럼 비밀값 4개를 환경변수로 받지 않고, 시작할 때 가짜 Parameter Store
  (`scripts/serving-path-experiment/FakeParameterStore.java`, Lambda 런타임 이미지의 `java`로 바로 실행)에서 실제 AWS SDK로 읽는다. Tomcat
  대상은 `LambdaHandler`를 거치지 않아 환경변수로 받는다. 가짜 보관함에서 값 하나를 빼거나 주소(`AWS_ENDPOINT_URL_SSM`)를 주지 않으면
  Lambda 대상이 뜨지 못해 검사가 실패하는 것을 확인했다(직접 실행). 실제 AWS 주소는 다른 외부 주소처럼 컨테이너 안에서 `127.0.0.1`로
  돌려 두었다. 앱 역할의 권한과 운영 값이 맞는지는 이 검사로 알 수 없고 배포의 호출 검증이 본다(`docs/SECRETS-AND-CONFIG.md` §5).
- **로컬 재현**: Docker가 필요하다. `GATE=1 ./scripts/serving-path-experiment/run.sh`(커밋한 HEAD를 잰다).

### 4.4 계획에 없던 변경 검사 `pr-body` (2026-12-19 추가)

계획을 승인받은 작업에 승인받지 않은 변경이 섞인 채 병합되는 것을 막는다. FE가 2026-12-15(FE #729)에 먼저 넣었고, 그 뒤 계획 PR
38개 중 5개에서 "승인 없음" 행 7개를 병합 전에 잡았으며 잘못 막은 것은 없었다([FE #727](https://github.com/BAECHAN/link-sphere_FE_NEW/issues/727), 직접 측정).
계획은 `docs/plans/2026-12-19-be-unplanned-change-check.md`다.

```mermaid
flowchart TD
  ev["PR 열기 · 본문 수정 · push"] --> bot{"dependabot PR?"}
  bot -->|"예"| skip["건너뜀(통과로 보임)"]
  bot -->|"아니오"| has{"'계획 대비 구현' 절이 있나"}
  has -->|"없음"| ok["✅"]
  has -->|"있음"| row{"모든 행에 판정이 있고<br/>승인 없음이 없나"}
  row -->|"예"| ok
  row -->|"아니오"| fail["❌ 고칠 행을 체크 화면에 표시"]
  fail -->|"본문을 고침"| ev
```

- **무엇을 보나**: `## 계획 대비 구현` 절의 `계획에 없던 변경 | 판정 | 이유·승인` 표. 판정 칸은 필수·보강·승인됨·승인 없음 중 하나만
  쓴다. 필수는 이유가, 승인됨은 셋째 칸에 `대화 MM-DD HH:MM`(날짜는 생략 가능)이 있어야 한다. 계획에 없던 변경이 없으면
  `계획에 없던 변경: 없음` 한 줄을 적는다. 표도 이 줄도 없으면 실패한다. 판정의 뜻은 FE `docs/PR-BODY-CHECK.md` §5.3이 정본이다.
- **잡지 못하는 것**: 판정과 시각이 사실인지, 표에 빠진 변경이 있는지, 계획을 거쳤는데 절을 쓰지 않은 PR. 대조 에이전트와 병합을
  승인하는 사람이 본다.
- **FE와 다른 점**: FE는 필수 절 네 개(요약·영향 범위 등)도 본다. 여기는 템플릿이 달라 표만 본다(2026-12-19 사용자 결정). FE 규칙을
  최근 BE PR 40개에 돌려 보니 필수 절 때문에 37개가 실패했다(직접 측정).
- **규칙은 FE에서 복사했다**: `scripts/lib/unplanned-changes.mjs`가 FE `scripts/lib/pr-body.js`의 같은 함수다. 고칠 때는 두 저장소를 함께
  고친다. 어긋나도 알려 주는 검사는 없다.
- **필수 체크다(2026-12-19 사용자 결정)**: 잡 이름 `pr-body`를 규칙셋에 건다. 본문만 고쳐도 다시 돌고, 이때 `ci.yml`은 돌지 않는다.
- **로컬 재현**: `node scripts/check-pr-body.mjs <본문 파일>`. 규칙 테스트는 `node --test scripts/lib/unplanned-changes.test.mjs`.

## 5. 운영 파라미터

| 파라미터 | 값 | 실제 위치 |
| --- | --- | --- |
| PR CI 트리거 | `pull_request`(base 브랜치 필터 없음 — 스택 PR도 트리거, 2026-10-13) | `.github/workflows/ci.yml` |
| 동시 실행 제어 | 같은 브랜치 새 커밋 push 시 이전 실행 자동 취소 | `ci.yml`의 `concurrency: group: ci-${{ github.ref }}, cancel-in-progress: true` |
| 체크아웃 깊이 | `fetch-depth: 0`(전체 히스토리) — 아래 "docs/plans 불변성 확인" 스텝이 `origin/${{ github.base_ref }}`와의 merge-base를 찾아 그 판과 비교해야 해서 얕은 클론(기본값 1)으로는 base 커밋을 못 찾는다 | `ci.yml`의 "Checkout source" 스텝 |
| docs/plans 불변성 확인 | `docs/plans/*.md` 기존 파일에서 H1 아래 `구현 결과` 블록(`plan-result:start`~`end`)과 빈 줄을 뺀 원문이 merge-base 판과 달라졌으면 실패 — 블록은 병합 뒤에도 수정 가능(2026-11-03, `docs/plans/2026-11-03-plan-result-block.md`). PR이 아니라 `base_ref`가 없으면 건너뜀 | `ci.yml`의 "docs/plans 불변성 확인" 스텝 |
| DB 마이그레이션 규칙 | 병합된 번호 파일의 수정·삭제, 이미 있는 번호, 옛 `sql/` 폴더의 새 파일이 있으면 실패. `migration-not-applied` 라벨은 수정·삭제만 통과시킨다(운영에 실행된 적이 없는 파일을 고칠 때, `docs/DEPLOY.md` 16장). 라벨은 실행할 때 API로 읽어, 붙인 뒤 `check`만 다시 돌리면 된다 | `ci.yml`의 "DB 마이그레이션 규칙 확인" 스텝, `scripts/check-migrations.sh` |
| 배포 작업 순서 | `test` → `migrate`(실행할 SQL이 있을 때만, `production-db` 환경의 승인) → `deploy`. 동시성 그룹 `deploy`로 한 번에 하나만 돌고, 도는 배포는 끊지 않는다 | `deploy.yml` |
| JDK 버전 | 17 (Corretto) | `ci.yml`·`deploy.yml` 공통, `deploy.yml`이 원본 |
| Gradle 캐시 키 | 검사·배포용 `gradle-check-${{ hashFiles('**/*.gradle.kts', 'gradle/wrapper/gradle-wrapper.properties') }}`, 나머지 `gradle-${{ hashFiles('**/*.gradle.kts', 'gradle/wrapper/gradle-wrapper.properties') }}`(앞에 `${{ runner.os }}-`가 붙는다). 캐시는 이름마다 먼저 저장한 쪽의 내용으로 굳고 고칠 수 없다([GitHub Docs](https://docs.github.com/en/actions/reference/workflows-and-actions/dependency-caching)). 하나를 같이 쓸 때는 ktlint를 돌리지 않는 API 문서 배포가 먼저 저장해, 검사와 배포가 ktlint를 매번 Maven Central에서 받다가 53번 중 4번 실패했다(2026-12-16~19). 새 이름의 캐시가 없으면 나머지 쪽 캐시를 꺼내 모자란 것만 받는다(`docs/plans/2026-12-19-gradle-cache-split.md`). `deploy` 작업은 캐시를 꺼내기만 하고 저장하지 않는다(`actions/cache/restore`). 재검사를 건너뛴 배포에서 JAR만 만드는 이 작업이 먼저 저장해 ktlint가 다시 빠졌고, 같은 날 검사와 배포가 한 번씩 실패했다(2026-12-21) | 검사·배포용은 `ci.yml`·`deploy.yml`(`test`·`deploy` 작업), 나머지는 `api-compat.yml`·`api-docs-pages.yml`·`serving-path.yml` |
| 배포 게이트 커맨드 | `./gradlew ktlintCheck test integrationTest shadowJar --no-daemon`(`test` 작업) — PR 검사 커맨드와 같다. `integrationTest`는 2026-10-31에 더했다: 룰셋 `strict_required_status_checks_policy`가 `false`라 뒤처진 브랜치의 CI 결과로도 병합되는데, 최근 병합 PR 30개 중 2개(#117, #119 — #119는 `build.gradle.kts` 의존성 변경)가 그렇게 병합돼 통합 테스트 없이 배포됐다. 이를 막는 merge queue는 조직 소유 저장소 전용이라([GitHub Docs](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/configuring-pull-request-merges/managing-a-merge-queue)) 이 개인 저장소에서는 쓸 수 없다. 늘어나는 시간은 PR CI 5회 실측 24.7~40.8초다. 2026-12-21부터는 PR CI가 병합된 main과 똑같은 코드를 검사해 통과했으면 건너뛴다 — 이 재검사가 막으려는 경우(PR 검사 뒤에 main이 바뀜)가 아니기 때문이다(`docs/DEPLOY.md` "배포 전 재검사 건너뛰기") | `deploy.yml` "Ktlint check, test, integration test & Build Shadow JAR" 스텝 |
| PR 검사 커맨드 | `./gradlew ktlintCheck test integrationTest shadowJar --no-daemon`. `shadowJar`는 배포할 fat JAR가 만들어지는지만 본다(2026-10-30 추가 — Gradle 9 wrapper PR #120은 테스트가 통과해 초록이었지만 Shadow 8.1.1이 Gradle 9에서 JAR를 못 만들어, 병합했다면 배포가 빌드 단계에서 멈췄다). 같은 날 `shadowJar` 뒤에 자동으로 도는 `verifyShadowJar`를 더해 JAR 안의 중복 항목·병합 파일·`Multi-Release` 속성도 본다(그 뒤 늘어난 확인 항목은 `docs/DEPLOY.md` "배포 흐름" 표 5번. 배포도 같은 검사를 거친다, `docs/DEPLOY.md` "Shadow JAR에서 spring.factories를 append하는 이유"). 앱이 실제로 뜨는지는 `deploy.yml`의 새 버전 5회 호출 검증이 맡는다 | `ci.yml` "Ktlint check, test, integration test & Build Shadow JAR" 스텝 |
| 재검사 건너뛰기 판정 | PR CI `check` 작업 맨 끝의 "검사한 코드 기록"이 커밋된 파일 목록의 지문을 `verified-<지문>` 아티팩트(7일 보관)로 남기고, `deploy.yml` `test` 작업의 "이미 검사한 코드인지 확인"이 push일 때 같은 이름을 조회한다. 이 저장소의 실행이 올린, 만료되지 않은 기록만 믿는다. 확인에 실패하면 전부 검사한다. 판정과 두 워크플로의 모양은 `node --test scripts/lib/verified-code.test.mjs`(PR CI "재검사 건너뛰기 판정 테스트" 스텝)가 고정한다 | `scripts/verified-code.mjs`, `scripts/lib/verified-code.mjs` |
| CI에 필요한 시크릿 | 없음 (`firebase-service-account.json` 없이도 테스트 통과 확인) | 7장 |
| 커버리지 도구 | JaCoCo `0.8.16`(Gradle 내장 `jacoco` 플러그인), 리포트 태스크 `coverageReport`(단위·통합 실행 데이터 합침, XML·HTML) | `build.gradle.kts`의 `jacoco { toolVersion }`·`coverageReport` |
| 커버리지 보고 대상 | 이 PR이 바꾼 `src/main/kotlin/**/*.kt`(삭제 제외), 기준은 `github.event.pull_request.base.sha` | `scripts/coverage-report.py`의 `SOURCE_ROOT`·`list_targets` |
| 커버리지 보고 길이 상한 | 60,000자 — 넘으면 파일별 목록을 빼고 표만 남긴다(PR 댓글 한도 65,536자) | `scripts/coverage-report.py`의 `MAX_REPORT_LENGTH` |
| API 호환성 게이트 트리거 | `pull_request` types `opened`·`synchronize`·`reopened`·`labeled`·`unlabeled`(필터 없음), 동시성 그룹 `api-compat-${{ github.ref }}`(ci.yml과 이름이 같으면 서로 취소한다) | `.github/workflows/api-compat.yml` |
| 비교 기준 스펙 | `https://linksphere.click/api/v3/api-docs`(운영, curl 재시도 3회, 받지 못하면 실패) | `api-compat.yml`의 `PROD_SPEC_URL` |
| oasdiff 버전 | `tufin/oasdiff:v1.35.0` 멀티 아키텍처 인덱스 digest 고정, `breaking --fail-on ERR --severity-levels` | `api-compat.yml`의 `OASDIFF_IMAGE`, `.github/oasdiff-levels.txt` |
| 깨지는 변경 승인 라벨 | `breaking-api` — 종료 코드 1만 통과, 경고 주석을 남김 | `api-compat.yml` "깨지는 변경 검사" 스텝 |
| 서빙 경로 비교 트리거 | `pull_request`(경로 필터 없음 — 필수 체크라서), `workflow_dispatch`, 동시성 그룹 `serving-path-${{ github.ref }}`, 제한 30분, 잡 이름 `serving-path`(규칙셋이 이 이름을 가리킨다) | `.github/workflows/serving-path.yml` |
| 서빙 경로 비교 판정 | 기대값 실패 0건, Tomcat과의 차이가 허용 목록과 글자까지 같음 | `compare.py`의 `gate_failures`, `accepted-differences.json` |
| 계획에 없던 변경 검사 트리거 | `pull_request` types `opened`·`edited`·`synchronize`·`reopened`(필터 없음, dependabot PR은 건너뜀), 동시성 그룹 `pr-body-<PR 번호>`, 제한 5분, 잡 이름 `pr-body`(규칙셋이 이 이름을 가리킨다) | `.github/workflows/pr-body.yml` |
| 스펙 생성 태스크 | `./gradlew openApiSpec` → `build/openapi/openapi.json`, 경로 하한 30개(2026-10 기준 37개) | `build.gradle.kts`의 `openApiSpec`, `OpenApiSpecExportTest.kt` |
| main 브랜치 규칙셋 | `Main Branch Protect`(2026-10-13): 브랜치 삭제 금지·강제 push 금지, 우회 없음(관리자에게도 적용). 만든 뒤 임시 브랜치를 대상에 잠깐 넣어 강제 push(`Cannot force-push to this branch`)와 삭제(`Cannot delete this branch`)가 거절되는 것을 확인했다. 2026-10-14부터 필수 상태 검사 `check`(출처를 GitHub Actions로 고정, 최신 main 기준 재실행 요구는 끔)를 건다 — `check`가 초록이어야 PR이 머지되고, 관리자 예외가 없어 `main` 직접 push(릴리즈 커밋 포함)도 `GH013`으로 거절된다. 2026-10-30부터 필수 체크에 `api-compat`(§4.1)를 더했다 — 같은 규칙의 `required_status_checks` 배열에 `{"context": "api-compat", "integration_id": 15368}`을 넣어 `PUT`했다. 2026-11-10부터 `serving-path`(§4.3)도, 2026-12-19부터 `pr-body`(§4.4)도 같은 방식으로 더했다. 체크 하나만 되돌리려면 이 규칙셋을 `PUT`해 배열에서 그 이름만 빼고, 모두 풀려면 `required_status_checks` 규칙을 뺀다 | GitHub 설정(코드 아님, 규칙셋 id 25000908) — 적용 규칙: `gh api repos/BAECHAN/link-sphere_BE_NEW/rules/branches/main`, 대상·우회 목록: `gh api repos/BAECHAN/link-sphere_BE_NEW/rulesets/25000908` |

## 6. 검증 결과

로컬에서 먼저 `firebase-service-account.json`을 치운 채 실행 — CI가 그 파일
없이 시작한다는 걸 재현:

```
$ mv src/main/resources/firebase-service-account.json /tmp/
$ ./gradlew test --rerun-tasks --console=plain
...
BUILD SUCCESSFUL in 8s
5 actionable tasks: 5 executed
```

→ CI에 `FIREBASE_SERVICE_ACCOUNT_JSON` 시크릿을 새로 주입할 필요가 없다는 걸
사전에 확인했다(`deploy.yml`의 배포 스텝은 그 파일이 필요하지만, PR CI는
빌드·배포를 안 하므로 무관). 2026-12-21부터는 배포에도 이 파일이 필요 없다(`docs/SECRETS-AND-CONFIG.md` §7).

커밋 후 실제로 `main`에 push해 `deploy.yml`이 새 게이트를 포함해 끝까지
도는 것도 확인했다(`gh run watch 33758140104`):

```
✓ deploy in 3m16s
  ✓ Ktlint check, test & Build Shadow JAR
  ✓ Verify Shadow JAR
  ...
  ✓ Verify new version with repeated invokes
  ✓ Promote prod alias

- Published version: 77 — 연속 호출 검증 후 통과하면 자동 승격됩니다
- prod alias를 버전 77 으로 승격했습니다
```

기존 5회 연속 호출 검증(`docs/DEPLOY.md`)까지 포함해 전 구간 정상 통과.

## 7. 시행착오

### 7.1 `git commit -m ... -- <paths>` 순서 실수

`git commit -- <경로...> -m "..."`처럼 `--` 뒤에 `-m`과 커밋 메시지를 두면
git이 그 전부를 pathspec으로 해석해 `pathspec '.github/workflows/ci.yml' did
not match any file(s)`류의 에러가 난다. `-m "메시지"`가 항상 `--` **앞**에
와야 한다.

### 7.2 `git commit -- <경로>`는 untracked 신규 파일을 못 잡는다

순서를 고쳐도 신규 파일(`ci.yml`)은 여전히 안 잡혔다 — `git commit`에 파일을
지정하는 방식은 **이미 추적 중인 파일의 변경**만 대상으로 하고, untracked
파일은 자동으로 add해주지 않는다. 이 레포의 "커밋 전 `git add`로 미리
스테이징하지 않는다" 규칙은 여러 세션이 같은 인덱스를 공유하는 걸 막기 위한
것이지, 신규 파일을 못 올린다는 뜻은 아니다 — 격리된 워크트리 안에서는
`git add <신규 파일 경로>`가 안전하다. 신규 파일만 `add`하고 나머지는
`commit -- <경로...>`로 지정하는 방식으로 해결했다.

### 7.3 여러 레포를 오갈 때 `EnterWorktree`가 엉뚱한 레포에 워크트리를 만듦

이 작업 직전에 FE 레포 경로에서 `cd`로 이동해 조사하던 상태였는데, 그 다음 BE
워크트리를 만들려고 `EnterWorktree`를 호출하자 **BE가 아니라 FE 레포 안에**
워크트리가 생겼다. `EnterWorktree`가 대상 레포를 셸의 현재 작업 디렉터리
기준으로 판단하기 때문에, 직전 `cd` 잔재가 그대로 반영된 것이었다. 여러 레포를
오가는 세션에서는 `EnterWorktree` 호출 **직전**에 반드시 `cd <대상 레포 경로>
&& pwd`로 위치를 명시적으로 확인해야 한다.

### 7.4 확인 없이 `main`에 직접 push (프로세스 위반)

BE 커밋을 만든 뒤, `.claude/CLAUDE.md`에 이미 있는 규칙(`main` push는
자동배포를 트리거하므로 push 직전 반드시 사용자 확인)을 확인하지 않고 곧바로
`git push origin worktree-check-gate:main`을 실행했다. 실행 시점에 이미
Lambda Deploy 워크플로우가 트리거된 뒤였다 — 되돌릴 수 없어 그대로 진행해
5회 연속 호출 검증까지 통과, 실제로는 문제없이 끝났다(6장). 변경 내용이
CI 설정뿐이라 애플리케이션 로직 리스크는 없었지만, 규칙을 사후에 발견한 게
아니라 애초에 지켰어야 했던 순서였다. 이후 FE 쪽 동일 작업에서는 push 전에
먼저 확인을 받고 진행했다.

### 7.5 ktlint pre-commit 훅이 워크트리에서 조용히 반쯤 무력화됨

이 게이트와 별개로, ktlint-gradle이 생성한 로컬 `.git/hooks/pre-commit`(당시
`addKtlintCheckGitPreCommitHook`으로 설치, `ci.yml`/`deploy.yml`이 도는 CI 게이트와는
무관한 로컬 편의 장치)이 워크트리에서 커밋할 때마다 `Not a directory` 에러를 출력하는
게 다른 세션에서 발견됐다. 훅이 미스테이징 변경을 잠깐 치웠다가 되돌리는 임시 패치
경로를 `.git/unstaged-ktlint-git-hook.diff`로 하드코딩했는데, 워크트리에서는 `.git`이
디렉터리가 아니라 `gitdir: ...`을 담은 파일이기 때문이다. `set +e`로 시작하는 훅이라
커밋 자체는 막히지 않아 몇 주간 에러 메시지만 찍힌 채 방치돼 있었다.

실측으로 확인한 실제 영향 범위는 처음 우려한 것보다 좁았다 — 다른 워크트리의 변경이
섞여 들어가는 게 아니라(워크트리마다 워킹 디렉터리가 격리돼 있어 애초에 안 보인다),
**같은 파일을 부분 스테이징(`git add -p`)할 때만** 격리 실패가 검사 대상을 스테이징본
대신 워킹 트리본으로 바꿔치기했다. `PostJapaneseContentScanner.kt`를 부분 스테이징해
재현한 결과, 고치기 전 훅은 스테이징에 없는 위반 때문에 엉뚱하게 실패했고 고친 훅은
스테이징본만 보고 통과했다.

upstream(`org.jlleitschuh.gradle.ktlint` 14.2.0, 지금 쓰는 15.0.1도 같다)도 이 문제가 있고, 고치는 PR
([JLLeitschuh/ktlint-gradle#605](https://github.com/JLLeitschuh/ktlint-gradle/pull/605))은
2022-09부터 머지되지 않은 채 방치돼 있다. 플러그인이 훅 내용이나 설치 위치를
커스터마이즈하는 확장 포인트를 제공하지 않아 `build.gradle.kts`로는 고칠 수 없었다.
대신 훅 스크립트 자체를 `.githooks/pre-commit`으로 레포에 커밋하고
`git config core.hooksPath .githooks`로 가리키게 했다 — [git 공식 문서](https://git-scm.com/docs/githooks)에
따르면 상대 경로 `core.hooksPath`는 _"워킹 트리의 루트"_ 기준으로 풀리므로(번역),
워크트리마다 자기 자신의 `.githooks/`를 쓰게 된다. 패치 경로도
`$(git rev-parse --git-dir)` 기준으로 바꿔 워크트리별로 자기 실제 gitdir
(`.git/worktrees/<name>/`)을 가리키게 했다.

격리가 실제로 동작하기 시작하면 원본 스크립트에 없던 위험이 하나 생긴다 — 이전에는
격리 단계 자체가 항상 실패해서 발동하지 않던 "치웠다가 되돌리기 실패 시 변경을 잃는"
경로가 살아난다. 원본은 되돌리기 성공 여부와 무관하게 임시 패치를 항상 `rm`한다.
그래서 두 가드를 원본에 없이 추가했다: 이전 실행이 남긴 패치가 있으면 덮어쓰지 않고
안내 후 중단, 되돌리기가 실패하면 패치를 지우지 않고 안내 후 중단. `core.hooksPath`는
클론마다 한 번 수동 설정이 필요해(`README.md` "pre-commit 훅 연결"), 머지 시점에 이미
있던 다른 워크트리들은 각자 한 번씩 pull해야 새 훅을 받는다 — 그 전까지는 로컬 훅
없이 PR CI(`ci.yml`)의 `ktlintCheck`에만 의존한다.

## 8. 남은 것

- 이번 검증 당시(2026-09-03)에는 `push`(수동 트리거인 `workflow_dispatch`가
  아니라 직접 push)로 `deploy.yml` 경로만 확인됐고, `ci.yml`이 **실제 PR
  이벤트**로 트리거되는 것은 다음 PR에서 처음 확인하기로 남겨뒀었다 — 이후
  `ci.yml` 도입(`ef3fe01`) 뒤로 PR이 35개 이상 정상 병합돼(2026-09-29 `git log`
  확인) 실제 PR 이벤트 트리거는 확인 완료됐다
- ktlint·test가 실패했을 때 PR 화면에 어떻게 노출되는지(체크 실패 UI)는
  아직 실제로 본 적 없음 — 다음 실패 케이스에서 확인 필요
- `api-compat`(§4.1)는 운영 스펙과 비교하므로, `breaking-api` 라벨로 병합한 변경이 배포되기 전까지(또는 배포가
  실패하면) 다른 PR에서도 같은 깨지는 변경이 다시 보고된다. 배포가 끝난 뒤 재실행하면 사라진다. 이런 일이 잦으면
  베이스 브랜치 코드로 스펙을 하나 더 만들어 비교하는 방식으로 바꾼다(CI 시간이 약 2배가 된다)

## 관련 문서

- [`CHANGELOG.md`](../CHANGELOG.md) — `[Unreleased]`/`Fixed`의 `infra` 항목(pre-commit
  훅), `[0.9.0]`/`Changed`의 `infra` 항목(PR·배포 게이트)
- [JLLeitschuh/ktlint-gradle#605](https://github.com/JLLeitschuh/ktlint-gradle/pull/605) —
  §7.5에서 다룬 워크트리 미머지 이슈
- [`.claude/CLAUDE.md`](../.claude/CLAUDE.md) — ignore 패턴 `**/` prefix 규칙
- FE 레포(`link-sphere_FE_NEW`) `docs/CI-CHECK-GATE.md` — 같은 작업의 FE 관점
  (실제 유령 오류 2,370건이 발견된 쪽. 별도 git 저장소라 링크 대신 경로만 표기)
