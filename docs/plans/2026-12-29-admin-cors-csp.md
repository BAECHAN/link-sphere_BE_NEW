# 관리자 API의 허용 출처를 나누고 관리자 화면에 CSP를 넣기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> BE #365 · 2026-12-29 대조 · 이탈 0 · 미구현 0 — Phase 1(서버)의 결과다. Phase 2(관리자 화면)의 결과는 link-sphere-admin의 사본에 있다. 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 계획에 없던 변경(필수): 회원 목록 설정이 없을 때 빈 목록으로 처리하는 코드의 모양을 바꿈. 새 구조에서 타입 오류가 났고, 결과는 같다
- 계획에 없던 변경(보강): 테스트에 관리자 경로 두 개와 `http`·비슷한 도메인 출처를 더하고, 403의 본문도 확인함
- 계획에 없던 변경(보강): 관리자 사이트에서 회원 API에 쓰기 요청이 필요하면 `/admin` 아래에 새로 만든다는 안내를 구조 문서에 적음
- 계획에 없던 변경(보강): 문서 동기화 — `docs/DEPLOY.md`와 `docs/BE-ARCHITECTURE.md`의 마지막 검토, 구조 검사 테스트의 클래스 주석, FE 저장소의 `docs/SYSTEM-ARCHITECTURE.md`(따로 PR)

<!-- plan-result:end -->

> 회원 사이트와 관리자 사이트가 각자 자기 API만 부르게 나누고, 관리자 화면에는 우리 파일의 스크립트만 실행하게 하는 정책을 넣는다. OWASP 점검 후속(심각도 "하")의 첫 항목이다.

## Context

두 사이트는 서버를 함께 쓴다. 서버가 받는 Host는 Lambda 주소라 자기 사이트에서 온 POST도 교차 출처로 판정되고, 그래서 서버의 허용 출처 목록(CORS)에 두 사이트가 모두 있다. 지금은 목록이 하나라 모든 API에 똑같이 걸린다. 관리자 화면의 CSP(브라우저에게 어떤 스크립트와 연결을 허용할지 알려 주는 정책)는 다른 사이트의 틀에 넣지 못하게 하는 `frame-ancestors`뿐이다.

끝난 상태는 둘이다. ① 관리자 API는 관리자 사이트의 출처만, 회원 API는 회원 사이트의 출처만 받는다. ② 관리자 화면에 스크립트가 끼어들어도 실행되지 않고, 다른 주소로 데이터를 보내지 못한다.

```mermaid
flowchart LR
  subgraph now["지금"]
    U1["회원 사이트"] --> L1["허용 출처 목록 하나"]
    A1["관리자 사이트"] --> L1
    L1 --> M1["회원 API"]
    L1 --> D1["관리자 API"]
  end
  subgraph after["바꾼 뒤"]
    U2["회원 사이트"] -->|허용| M2["회원 API"]
    A2["관리자 사이트 + CSP"] -->|허용| D2["관리자 API"]
    U2 -.->|403| D2
    A2 -.->|"403 (Origin이 실린 요청)"| M2
  end
```

### 확인한 사실

| 사실 | 확인 방법 |
| --- | --- |
| 관리자 API는 모두 `/admin/**`, `/auth/admin/**` 아래에 있다 | `@RequestMapping`과 `@PreAuthorize` 전수 검색 |
| 회원 사이트는 관리자 경로를 부르지 않는다. 관리자 사이트가 쓰는 회원 API는 `GET /auth/account` 하나다 | 두 레포 검색 |
| 같은 주소로 보내는 GET에는 `Origin`이 실리지 않아 CORS 판정을 받지 않는다. POST와 PUT에는 실린다 | Chromium으로 실제 요청을 보내 서버에서 헤더 확인 |
| 운영 Lambda에 `APP_CORS_ALLOWED_ORIGINS`, `APP_ADMIN_URL`이 없다. `application.yml` 기본값이 쓰인다 | 환경변수 이름만 조회 |
| 경로별 CORS 설정은 등록한 순서를 지키는 `LinkedHashMap`에 담긴다. 먼저 맞은 것을 쓰는 것으로 보이며 테스트로 확정한다 | spring-web 7.1.1 바이트코드 일부 |
| 아래 정책으로 관리자 e2e 212개가 통과하고 위반이 0건이다. `style-src`에서 `'unsafe-inline'`을 빼면 알림 위치 테스트 2개가 실패한다 | 임시 복사본에서 응답 헤더로 적용해 실행. meta 태그로는 구현 때 다시 확인 |

### 기준

