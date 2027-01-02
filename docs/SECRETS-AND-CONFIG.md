# Link-Sphere BE — 비밀값과 설정은 어디에 있고 어떻게 바꾸나 (2027-01-02)

> **문서 성격**: 서사형(설명) — 운영 서버가 쓰는 비밀값과 설정이 어디에 있는지, 왜 그 자리에 두었는지, 바꾸거나 고장 났을 때 무엇을 하는지를
> 기록한다. 전에는 [`DEPLOY.md`](./DEPLOY.md) 4장·4-1·4-2에 나뉘어 있던 설명을 옮겼고, 이 문서가 정본이다.
>
> **대상 독자**: 이 레포 BE를 처음 보는 개발자. AWS와 백엔드를 몰라도 1장과 2장은 읽을 수 있게 썼다.
>
> **읽고 나면**: 어떤 값이 어디에 있는지 바로 찾고(§2), 왜 거기 두었는지 말할 수 있고(§4), 비밀값과 설정을 바꾸거나 새로 더하고(§8), 서버가
> 시작하지 못할 때 무엇을 볼지 안다(§9).
>
> **마지막 검토**: 2027-01-03 (TLS를 거는 방식의 이름, §8-1의 DB 비밀번호를 바꿀 때 끊길 수 있는 것, §9-3의 281로 옮길 때만 고침). 같은 날 앞서 (§5의 DB 비밀번호 옛 이름을 지운 것만 반영). 2027-01-02 (앱이 DB 구조 변경과 다른 계정을 쓰게 된 것에 §2-2·§5·§6·§8만 맞춤). 같은 날 앞서 (처음 씀 — `DEPLOY.md` 4장·4-1·4-2에서 옮기고 위치표와 쉬운 설명을 더함)

실제 비밀값은 이 문서에 적지 않는다. 공개 저장소라서 이름과 위치, 바꾸는 방법만 적는다. 낯선 낱말은 §3과 §11에서 찾는다.

## 1. 쉬운 설명

서버가 켜지려면 바깥에서 받아야 하는 값이 있다. DB 주소, DB 비밀번호, 외부 서비스의 키 같은 것이다. 이 값은 두 종류다.

- **비밀값**: 남이 알면 안 되는 값이다. DB 비밀번호와 외부 서비스의 키가 여기 든다. 집으로 치면 열쇠다.
- **설정**: 그것만 알아서는 들어올 수 없는 값이다. DB 주소와 메일을 보내는 주소가 여기 든다. 집으로 치면 주소다.

열쇠는 금고에 두고, 주소는 누가 언제 바꿨는지 남는 장부에 적는다. 이 서비스에서는 이렇게 나뉜다.

- **금고**는 AWS의 Parameter Store다. 비밀값 4개를 암호화해 두고, 서버는 자기 신분으로 꺼낸다.
- **장부**는 비공개 GitHub 저장소 `link-sphere-infra`의 코드다. 설정 8개를 적어 두면 배포할 때 Lambda(우리 서버가 도는 AWS 서비스)의
  환경변수로 들어간다. 환경변수는 프로그램이 켜질 때 바깥에서 받는 이름과 값의 쌍이다.
- **Google의 알림 서비스(Firebase)에 쓰는 열쇠는 없다.** 서버가 "나는 이 AWS 서버다"라고 신분을 보여 주고 그때그때 짧게 쓰는 출입증을 받는다.

```mermaid
flowchart TD
  subgraph gh["GitHub"]
    infra["비공개 저장소 link-sphere-infra<br/>설정 8개를 코드로 적음"]
    be["공개 저장소 link-sphere_BE_NEW<br/>서버 코드. 비밀값은 없고 이름만 있음"]
  end
  subgraph aws["AWS 도쿄 리전"]
    ps["Parameter Store<br/>비밀값 4개, 암호화"]
    env["Lambda 환경변수<br/>설정 8개"]
    app["Lambda 함수 link-sphere-api<br/>운영 서버"]
  end
  google["Google Firebase<br/>푸시 알림"]
  infra -->|"PR을 병합하면 배포"| env
  be -->|"배포하면 새 버전이 켜짐"| app
  ps -->|"켜질 때 한 번 읽음"| app
  env -->|"켜질 때 받음"| app
  app -->|"AWS 신분을 보여 주고<br/>짧은 출입증을 받음. 키 없음"| google
```

금고의 값이나 장부의 값을 고쳐도 지금 도는 서버는 그대로다. **BE를 새로 배포해야 운영에 적용된다.**

## 2. 한눈에 보는 위치표

### 2-1. 운영 서버가 쓰는 값

| 무엇 | 비밀인가 | 있는 곳 | 바꾸는 법 |
| --- | --- | --- | --- |
| DB 비밀번호, Gemini 키, YouTube 키, Supabase 키 (4개) | 비밀 | AWS Parameter Store `/link-sphere-api/…` (§5) | §8-1 |
| DB 주소와 사용자명, Supabase 주소와 버킷, 메일 발신 주소 (5개) | 아님 | `link-sphere-infra`의 `lib/config.ts` → Lambda 환경변수 (§6) | §8-2 |
| Firebase 프로젝트 ID, 연결 대상, 서비스 계정 이메일 (3개) | 아님 | `link-sphere-infra`의 `lib/config.ts` → Lambda 환경변수 (§7) | §8-2 |
| Firebase 서비스 계정 키 | 비밀 | **운영에는 없다.** 2026-12-23에 지웠다 (§7) | 필요 없음 |

### 2-2. 서버 밖에서 쓰는 값

GitHub Secrets는 GitHub이 저장소마다 비밀을 맡아 두었다가 자동 작업(GitHub Actions)에 건네주는 자리다. 아래는 어디에 무엇이 있는지만 적는다.
하나하나의 설명과 바꾸는 법은 "자세한 곳"이 정본이다.

| 무엇 | 있는 곳 | 쓰는 곳 | 자세한 곳 |
| --- | --- | --- | --- |
| `AWS_ROLE_ARN` | BE·FE·관리자·infra 저장소의 GitHub Secrets | 자동 작업이 AWS에 들어갈 때 맡을 역할의 이름. 키가 아니다 | [`DEPLOY.md`](./DEPLOY.md) "Secrets" |
| `BACKUP_DATABASE_URL` | BE 저장소의 GitHub Secrets | DB 백업, 운영 DB 구조 비교, 배포 때 실행 기록 조회 | [`DEPLOY.md`](./DEPLOY.md) 13-1 |
| `FLYWAY_URL`·`FLYWAY_USER`·`FLYWAY_PASSWORD` | BE 저장소의 `production-db` 환경 시크릿 | 운영 DB 구조를 바꾸는 작업. 사람이 승인한 실행만 읽는다 | [`DEPLOY.md`](./DEPLOY.md) 16-1 |
| `DEMO_PASSWORD`, `HISTORY_DISPATCH_TOKEN` | BE 저장소의 GitHub Secrets | 배포 전 로그인 확인, FE 저장소로 이력 보내기 | [`DEPLOY.md`](./DEPLOY.md) "Secrets" |
| `VITE_FIREBASE_*` 6개 | FE 저장소의 GitHub Secrets | 화면을 빌드할 때 넣는 Firebase 설정값. §7의 서버 인증과는 다른 값이다 | FE [`docs/DEPLOY.md`][fe-deploy] "환경 변수 및 Secrets 설정" |
| `GEMINI_API_KEY`, `HISTORY_APP_PRIVATE_KEY` | FE 저장소의 GitHub Secrets | 프로젝트 이력을 자동으로 쓰는 작업. 서버의 Gemini 키(2-1)와는 자리가 달라, 한쪽을 바꿔도 다른 쪽은 바뀌지 않는다 | FE [`docs/DEPLOY.md`][fe-deploy] "환경 변수 및 Secrets 설정" |
| `S3_BUCKET_NAME`, `CLOUDFRONT_DISTRIBUTION_ID` | FE·관리자 저장소의 GitHub Secrets | 화면 파일을 올리고 캐시를 비울 곳 | FE [`docs/DEPLOY.md`][fe-deploy] "환경 변수 및 Secrets 설정", 관리자는 그 저장소의 `.github/workflows/deploy.yml` |
| `application-secret.yml` | 내 컴퓨터의 `src/main/resources/` (git 제외) | 로컬에서 띄운 BE | [`README.md`](../README.md) "환경 설정" |
| `firebase-service-account.json` | 내 컴퓨터의 `src/main/resources/` (git 제외). 없어도 서버는 뜬다 | 로컬에서 푸시 알림까지 시험할 때만 | [`README.md`](../README.md) "환경 설정" |
| `.env` | 내 컴퓨터의 FE 저장소 루트 (git 제외) | 로컬에서 띄운 FE | FE [`README.md`](https://github.com/BAECHAN/link-sphere_FE_NEW#readme) |
| 운영 DB 조회용 비밀번호 | 내 컴퓨터의 `~/.pgpass` | 읽기 전용 계정으로 운영 DB를 잠깐 볼 때 | [`DEPLOY.md`](./DEPLOY.md) 12장 |
| AWS 키 `link-sphere-user` | 내 컴퓨터의 AWS CLI 설정 | 로컬에서 AWS를 조회할 때. 쓰기는 되지 않고 비밀값도 읽지 못한다 | [`DATA-PROTECTION.md`](./DATA-PROTECTION.md) §5-3 |

DB에 붙는 계정은 넷이고 비밀번호도 모두 다르다. **서버는 내용만 읽고 쓰는 `link_sphere_app`, DB 구조 변경(`FLYWAY_*`)은 표의 주인 `postgres`를
쓴다(2027-01-03부터, 나눈 이유는 [`DEPLOY.md`](./DEPLOY.md) 16-3).** 백업용과 조회용은 읽기 전용 계정이다.

[fe-deploy]: https://github.com/BAECHAN/link-sphere_FE_NEW/blob/main/docs/DEPLOY.md

## 3. 전제 지식과 쓰는 도구

가정하는 것은 "서버는 켜질 때 설정을 읽는다"는 것뿐이다. 아래 이름의 더 긴 풀이는 FE
[`docs/SERVICE-GLOSSARY.md`](https://github.com/BAECHAN/link-sphere_FE_NEW/blob/main/docs/SERVICE-GLOSSARY.md)에 있다.

- **AWS Lambda**: 요청이 올 때 코드를 실행해 주는 서비스다. BE가 여기서 돈다. 배포할 때마다 고칠 수 없는 번호 붙은 **버전**이 생기고, `prod`라는
  별칭이 그중 하나를 가리킨다. 사용자의 요청은 `prod`가 가리키는 버전으로 간다. `$LATEST`는 아직 번호를 붙이지 않은 편집본이다.
- **SnapStart**: 막 켜진 서버를 사진처럼 저장해 두었다가 빠르게 되살리는 Lambda 기능이다. 이 사진(스냅샷)에는 켜질 때 읽은 값도 담긴다.
- **Parameter Store**: 설정값에 이름표를 붙여 맡겨 두는 AWS의 보관함이다. 암호화해 두는 값을 SecureString이라 부른다.
- **CloudFormation·CDK**: AWS 설정을 코드로 적어 적용하는 도구다. `link-sphere-infra`가 쓴다.
- **CloudShell**: AWS 콘솔(웹 화면) 안에서 명령을 입력하는 창이다. 비밀값을 바꿀 때 쓴다.
- **Spring 속성**: BE 코드가 설정을 읽을 때 쓰는 이름이다(예: `gemini.api.key`).

## 4. 왜 이렇게 두었나

### 문제: 비밀과 설정이 한 바구니에 있었다

2026-12-19까지는 비밀 4개와 설정 5개가 모두 Lambda 환경변수에 있었고, Firebase 키는 앱 파일(JAR) 안에 들어 있었다. 문제는 셋이었다.

- 함수 설정을 조회할 권한만 있으면 비밀값까지 보였다.
- 비밀값이 섞여 있어 환경변수를 코드에 적지 못했다. 코드에 없는 환경변수는 CloudFormation이 함수를 갱신할 때 지워지므로, Lambda 설정을 PR로
  바꿀 수도 없었다.
- 앱 파일을 받을 수 있으면 Firebase 키도 얻을 수 있었다.

그래서 셋을 서로 다른 방법으로 풀었다.

| 무엇 | 전 | 지금 | 바꾼 날 |
| --- | --- | --- | --- |
| 비밀 4개 | Lambda 환경변수 | Parameter Store | 2026-12-20 |
| 비밀이 아닌 설정 | 코드에 없는 Lambda 환경변수 | `link-sphere-infra` 코드에 적은 Lambda 환경변수 | 2026-12-21 |
| Firebase 인증 | 앱 파일 속 키 | 키 없이 AWS 신분으로 인증 | 2026-12-21 |
| 비밀값이 남은 옛 버전(272 이하), 옛 Firebase 키 | 남아 있음 | 삭제 | 2026-12-23 |

당시의 조사, 견준 대안, 단계별 결과는 [`docs/plans/2026-12-19-secrets-config-placement.md`](./plans/2026-12-19-secrets-config-placement.md)에 있다.

### Secrets Manager 대신 Parameter Store를 쓰는 이유

**AWS가 비밀에 권하는 자리는 Secrets Manager이고, 여기서는 비용 때문에 Parameter Store를 쓴다(2026-12-19 사용자 결정).** Lambda 문서는
_"보안을 높이려면 데이터베이스 자격증명과 API 키·인증 토큰 같은 민감한 정보는 환경변수 대신 AWS Secrets Manager에 두기를 권한다"_ (번역,
[AWS Lambda 환경변수 문서](https://docs.aws.amazon.com/lambda/latest/dg/configuration-envvars.html))고 적는다. Parameter Store 문서도
_"데이터베이스 자격증명, API 키, 토큰 같은 비밀에는 자동 교체와 리전 간 복제 같은 전용 보안 기능을 갖춘 AWS Secrets Manager를 권한다"_
(번역, [AWS Systems Manager Parameter Store 문서](https://docs.aws.amazon.com/systems-manager/latest/userguide/systems-manager-parameter-store.html))고
적는다.

| | Secrets Manager (AWS 권장) | Parameter Store 암호화 값 (지금) |
| --- | --- | --- |
| 요금 | 비밀 하나에 월 $0.40([요금표](https://aws.amazon.com/secrets-manager/pricing/)의 계산 예시). 값 넷을 한 비밀에 묶으면 월 $0.40, 따로 두면 월 $1.60(계산값) | 표준 파라미터는 추가 요금 없음([요금표](https://aws.amazon.com/systems-manager/pricing/)) |
| 자동 교체·리전 간 복제 | 있음(위 인용) | 없음. 값은 손으로 바꾼다(§8-1) |
| 저장할 때 암호화, 읽기 권한을 역할로 제한 | 됨 | 됨(SecureString, §5 "읽을 수 있는 주체") |
| 앱에 더하는 SDK 크기(압축 푼 크기) | 2,535,514바이트(`software.amazon.awssdk:secretsmanager` 2.59.11을 받아 같은 방법으로 잼, 2026-12-20. 앱에 넣어 보지는 않음) | 19,175,314바이트([`DEPLOY.md`](./DEPLOY.md) "Shadow JAR에서 spring.factories를 append하는 이유" 절의 크기 표 아래 설명) |

이 프로젝트는 비용을 가장 적게 쓰는 쪽을 기본으로 두어 무료인 Parameter Store를 골랐다. 환경변수에 두던 때보다 나아진 점(암호화해 저장,
함수 설정 조회로는 값이 보이지 않음)은 두 보관함이 같고, 포기한 것은 자동 교체와 리전 간 복제, 그리고 더 작은 SDK다. 자동 교체가 필요해지거나
앱 크기 여유(`DEPLOY.md`의 같은 크기 표, 2026-12-28에 약 2.9MB)가 모자라면 Secrets Manager로 옮기는 것을 다시 본다.

## 5. 비밀값 4개 — Parameter Store

DB 비밀번호와 외부 서비스 키 3개는 환경변수가 아니라 AWS Systems Manager Parameter Store에 암호화 값(SecureString)으로 둔다. Parameter
Store는 설정값에 이름표를 붙여 맡겨 두는 AWS의 보관함이다. Lambda가 시작할 때 `LambdaParameters`가 네 개를 한 번에 읽어 Spring 속성으로
넣는다. 옮긴 이유와 견준 대안은 `docs/plans/2026-12-19-secrets-config-placement.md`에 있다.

```mermaid
flowchart LR
  ps["Parameter Store<br/>/link-sphere-api/… 4개 (암호화)"] -->|"시작할 때 한 번<br/>GetParameters"| lp["LambdaParameters"]
  lp -->|"System.setProperty"| spring["Spring 속성"]
  spring --> snap["SnapStart 스냅샷<br/>(값이 함께 담긴다)"]
  lp -.->|"값이 없거나 읽지 못함"| fail["시작 실패<br/>배포가 멈추고 prod는 이전 버전"]
```

| Parameter Store 이름 | Spring 속성 | 값 |
| --- | --- | --- |
| `/link-sphere-api/spring.datasource.password.link_sphere_app` | `spring.datasource.password` | DB 계정 `link_sphere_app`의 비밀번호 |
| `/link-sphere-api/gemini.api.key` | `gemini.api.key` | Gemini API 키 |
| `/link-sphere-api/youtube.api.key` | `youtube.api.key` | YouTube Data API v3 키(영상 설명 추출용, `docs/AI-ASYNC-PROCESSING.md` §5.7) |
| `/link-sphere-api/supabase.key` | `supabase.key` | Supabase service role key |

- **이름**: `/<함수 이름>/<Spring 속성 이름>`이다. 함수 이름은 Lambda가 주는 환경변수 `AWS_LAMBDA_FUNCTION_NAME`에서 읽는다. DB 비밀번호만 끝에
  접속 계정을 붙인다. 계정을 바꿀 때 같은 이름에 덮어쓰면, 이전 버전의 스냅샷이 다시 만들어질 때(§9-1) 옛 사용자 이름과 새 비밀번호로 시작해
  실패하기 때문이다. 사용자 이름은 §6의 `SPRING_DATASOURCE_USERNAME`에 있어 **둘은 짝으로 바꾼다.**
- **옛 이름 `/link-sphere-api/spring.datasource.password`**: 전환 전 버전(352 이하)이 읽던 `postgres`의 비밀번호다. 2027-01-03에 사용자가 지웠고 버전 353부터는
  읽지 않는다. 그 앞 버전으로 되돌려야 하면 [`LAMBDA-CONFIG-ROLLBACK.md`](./LAMBDA-CONFIG-ROLLBACK.md) "롤백 커맨드"를 먼저 본다.
- **읽는 때**: `LambdaHandler`의 init에서 Spring을 띄우기 전에 한 번 읽는다. 요청을 처리할 때는 읽지 않는다. 한 번의 시도는 3초에 끊고,
  다시 시도해도 3번·10초를 넘기지 않는다(`LambdaParameters.client`).
- **값이 없거나 읽지 못하면**: 빠진 이름만 적은 예외로 시작이 실패한다. 환경변수나 다른 값으로 대신하지 않는다. 예외와 로그에 값은
  적지 않고, 읽으면 `Loaded 4 parameters from Parameter Store` 한 줄을 남긴다.
- **읽을 수 있는 주체**: infra 코드가 `/link-sphere-api/*` 읽기를 준 것은 앱 실행 역할 하나다(`ssm:GetParameters`, 비공개 저장소
  `link-sphere-infra`의 `lib/baseline-stack.ts`). 그 밖에 AWS 콘솔에 로그인한 관리자 계정이 읽고 쓴다(값을 처음 넣을 때와 §8-1이 CloudShell에서 이 권한을 쓴다). 로컬 키 `link-sphere-user`로는 값도 이름 목록도 거부된다(2026-12-20 `AccessDeniedException` 확인).
- **환경변수에는 비밀값이 없다(2026-12-21부터)**: 환경변수를 `link-sphere-infra` 코드에 적은 배포가 `$LATEST`에 남아 있던 같은 값 4개
  (`SPRING_DATASOURCE_PASSWORD`·`GEMINI_API_KEY`·`YOUTUBE_API_KEY`·`SUPABASE_KEY`)를 지웠고, 그 뒤 첫 배포의 버전 273부터 환경변수는 비밀이 아닌
  설정뿐이다(5개, 282부터 §7의 3개를 더해 8개). 그 앞에 발행한 버전(272 이하)의 설정에는 값이 남아 있었지만 2026-12-23에 모두 지웠다(`docs/plans/2026-12-19-secrets-config-placement.md` Phase 4, 앞당겨 실행).
  옮기는 동안(버전 270~272)에는 환경변수에도 같은 값이 있었지만 앱은 쓰지 않았다. Spring Boot는 속성을 읽는 순서에서 OS 환경변수 다음에 Java 시스템 프로퍼티를 두고
  _"뒤에 오는 속성 소스가 앞에서 정한 값을 덮어쓸 수 있다"_ (번역,
  [Spring Boot 3.5 Externalized Configuration](https://docs.spring.io/spring-boot/3.5/reference/features/external-config.html))고 적는다.
  로컬에서 환경변수에 틀린 DB 비밀번호를 준 채 Lambda 대상을 띄워도 Parameter Store의 값으로 DB에 붙었고, 거꾸로 Parameter Store에 틀린
  값을 넣으면 `password authentication failed`로 뜨지 못했다(2026-12-20, `serving-path` 하네스를 잠깐 고쳐 직접 실행).
- **로컬과 테스트**: `LambdaHandler`를 거치지 않아 Parameter Store를 부르지 않는다. 지금처럼 로컬 비밀 설정 파일([`DEPLOY.md`](./DEPLOY.md) "로컬 개발 환경")과
  테스트 설정을 쓴다. PR 검사 `serving-path`의 Lambda 대상만 가짜 Parameter Store에서 읽는다(`docs/CI-CHECK-GATE.md` §4.3).

## 6. 비밀이 아닌 설정 — Lambda 환경변수

환경변수는 콘솔에서 넣지 않고 비공개 저장소 `link-sphere-infra`의 코드(`lib/config.ts`의 `apiEnvironment`)에 적어 PR로 바꾼다(2026-12-21부터, 그 저장소 README "Lambda 설정 바꾸기"). 콘솔이나 CloudShell로 넣은 값은 다음 인프라 배포가 함수를 갱신할 때 지워진다(2026-12-21, 서울 시험 함수에 넣어 둔 가짜 환경변수가 지워지는 것을 확인). 바꾼 값이 `prod`에 닿으려면 BE 배포를 한 번 실행한다. DB 비밀번호와 외부 서비스 키 3개는 여기 두지 않고 Parameter Store에서 읽는다(§5).

지금 코드에 적힌 것은 아래 표의 `SPRING_DATASOURCE_URL`·`SPRING_DATASOURCE_USERNAME`·`SUPABASE_BUCKET`·`SUPABASE_URL`·`APP_MAIL_FROM` 5개와 §7의 `FIREBASE_*` 3개, 모두 8개다. 표의 나머지 5개는 설정돼 있지 않다. 더하려면 그 저장소의 코드와 가드 테스트의 이름 목록을 함께 고친다. `ORIGIN_VERIFY_SECRET`은 비밀값이라 코드에 적지 않는다. 켜려면 읽는 자리를 먼저 정해야 한다(정해진 것 없음).

| 키 | 설명 |
|----|------|
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://...supabase.com:6543/postgres?prepareThreshold=0` |
| `SPRING_DATASOURCE_USERNAME` | DB 사용자 이름 `link_sphere_app.<ref>`. §5의 비밀번호와 짝이라 하나만 바꾸면 새 버전이 DB에 붙지 못한다 |
| `SUPABASE_BUCKET` | Supabase 스토리지 버킷명 |
| `SUPABASE_URL` | `https://<project>.supabase.co` |
| `ORIGIN_VERIFY_SECRET` | **이 표에서 이것만 비밀값이고, 지금은 넣지 않았다.** CloudFront가 오리진 커스텀 헤더로 붙이는 값([`DEPLOY.md`](./DEPLOY.md) 5-1). 미설정 시 그 검사는 건너뛴다(fail-open) |
| `APP_MAIL_FROM` | SES에서 검증된 발신 주소([`DEPLOY.md`](./DEPLOY.md) 9-1). 현재 `noreply@linksphere.click`로 설정돼 있다(2026-09-29, 도메인 검증 완료 후) - 비어있으면 메일 발송을 건너뛴다(fail-open) |
| `APP_FRONTEND_URL` | 비밀번호 재설정·이메일 인증 링크에 쓸 프론트엔드 도메인. 댓글에 붙은 주소가 우리 글인지 가릴 때도 이 값의 호스트와 비교한다(`PostLinkParser`). 미리보기 봇용 OG HTML의 `og:url`(`<이 값>/post/<id>`)도 이 값으로 만든다(`PostOGService`). 커스텀 도메인(`linksphere.click`)이 `application.yml` 기본값에 이미 반영돼 있어(2026-09-29) 지금은 미설정이 정상이다 - 도메인이 다시 바뀌면 이 환경변수로 덮어쓴다 |
| `APP_CORS_ALLOWED_ORIGINS` | 회원 API의 CORS 허용 오리진 목록(쉼표 구분, 예: `https://a.com,https://b.com`). `application.yml`의 `app.cors.allowed-origins` 기본값에 사용자 사이트의 주소가 이미 반영돼 있어 지금은 미설정이 정상이다. 이 변수를 넣으면 목록 전체가 바뀌니 `www`가 붙은 주소까지 모두 적는다. 관리자 사이트는 적지 않는다 - 관리자 API(`/admin/**`, `/auth/admin/**`)는 아래 `APP_ADMIN_URL` 하나만 받는다(2026-12-29). `CorsOriginTest`가 기본값을 확인한다. **새 도메인을 붙일 때 이 목록에 추가하는 걸 빠뜨리면 브라우저가 로그인 요청 자체를 403 `Invalid CORS request`로 막는다** - 2026-09-29 `linksphere.click` 연결 때 실제로 겪은 장애, 원인 파악까지 시간이 걸렸다(에러가 CORS 문제라고 바로 드러나긴 했으나 어디에 도메인을 등록해야 하는지 소스를 찾아야 했음) |
| `APP_ADMIN_URL` | 관리자 사이트의 주소. 관리자 API는 이 주소의 화면에서 온 요청만 받고, 패스키도 이 주소에 묶인다. `application.yml` 기본값이 `https://admin.linksphere.click`이라 운영에서는 넣지 않는다. 바꾸면 등록한 패스키를 쓸 수 없다. 로컬에서 관리자 사이트를 붙일 때만 `http://localhost:31120`처럼 넣는다. 넣지 않으면 로컬 관리자 화면의 로그인이 403 `Invalid CORS request`로 막힌다 |
| `APP_ADMIN_NETWORK_RESTRICTION` | 허용한 주소에서만 관리자 로그인을 받을지. 기본값이 `true`라 운영에서는 넣지 않는다. CloudFront를 거치지 않는 로컬은 주소를 알 수 없어 모두 막히므로 `false`를 넣는다 |

> Spring Boot는 `SPRING_DATASOURCE_URL` → `spring.datasource.url` 형식으로 환경변수를 자동 바인딩한다.
> `APP_MAIL_FROM`/`APP_FRONTEND_URL`도 같은 규칙으로 각각 `app.mail.from`/`app.frontend.url`에 매핑된다.
> `APP_CORS_ALLOWED_ORIGINS`처럼 `List<String>` 타입 속성(`app.cors.allowed-origins`)은 Spring Boot의
> relaxed binding이 쉼표로 구분된 값 하나를 리스트로 변환해준다 - 배열 인덱스 문법(`_0`, `_1`) 없이도 된다.
>
> DB 연결의 TLS는 URL이 아니라 `LambdaHandler`가 넣는 시스템 프로퍼티(`spring.datasource.hikari.data-source-properties.sslmode=require`)가
> 강제한다. 로컬·테스트에는 걸리지 않는다. 배포 직후 `/actuator/health`가 `UP`인지 보는 이유 중 하나다(`docs/DATA-PROTECTION.md` §5-3).

## 7. Firebase에 키 없이 인증한다

푸시 알림(FCM)을 보내려면 서버가 Google에 "나는 이 Firebase 프로젝트의 서버다"라고 증명해야 한다. 전에는 그 증명에 서비스 계정 키
파일을 썼고, 배포할 때 GitHub Secret에서 꺼내 JAR에 담았다. 지금 운영은 Lambda가 이미 가진 AWS 역할의 신분으로 증명한다. 이 방식을
Workload Identity Federation(다른 클라우드의 신분을 Google이 받아 주는 방식)이라 부른다. 옮긴 이유는
`docs/plans/2026-12-19-secrets-config-placement.md`의 Context에 있다.

**2026-12-21에 운영에서 켰고, JAR에는 키 파일을 담지 않는다.** 키 파일은 로컬 개발에서만 쓴다. 옛 키는 2026-12-23에 Google에서 지웠고
같은 날 GitHub Secret `FIREBASE_SERVICE_ACCOUNT_JSON`도 지웠다. 로컬에서 알림까지 시험하려면 새 키를 발급한다(`README.md` "시작하기"). 로컬에서 만든 JAR에도 들어가지 않게
`shadowJar`가 빼고 `verifyShadowJar`가 확인한다.

```mermaid
sequenceDiagram
  participant L as "Lambda(앱)"
  participant G as "Google 토큰 교환<br/>sts.googleapis.com"
  participant I as "Google 서비스 계정 가장<br/>iamcredentials.googleapis.com"
  participant F as "FCM"
  L->>L: "① AWS 임시 자격증명으로<br/>'나는 이 역할이다' 요청에 서명"
  L->>G: "② 서명한 요청을 내고 토큰 교환"
  G-->>L: "짧은 토큰"
  L->>I: "③ 그 토큰으로 Firebase 서비스 계정을<br/>빌려 쓴 토큰 요청"
  I-->>L: "서비스 계정 토큰"
  L->>F: "알림 발송"
```

| 환경변수 | Spring 속성 | 값 |
| --- | --- | --- |
| `FIREBASE_WORKLOAD_IDENTITY_AUDIENCE` | `firebase.workload-identity.audience` | 연결 대상. Google에 등록한 창구(워크로드 아이덴티티 풀의 AWS 공급자)를 가리키는 문자열이다. **이 값이 있으면 켜진다** |
| `FIREBASE_WORKLOAD_IDENTITY_SERVICE_ACCOUNT_EMAIL` | `firebase.workload-identity.service-account-email` | 빌려 쓸 Firebase 서비스 계정의 이메일 |
| `FIREBASE_PROJECT_ID` | `firebase.project-id` | Firebase 프로젝트 ID. 키 파일이 있으면 Firebase 라이브러리가 거기서 읽지만, 키가 없으니 직접 준다 |

세 값은 비밀이 아닌 식별자라 다른 설정처럼 `link-sphere-infra`의 `apiEnvironment`에 적는다. 이 저장소는 공개라 실제 값은 여기 적지 않는다.

- **고르는 규칙**: 연결 대상이 있으면 키 없이 인증하고, 키 파일이 있어도 읽지 않는다(운영). 연결 대상이 없으면 키 파일을 읽고, 파일도
  없으면 알림을 끈다(로컬)(`FcmConfig.firebaseOptions`). 어느 쪽을 썼는지는 시작 로그에 남는다. 키 없이 인증하면
  `[FCM] Using workload identity federation (no service account key)`, 키 파일이면 `[FCM] Loaded credentials from file: …`이다.
- **연결 대상만 있고 나머지가 비면**: 빠진 속성 이름을 적은 예외로 시작이 실패한다. 배포가 승격 전에 멈추고 `prod`는 이전 버전을 유지한다
  (§9-1의 첫 행과 같다). 테스트가 본 것은 예외를 던지는 데까지다(`FcmConfigTest`). 배포가 멈추는 것은 §9-1의 표처럼
  일으켜 보지 않았다.
- **인증이 실패하면 키로 돌아가지 않는다**: 알림만 가지 않고 댓글 뒤처리의 나머지 작업은 계속한다(`FcmService.sendToUser`). 조용히 키로
  돌아가면 운영이 무엇으로 인증하는지 알 수 없어서 넣지 않았다(계획 "키 없는 인증을 시험하는 동안"). 이때 발송은 예외가 아니라 실패
  건수로 돌아온다. 로그에는 `[FCM] Sent to userId: … — success: 0, fail: N`에 이어 경고
  `[FCM] Send failed for a reason other than an invalid token — userId: …, count: N`이 한 번 남고, 그 줄에 붙은 예외의 `Caused by`에
  Google이 거절한 이유가 있다(가짜 응답으로 거절시켰을 때는 `OAuthException: Error code invalid_target: …`). 실패한 기기가 여럿이어도
  첫 건의 예외만 붙인다. 기기 토큰이 무효라는 오류(`UNREGISTERED`·`INVALID_ARGUMENT`)로 분류되지 않아 저장된 기기 토큰은 지워지지
  않는다(2026-12-21, 토큰 교환을 가짜 응답으로 거절시켜 확인. `AwsWorkloadIdentityTest`와 `FcmServiceTest`가 고정한다). 잰 것은 토큰
  교환이 400으로 거절된 경우 하나다. AWS 자격증명을 읽지 못한 경우, 서비스 계정을 빌리는 단계에서 거절된 경우, 시간 초과는 재지 않았다.
  이 경고는 키 없는 인증에만 딸린 것이 아니다. 응답 안에 담겨 돌아온 실패 가운데 기기 토큰 무효가 아닌 것이 있으면 남는다. 예외로
  던져진 실패는 지금처럼 `[FCM] Failed to send notification to userId: …` ERROR 줄로 남는다.
- **AWS 자격증명을 읽는 때**: 시작할 때가 아니라 Google 토큰을 받을 때마다 AWS SDK에 기본 순서로 다시 묻는다(`AwsWorkloadIdentity`). Lambda의
  자격증명은 임시라 SnapStart 스냅샷에 담아 두면 복원 뒤에는 만료된 값이 된다(운영에서 본 범위는 §10).
  Google 인증 라이브러리의 기본 경로는 환경변수와 EC2 메타데이터에서만 AWS 자격증명을 찾아서(google-auth-library-oauth2-http 1.57.0
  `InternalAwsSecurityCredentialsSupplier`), SDK가 읽은 값을 직접 넘긴다.

**Google 쪽에 등록한 것(2026-12-21, 사용자가 Cloud Shell에서 실행).** 새 프로젝트로 옮기거나 등록을 잃었을 때 다시 쓴다. 값은 자리표시자다.

```bash
PROJECT_ID="<Firebase 프로젝트 ID>"
AWS_ACCOUNT_ID="<AWS 계정 ID 12자리>"
SA_EMAIL="<firebase-adminsdk-로 시작하는 서비스 계정 이메일>"
POOL_ID="aws-lambda"
PROVIDER_ID="link-sphere-api"
ROLE_NAME="<Lambda 실행 역할 이름. 경로 /service-role/은 빼고 적는다>"
gcloud config set project "$PROJECT_ID"

# 1. 필요한 API를 켠다
gcloud services enable iam.googleapis.com cloudresourcemanager.googleapis.com \
  iamcredentials.googleapis.com sts.googleapis.com

# 2. 연결 풀(외부 신분을 받아 주는 창구 묶음)과 우리 AWS 계정의 신분만 받는 공급자를 만든다
gcloud iam workload-identity-pools create "$POOL_ID" --location="global" --display-name="AWS Lambda"
gcloud iam workload-identity-pools providers create-aws "$PROVIDER_ID" --location="global" \
  --workload-identity-pool="$POOL_ID" --account-id="$AWS_ACCOUNT_ID"

# 3. 그 역할 하나에만 Firebase 서비스 계정을 빌려 쓰게 한다
PROJECT_NUMBER=$(gcloud projects describe "$PROJECT_ID" --format="value(projectNumber)")
gcloud iam service-accounts add-iam-policy-binding "$SA_EMAIL" --role="roles/iam.workloadIdentityUser" \
  --member="principalSet://iam.googleapis.com/projects/$PROJECT_NUMBER/locations/global/workloadIdentityPools/$POOL_ID/attribute.aws_role/arn:aws:sts::$AWS_ACCOUNT_ID:assumed-role/$ROLE_NAME"

# 4. FIREBASE_WORKLOAD_IDENTITY_AUDIENCE에 넣을 값
echo "//iam.googleapis.com/projects/$PROJECT_NUMBER/locations/global/workloadIdentityPools/$POOL_ID/providers/$PROVIDER_ID"
```

- **역할 값의 꼴**: 공급자에 속성 매핑을 적지 않으면 `attribute.aws_role`은 `arn:aws:sts::<계정>:assumed-role/<역할 이름>`이 된다(gcloud
  `providers create-aws` 설명서를 조회 도구가 옮겨 준 원문, 재인용). 우리 역할은 경로가 `/service-role/`인데, 이 명령대로
  경로 없이 안내했고 운영 발송이 성공해 값에 경로가 끼지 않는 것으로 본다(Google이 받은 값을 직접 보지는 않았다).
- **서비스 계정을 빌려 쓰는 이유**: [Google Cloud IAM 문서](https://docs.cloud.google.com/iam/docs/workload-identity-federation-with-other-clouds)는
  자원에 직접 권한을 주는 쪽을 권하고, API에 제약이 있으면 빌려 쓰기를 쓰라고 적는다(재인용. 문서 앞쪽 약 60%만 읽었다). FCM은 직접 권한을
  줄 수 있는 [서비스 목록](https://docs.cloud.google.com/iam/docs/federated-identity-supported-services)에서 찾지 못해 빌려 쓰기를 골랐다(목록의
  앞쪽 절반은 원문으로, 나머지는 요약으로만 확인했다).

## 8. 자주 하는 일

| 하려는 것 | 고치는 곳 | BE 재배포 |
| --- | --- | --- |
| 비밀값을 바꾼다 | Parameter Store (§8-1) | 필요 |
| 설정을 바꾼다 | `link-sphere-infra`의 `lib/config.ts` (§8-2) | 필요 |
| 새 비밀값을 더한다 | Parameter Store와 BE 코드 (§8-3) | 필요 |
| 새 설정을 더한다 | BE 코드, 운영만 다르면 `link-sphere-infra`도 (§8-4) | 필요 |
| 로컬에서 쓸 값을 바꾼다 | 내 컴퓨터의 `application-secret.yml` | 해당 없음 |

### 8-1. 비밀값을 바꿀 때

Parameter Store만 고쳐서는 운영에 적용되지 않는다. 값이 스냅샷에 담겨 있어 새 버전을 만들어야 한다.

1. CloudShell에서 값을 바꾼다. 첫 줄을 실행한 뒤 값을 붙여 넣고 Enter를 누른다. 화면에는 아무것도 보이지 않고 명령 기록에도 값이
   남지 않는다(값은 셸 변수로 넘어가, 둘째 줄이 도는 동안에만 그 CloudShell 안의 프로세스 인자에 있다). `--name`은 §5의 표에서 고른다.

   ```bash
   read -rs VALUE
   aws ssm put-parameter --region ap-northeast-1 --name /link-sphere-api/gemini.api.key --type SecureString --overwrite --value "$VALUE" --query Version --output text
   unset VALUE
   ```

   숫자(그 값의 새 버전 번호)가 나오면 바뀐 것이다. 이 명령으로 값을 바꿔 보지는 않았다. 처음 넣을 때는 `link-sphere-infra`의
   `scripts/copy-secrets-to-parameters.py`를 썼다.
2. BE 배포를 실행한다([`DEPLOY.md`](./DEPLOY.md) "GitHub Actions 수동 재실행"). 배포 로그의 `Published version`이 이전보다 큰지 본다. AWS 문서는 _"함수의 설정과
   코드가 마지막 버전 뒤로 바뀌지 않았으면 버전을 발행하지 않는다"_ (번역,
   [PublishVersion](https://docs.aws.amazon.com/lambda/latest/api/API_PublishVersion.html))고 적는다. 배포 워크플로는 매번 JAR을 새 이름으로
   올려 `update-function-code`를 부르고, 2026-12-19에 내용이 같은 JAR을 세 번 배포했을 때도 버전 264·265·266이 따로 만들어졌다(코드 해시가
   같은 것을 `list-versions-by-function`으로 직접 조회). 값만 바꾼 배포로 확인한 것은 아니라서 번호를 본다.

   ```bash
   gh workflow run deploy.yml --repo BAECHAN/link-sphere_BE_NEW --ref main
   ```

3. 새 버전이 `prod`로 승격되면 CloudWatch 로그에서 `Loaded 4 parameters from Parameter Store`를 확인한다.

외부 서비스의 키면 새 키를 먼저 발급받아 1번에 넣고, 옛 키는 3번까지 확인한 뒤에 그 서비스에서 지운다. 먼저 지우면 새 버전이 올라올 때까지
그 기능이 멈춘다.

DB 비밀번호는 계정마다 따로다. 바꿀 때 함께 고칠 곳은 이렇다.

- **`link_sphere_app`(서버)**: Supabase SQL Editor의 `alter role link_sphere_app with password '<새 비밀번호>';`, Parameter Store(위 1번), 내 컴퓨터의
  `application-secret.yml`.
- **`postgres`(DB 구조 변경)**: GitHub의 `FLYWAY_PASSWORD`([`DEPLOY.md`](./DEPLOY.md) 16-1 ③). 빠뜨리면 다음에 DB 구조를 바꾸는 배포가
  `password authentication failed`로 멈춘다.

DB 비밀번호처럼 상대 서비스의 값도 함께 바뀌는 경우, 새 버전이 승격될 때까지 지금 버전은 옛 값으로 연결한다(환경변수에 둘 때도 값이
버전에 묶여 같았다. 겪어 보지는 않았다). 그래서 `link_sphere_app`의 비밀번호를 `alter role`로 바꾸면 그때부터 승격까지 지금 버전이 새로 여는
DB 연결은 거절될 수 있다(추론이고 재현하지 않았다). 2027-01-03에는 비밀번호를 바꾸지 않고 새 계정을 만들어 계정째 옮겼다. 옛 계정의 비밀번호가
그대로라 그동안 지금 버전도 연결할 수 있는 방법이다(순서는 [계획](./plans/2027-01-02-app-db-role.md)).

### 8-2. 설정을 바꿀 때

1. `link-sphere-infra`에서 `lib/config.ts`의 `apiEnvironment`와 가드 테스트(`test/guards.test.ts`)가 고정한 값을 함께 고쳐 PR을 올린다.
2. 병합하면 그 저장소의 배포가 `$LATEST`의 환경변수를 바꾼다. `prod`는 아직 그대로다.
3. BE 배포를 실행한다([`DEPLOY.md`](./DEPLOY.md) "GitHub Actions 수동 재실행"). 새 버전이 `prod`가 될 때 적용된다.

자세한 절차와 주의할 것은 그 저장소 README "Lambda 설정 바꾸기"가 정본이다(비공개). DB를 잃어 급하게 콘솔에서 바꿨다면 끝난 뒤 인프라 코드도 같은
값으로 맞춘다([`DEPLOY.md`](./DEPLOY.md) 13-2).

### 8-3. 새 비밀값을 더할 때

코드를 읽고 정리한 순서이고, 이대로 더해 보지는 않았다. **값을 먼저 넣고 코드를 배포한다.** 거꾸로 하면 새 버전이 시작하지 못한다(§9-1).

1. CloudShell에서 `/link-sphere-api/<Spring 속성 이름>`으로 값을 넣는다. §8-1의 명령에서 `--name`을 새 이름으로 바꾸고 `--overwrite`를 뺀다.
   앱 역할은 `/link-sphere-api/*`를 읽을 수 있어 권한은 그대로 둔다.
2. BE에서 `LambdaParameters.kt`의 `PARAMETER_NAMES`에 속성 이름과 Parameter Store 이름을 더한다. 읽은 개수를 적는 로그 문구도 그만큼 바뀐다. `LambdaParametersTest.kt`의 값
   목록에도 더한다. 빠지면 테스트가 실패한다.
3. PR 검사 `serving-path`의 `scripts/serving-path-experiment/run.sh`에서 두 곳에 더한다. 가짜 Parameter Store에 넣는 값과, Tomcat이 환경변수로 받는
   `SECRET_ENV_ARGS`다.
4. 로컬의 `application-secret.yml`과 `README.md`의 예시에 더한다.
5. `link-sphere-infra`의 가드 테스트가 막는 비밀 이름 목록(`SECRET_NAMES`)에 환경변수 꼴의 이름을 더한다.
6. 이 문서의 §2-1과 §5의 표를 고친다.
7. 2~4번과 6번을 BE PR 하나로 올려 병합한다. 코드가 바뀐 PR이라 병합하면 배포가 저절로 돈다. 5번은 `link-sphere-infra`의 PR로 따로 올린다.

### 8-4. 새 설정을 더할 때

1. BE의 `application.yml`에 속성과 기본값을 두고, 이 문서의 §6 표에 한 줄을 더한다.
2. 운영만 다른 값이 필요하면 `link-sphere-infra`에 환경변수를 더해 먼저 병합한다. 가드 테스트의 이름 목록과 서울 시험
   단계(`TEST_STAGE`)의 가짜 값도 함께 고친다(§8-2의 1번과 2번).
   운영도 기본값을 쓰면 이 단계는 건너뛴다.
3. 1번의 BE PR을 병합한다. 배포가 저절로 돌고, 새 버전이 `prod`가 될 때 둘 다 적용된다.

### 8-5. 관련 코드

| 하는 일 | 파일 |
| --- | --- |
| 켜질 때 비밀값을 읽어 Spring 속성으로 넣는다 | `src/main/kotlin/com/example/linksphere/LambdaParameters.kt`, 부르는 곳은 같은 폴더의 `LambdaHandler.kt` |
| Firebase 인증 방법을 고른다 | `src/main/kotlin/com/example/linksphere/infra/fcm/FcmConfig.kt` |
| AWS 신분으로 Google 토큰을 받는다 | `src/main/kotlin/com/example/linksphere/infra/fcm/AwsWorkloadIdentity.kt` |
| 알림을 보내고 실패를 로그로 남긴다 | `src/main/kotlin/com/example/linksphere/infra/fcm/FcmService.kt` |
| 설정 8개의 값, 앱 역할의 읽기 권한 | `link-sphere-infra`의 `lib/config.ts`, `lib/baseline-stack.ts` |

## 9. 문제가 생기면

### 9-1. 시작에 실패하면

| 때 | 무슨 일이 생기나 | 복구 |
| --- | --- | --- |
| 새 버전을 배포할 때 | 스냅샷을 만들려고 init이 돌다 실패한다. 배포가 12번(스냅샷 대기)이나 13번(연속 호출 검증)에서 멈추고 `prod`는 이전 버전을 그대로 가리킨다. 사용자는 이전 버전을 계속 쓴다. 번호는 [`DEPLOY.md`](./DEPLOY.md) "배포 흐름"의 단계다 | CloudWatch 로그의 예외 문구(빠진 이름, 권한 거부, 시간 초과)로 원인을 고치고 BE 배포를 다시 실행한다 |
| 이미 도는 버전 | 값이 스냅샷에 있어 Parameter Store가 잠시 응답하지 않아도 요청은 처리한다. AWS가 스냅샷을 다시 만들 때는 init이 다시 돌아 Parameter Store를 읽는다. 이때 실패해 함수가 멈추면 API 전체가 응답하지 못한다 | 원인을 고치고 BE 배포를 다시 실행해 새 버전을 올린다 |

AWS 문서는 스냅샷을 다시 만드는 경우를 이렇게 적는다.

> `Inactive` 상태는 Lambda가 소프트웨어 업데이트를 적용하려고 함수 스냅샷을 주기적으로 다시 만들 때 생길 수 있다. 이때 함수가 초기화에
> 실패하면 함수는 `Inactive` 상태가 될 수 있다. (번역)
>
> — AWS Lambda, "Activating and managing Lambda SnapStart", https://docs.aws.amazon.com/lambda/latest/dg/snapstart-activate.html

그래서 파라미터나 앱 역할의 읽기 권한을 지우면 당장은 멀쩡하다가 스냅샷이 다시 만들어질 때 멈출 수 있다. 지우기 전에 이 문서의 §5와 §9-1부터
고친다. 멈춘 뒤 저절로 복구되는지는 AWS의 같은 문서에 없고, 위 표의 두 실패 모두 운영에서 일으켜 보지 않았다. 로컬에서는 가짜 Parameter Store에서 값
하나를 빼거나 주소를 주지 않으면 Lambda 대상이 뜨지 못하는 것을 확인했다(2026-12-20, `GATE=1 ./scripts/serving-path-experiment/run.sh`).

### 9-2. 알아채는 길

배포 중 실패는 배포 워크플로가 실패로 끝난다. 도는 버전이 멈추면 알람 `link-sphere-api-no-invocations`가 약 15분 안에
메일을 보낸다(2026-12-23, infra 이슈 61). 깨우기 신호([`DEPLOY.md`](./DEPLOY.md) 6장)가 5분마다 오는데도 15분 동안 실행 기록이 없으면 울린다. 기존 `Errors` 알람
(`link-sphere-api-errors`)으로는 못 잡을 가능성이 크다 — _"요청 거절과 그 밖의 호출 오류는 Invocations에도 Errors에도 세지 않는다"_ (번역,
[지표 정의](https://docs.aws.amazon.com/lambda/latest/dg/monitoring-metrics-types.html)). 실제로 멈춘 함수에서 울리는지는 운영을 일부러 멈출 수 없어
보지 못했고, 깨우기 규칙이 꺼진 서울 시험 단계에서 "기록 없음 → 울림"까지만 확인했다. 알람 설명과 울렸을 때 먼저 볼 것은
`docs/TRAFFIC-MANAGEMENT.md` 8-2 "멈춤 알람". FE 저장소의 업타임 검사(`uptime-check.yml`, `/api/actuator/health`가 응답하지 않으면 `uptime` 라벨 이슈)도
그대로 돈다.

### 9-3. Firebase 인증을 되돌릴 때

**키를 쓰던 방식으로 돌아가는 길은 이제 없다.** 키를 2026-12-23에 Google에서 지웠기 때문이다. 키 없는 방식이 고장 나면 §7의 등록을
고친다. 키로 돌아가려면 새 키를 발급하고, 지금은 JAR에서 빼는 키 파일을 서버에 전달하는 방법도 다시 만들어야 한다.

- 환경변수에서 연결 대상만 지우면 읽을 키 파일이 없어 알림이 꺼진다. 서버의 나머지는 그대로 돈다.
- 키 파일로 인증하는 버전은 281까지다. JAR에 키가 들어 있고 환경변수에 연결 대상이 없다. `prod`를 281로 옮겨도([`DEPLOY.md`](./DEPLOY.md) "수동
  개입이 필요한 경우"의 명령) 그 키가 지워져 알림은 가지 않는다. 352 이하가 읽던 DB 비밀번호도 지워서, 스냅샷이 다시 만들어질 때 시작에
  실패할 수 있다(§5 "옛 이름").

이 되돌리기는 해 보지 않았다.

## 10. 확인한 것과 못 한 것

비밀값 쪽에서 확인한 범위는 각 절에 적었다. 비밀값을 바꾸는 명령(§8-1), 새 비밀값 더하기(§8-3), 시작 실패 두 가지(§9-1), 실제로 멈춘 함수에서
울리는 알람(§9-2), Firebase 되돌리기(§9-3)는 운영에서 해 보지 않았다.

Firebase 인증은 이렇게 확인했다.

자동 테스트는 서명한 요청에 세션 토큰과 연결 대상이 담기는지, 토큰 교환과 서비스 계정 가장 두 주소로 차례로
나가는지(가짜 응답), 토큰 교환이 거절될 때 발송이 어떻게 실패하고 로그에 무엇이 남는지, §7의 고르는 규칙을 본다(`AwsWorkloadIdentityTest`,
`FcmServiceTest`, `FcmConfigTest`). Google과 실제로 토큰을 바꾸는 것은 자동 테스트로 볼 수 없어 운영에서 확인했다. 2026-12-21에 버전 282의
실행 환경이 SnapStart 스냅샷에서 복원된 뒤(`RESTORE_START`) 시험 댓글 알림을 `success: 1`로 보냈다. 스냅샷을 만든 지 약 3분 뒤라, 스냅샷을
만들 때의 AWS 자격증명이 만료된 뒤에도 되는지는 이 시험으로 알 수 없어 두 번 더 봤다. 2026-12-22에 버전 297은 스냅샷을 만든 지 약 19시간 54분 뒤,
2026-12-23에 버전 302(AWS SDK 2.61.4)는 약 17시간 44분 뒤 복원돼 알림을 보냈다(둘 다 `success: 2, fail: 0`). Lambda 자격증명이 몇 시간짜리인지는
AWS 문서에서 찾지 못했다.

## 11. 용어 사전

- **연결 대상(audience)**: Google에 등록한 창구를 가리키는 문자열이다. 서버가 어느 창구로 들어가는지 밝힐 때 쓴다(§7).
- **서비스 계정**: 사람이 아니라 프로그램이 쓰는 Google 계정이다.
- **서비스 계정 가장**: 다른 신분으로 들어온 쪽이 그 서비스 계정의 권한을 잠깐 빌려 쓰는 것이다.
- **`link-sphere-user`**: 로컬 AWS CLI가 쓰는 IAM 사용자다. 조회만 되고 비밀값은 읽지 못한다.
- **가드 테스트**: `link-sphere-infra`에서 환경변수의 이름과 값이 정해 둔 것과 다르면 PR을 막는 테스트다.
- **init**: Lambda가 요청을 받기 전에 서버를 켜는 단계다.
- **승격**: 새 버전을 확인한 뒤 `prod`가 그 버전을 가리키게 바꾸는 것이다. 이때부터 사용자가 새 버전을 쓴다.
- **환경 시크릿**: GitHub Secrets 가운데 사람이 승인한 실행만 읽을 수 있게 따로 묶어 둔 것이다.
- **CloudWatch**: AWS가 서버의 로그와 지표를 모아 두는 곳이다.
- **깨우기 신호**: 서버가 잠들지 않게 5분마다 보내는 요청이다([`DEPLOY.md`](./DEPLOY.md) 6장).
- **`serving-path`**: PR마다 로컬 서버와 Lambda 방식의 응답을 견주는 검사다([`CI-CHECK-GATE.md`](./CI-CHECK-GATE.md) 4.3절).
- **fail-open**: 값이 없을 때 막지 않고 그 기능만 건너뛰는 방식이다.
- **CORS**: 브라우저가 다른 주소의 사이트에서 온 요청을 받아도 되는지 서버에 확인하는 규칙이다.

## 12. 관련 문서

- [`DEPLOY.md`](./DEPLOY.md) — 배포 흐름, GitHub Secrets 표, DB 계정과 백업
- [`LAMBDA-CONFIG-ROLLBACK.md`](./LAMBDA-CONFIG-ROLLBACK.md) — `prod`를 이전 버전으로 되돌리는 절차
- [`DATA-PROTECTION.md`](./DATA-PROTECTION.md) — 어떤 키가 새면 무엇이 읽히는지
- [`docs/plans/2026-12-19-secrets-config-placement.md`](./plans/2026-12-19-secrets-config-placement.md) — 지금 구조를 정한 계획과 결과
- FE [`docs/FCM-PUSH-NOTIFICATION.md`](https://github.com/BAECHAN/link-sphere_FE_NEW/blob/main/docs/FCM-PUSH-NOTIFICATION.md) — 푸시 알림 기능 전체