- 국내: KISA 「주요정보통신기반시설 기술적 취약점 분석·평가 방법 상세가이드」(2026)에는 CORS와 CSP 항목이 없고, 외부 사이트에서 온 요청을 막기 위한 Referer·Origin 검증만 있다(https://www.kisa.or.kr/2060204/form?postSeq=22).
- 국내 기준이 정하지 않아 해외 기준을 썼다: OWASP CORS Cheat Sheet(필요한 출처만, 필요한 엔드포인트에만), OWASP CSP Cheat Sheet, MDN CSP(정적 파일만 있는 SPA는 meta 태그).

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

### 사용자가 정한 것 (질문 카드 2026-12-29)

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| CORS 범위 | 양쪽 모두 나눈다 | 관리자 API만 닫는 안은 관리자 사이트에서 회원 API로 가는 길이 남아 기각 |
| CSP 위치 | 관리자 화면 파일(`index.html`) 안 | CloudFront 응답 헤더는 화면과 정책이 다른 레포에서 따로 배포돼 어긋날 수 있어 기각. 회원 사이트와 같은 방식이다 |

### Claude가 정한 것

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 관리자 출처의 값 | 있는 설정 `app.admin.url`을 쓴다 | 패스키가 이미 이 주소에 묶인다(`PasskeyValidator.kt`). 새 설정을 만들면 두 값이 어긋날 수 있다 |
| 관리자 API의 `localhost` | 기본값에서는 받지 않는다 | 로컬은 이미 `APP_ADMIN_URL=http://localhost:31120`을 넣어야 패스키가 된다. 로컬 화면을 운영 서버에 붙이는 길은 막히는데, 패스키가 운영 주소에 묶여 지금도 로그인할 수 없다 |
| 스타일만 `'unsafe-inline'` | 허용한다 | 알림 부품이 인라인 스타일을 쓴다. 회원 사이트도 같다. 스크립트는 허용하지 않는다 |
| 정책을 넣는 방법 | `vite.config.ts`에 빌드 때만 도는 작은 플러그인 | FE `scripts/inject-csp.js`는 인라인 스크립트의 해시를 계산하는 별도 스크립트다. 관리자 화면에는 인라인 스크립트가 없어 그대로 쓸 이유가 없다. 개발 서버는 인라인 스크립트로 새로고침을 붙이므로 뺀다 |
| 새 e2e 도우미 `e2e/test.ts` | 모든 화면 테스트에서 위반이 나면 실패하게 한다 | 지금 e2e에는 콘솔을 보는 코드가 없다(`grep console e2e`). 정책 위반은 화면에 안 드러날 수 있다 |
| 새 구조 검사 | `ADMIN_` 권한을 요구하는 API는 `/admin` 아래에만 둔다 | 이제 경로가 경계라, 다른 경로에 만든 관리자 API는 회원 목록을 따르게 된다. 있는 검사(`ControllerSignatureRulesTest.kt:198`)는 반대 방향(`/admin`이면 권한 필수)만 본다 |

### 위험 관리

| 위험 | 막는 방법 |
| --- | --- |
| 출처를 잘못 막으면 관리자나 회원 로그인이 403이 된다(2026-09-29에 겪음) | 두 사이트의 허용과 거부를 모두 테스트하고, 배포 직후 운영에 사전 요청으로 확인한다. 문제면 PR을 되돌린다 |
| 정책이 필요한 것을 막아 관리자 화면이 깨진다 | 정책이 켜진 빌드로 e2e 전체를 돌리고, 배포 뒤 실제 화면의 콘솔을 본다 |
| CORS를 접근 제어로 착각한다 | 접근 제어는 지금처럼 `@PreAuthorize`와 관리자 세션이 맡는다. 바꾸지 않고 문서에 적는다 |

## 세부 계획

BE와 admin은 서로 기다리지 않는다. 관리자 화면의 요청 주소와 API 응답은 바뀌지 않는다. BE를 먼저 내보내고 admin을 내보낸다.

### Phase 1. BE PR

실패하는 테스트를 먼저 쓰고, 고치기 전의 실패 출력을 남긴다.

| 위치 | 변경 내용 |
| --- | --- |
| `src/test/.../global/config/CorsOriginTest.kt` | 회원 경로는 회원 사이트 둘만, 관리자 경로(`/auth/admin/login`, `/admin/post`)는 관리자 사이트만 허용. 엇갈린 출처와 관리자 경로의 `localhost`는 403. 사전 요청이 아닌 실제 POST도 403. `Origin` 없는 GET은 통과. **기존 기대값 하나가 바뀐다**: 관리자 사이트의 `/auth/login` 허용 → 거부(요구가 바뀜) |
| 같은 폴더의 새 테스트 또는 위 파일의 중첩 클래스 | `app.admin.url`을 로컬 주소로 덮으면 그 주소만 관리자 API에 허용 |
| `src/main/.../global/config/SecurityConfig.kt:113-130` | `/auth/admin/**`과 `/admin/**`에 `app.admin.url`만 받는 설정을 먼저 등록하고, 그다음 `/**`에 회원 목록을 등록. 메서드, 헤더, 쿠키 허용은 지금과 같게 |
| `src/main/resources/application.yml:76-105` | `allowed-origins`에서 관리자 사이트를 빼고, `app.admin.url`의 주석에 관리자 API의 허용 출처이기도 하다고 적음 |
| `src/test/.../architecture/ControllerSignatureRulesTest.kt` | `ADMIN_` 권한을 요구하는 엔드포인트는 `/admin`으로 시작한다는 검사 |
| `docs/DEPLOY.md:441-442`, `README.md:706`, `docs/BE-ARCHITECTURE.md` | 두 설정이 각각 무엇을 여는지, 목록에 관리자 주소를 넣지 않는다는 것 |
| `CHANGELOG.md`, `docs/plans/2026-12-29-admin-cors-csp.md`(신규) | 변경 이력, 이 계획의 사본 |

### Phase 2. admin PR

| 위치 | 변경 내용 |
| --- | --- |
| `vite.config.ts` | 빌드 때만 `<meta charset>` 바로 뒤에 정책을 넣는 플러그인. 넣을 자리를 못 찾으면 빌드 실패 |
| `e2e/test.ts`(신규) | Playwright `test`를 넓혀, 테스트가 여는 모든 탭에서 정책 위반이 나오면 실패 |
| `e2e/{auth,bots,menu,posts}.spec.ts` | `test`를 위 파일에서 가져옴. 단언은 그대로 |
| `e2e/csp.spec.ts`(신규) | 화면에 끼워 넣은 인라인 스크립트가 실행되지 않고, 다른 주소로 가는 요청이 막힌다 |
| `.claude/CLAUDE.md`, `README.md` | 외부 주소를 새로 쓸 때 정책을 고칠 자리, `API_PROXY_TARGET`으로 운영에 붙이는 설명을 지금 동작에 맞게 고침 |
| `docs/plans/2026-12-29-admin-cors-csp.md`(신규) | 이 계획의 사본 |

정책:

```
default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:;
font-src 'self'; connect-src 'self'; base-uri 'none'; form-action 'self'
```

`frame-ancestors 'none'`은 meta 태그에서 듣지 않으므로 지금처럼 CloudFront 헤더(infra `functions/admin-site/headers.js`)가 맡는다. 둘은 함께 적용된다.

### Phase 3. 마무리

PR마다 `plan-verifier`로 대조하고, CI 통과 뒤 병합 승인을 따로 받는다. 병합 전에 앞선 배포가 승인 대기인지 본다. 배포를 확인하면 워크트리를 정리하고 점검 메모를 갱신한다.

## 영향 범위

- **회원과 관리자가 보는 화면, API 응답, DB**: 바뀌지 않는다. infra와 FE 코드도 바꾸지 않는다.
- **로컬 개발**: 회원 화면은 그대로다. 관리자 화면은 README에 적힌 대로 `APP_ADMIN_URL`을 넣어야 POST가 된다. 넣지 않으면 비밀번호 단계부터 403이다.
- **범위 밖**: 회원 목록의 `localhost`와 옛 CloudFront 주소, 회원 사이트의 CSP, CSP 위반 수집.

## 검증 방법

1. **BE**: 새 테스트가 고치기 전에 실패하고 고친 뒤 통과한다. 등록 순서를 일부러 뒤집으면 실패한다. `./gradlew ktlintFormat check integrationTest shadowJar`와 `GATE=1 ./scripts/serving-path-experiment/run.sh`를 돌린다.
2. **admin**: `pnpm check`, `pnpm test`, `pnpm build`, `pnpm test:e2e`. 정책을 빼면 `csp.spec.ts`가 실패하고, `style-src`를 좁히면 위반 감지가 실패시키는지 한 번씩 확인한다.
3. **BE 배포 뒤**: 운영에 사전 요청(데이터를 바꾸지 않음)을 보내 아래 표와 같은지 본다.

   | 출처 | 회원 API | 관리자 API |
   | --- | --- | --- |
   | `https://linksphere.click`, `https://www.linksphere.click` | 200 | 403 |
   | `https://admin.linksphere.click` | 403 | 200 |
   | `http://localhost:3000` | 200(지금과 같음) | 403 |

4. **admin 배포 뒤**: 운영 `index.html`에 정책이 있고, 로그인 화면의 콘솔에 위반이 없다.
5. **사용자 확인 1회**: 두 배포 뒤 관리자 사이트에 로그인해 글 목록이 보이는지 확인을 부탁한다. 패스키는 본인만 쓸 수 있어 대신할 수 없다.

### 완료 조건

위 1~5가 모두 확인된다. 바꾸면 안 되는 것은 관리자 권한 검사, 접속 주소 제한, 패스키, CloudFront WAF 규칙이다.

## 남은 것

- 관리자 화면에 외부 이미지나 외부 서비스를 붙이게 되면 정책을 함께 넓혀야 한다. e2e의 위반 감지가 알려 준다.
- 되돌릴 때는 두 PR을 따로 되돌릴 수 있다.
