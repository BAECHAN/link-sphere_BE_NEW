# 앱 전용 DB 계정 나누기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(`plan-pr-procedure` skill). 아래는 승인된 계획 원문 -->

## 구현 결과

> #389, #392, #394, infra 저장소 PR 81·82번 · 2027-01-02 대조, 2027-01-03 결과 · 이탈 1 · 미구현 1 — 판정 근거(파일:줄)는 PR 본문 "계획 대비 구현"

- 범위: Phase 1의 BE PR 1만 대조함. 사용자 1~4, infra PR, BE PR 2·3은 아직 안 한 단계
- 계획에 없던 변경(보강): 빈 DB를 만드는 테스트 함수의 복사본 네 개를 하나로 모음. 역할이 둘이 돼 모두 고쳐야 했고, 표를 지우는 테스트와 새 테스트도 함께 쓴다
- 계획에 없던 변경(보강): 표 변경(`ALTER TABLE`) 거부, 번호를 DB가 매기는 표에 넣기, 나중에 만든 표와 시퀀스의 권한을 보는 테스트를 더함
- 계획에 없던 변경(보강): 문서 동기화 — `docs/BE-ARCHITECTURE.md` §8 표의 한 행과 두 문서의 "마지막 검토" 줄
- 전제 보충: `search_path`가 없으면 AI 검색뿐 아니라 글의 링크를 바꾸는 수정처럼 임베딩을 저장하는 일도 실패한다. V42가 `search_path`를 정하므로 계획은 그대로다
- 범위 추가(#392, infra 저장소 PR 81번): Phase 2의 두 PR을 대조함. 사용자 1~3은 끝났고, 배포 뒤 확인, 사용자의 로컬 설정 변경, Phase 3은 아직 안 한 단계
- 미구현 → 보완함: `README.md`의 로컬 설정 예시에 새 DB 사용자 이름을 적음
- 계획에 없던 변경(보강): #389를 리베이스할 때 빠진 `CHANGELOG.md` #387 항목의 닫는 태그를 되살림
- 계획에 없던 변경(보강): 문서 동기화 — 계획을 쓴 뒤 #386이 비밀값 설명을 옮겨, `docs/DEPLOY.md` 4·4-1장 대신 `docs/SECRETS-AND-CONFIG.md`를 고침. `docs/DEPLOY.md` 12장·13-2·16-3과 `prelude.sql`의 주석도 맞춤
- 결과(2027-01-03): 버전 353부터 운영 서버가, 같은 날 로컬 서버도 `link_sphere_app`으로 접속함. 검색(AI 검색 포함)과 댓글 등록이 됐고, 그때까지의 로그에 권한 오류 0건
- 이탈(사용자 요청): 옛 비밀번호를 2주 뒤가 아니라 전환한 날 지움. 남아 있는 동안은 서버가 뚫렸을 때 읽힐 수 있고, 관리자 비밀번호를 따로 저장해 되돌릴 길이 남음
- 전제 정정: 계획은 탈퇴 처리와 봇 글 수집이 매일 돈다고 적었지만 4일마다다. 새 계정으로 처음 도는 2027-01-06 07:00 뒤에 이슈 #393에서 확인함

<!-- plan-result:end -->

> 앱이 DB에 관리자급 계정 `postgres`로 접속하던 것을, 내용 읽기·쓰기만 되는 새 계정 `link_sphere_app`으로 바꾼다. 화면과 API는 바뀌지 않는다. PR은 BE 3개와 infra 1개, 사용자 작업은 네 번이다.

## Context

2027-01-02 비밀값 보안 점검에서 나온 개선이다. 지금 새는 곳이나 알려진 허점이 있어서가 아니라, 앱이 뚫렸을 때의 피해를 줄이는 안전장치다.

```mermaid
flowchart LR
  subgraph S["권장"]
    A1["앱"] --> R1["필요한 권한만 있는 계정"]
  end
  subgraph N["지금"]
    A2["앱"] --> P2["postgres<br/>표 삭제·계정 생성 가능"]
    F2["Flyway(구조 변경)"] --> P2
  end
  subgraph G["바꾼 뒤"]
    A3["앱·로컬 서버"] --> R3["link_sphere_app<br/>내용 읽기·쓰기만"]
    F3["Flyway(승인 필요)"] --> P3["postgres"]
  end
```

### 확인한 사실

| 사실 | 확인한 방법 |
| --- | --- |
| public 표 31개의 주인이 모두 `postgres`이고, 이 계정은 역할 생성과 RLS(행 단위 접근 제한) 통과가 된다 | 운영 DB 읽기 전용 조회 |
| 모든 표에 RLS가 켜져 있고 정책은 0개다. 통과 권한이 없는 계정은 0행만 본다 | 같은 조회 |
| `vector` 확장은 `extensions` 스키마에 있고, 그곳을 찾는 `search_path`는 `postgres` 계정에만 붙어 있다 | 같은 조회, `src/test/resources/db/prelude.sql` |
| 앱 코드에 표 구조를 바꾸는 SQL이 없다. `ddl-auto: none`이고 Flyway는 운영 JAR에 없다 | `src/main` 검색, `application.yml`, `build.gradle.kts` |
| 비밀번호는 Parameter Store에서, 사용자 이름은 Lambda 환경변수(infra 코드)에서 온다. 자리가 둘이라 함께 바뀌어야 한다 | `LambdaParameters.kt`, infra `lib/config.ts` |
| 발행된 버전의 환경변수는 바뀌지 않는다. infra를 병합하면 `$LATEST`만 바뀌고 `prod`는 다음 BE 배포 때 바뀐다 | infra `README.md` "Lambda 설정 바꾸기" |
| 시작에 실패하거나 로그인 검사에 실패한 버전은 공개되지 않고 `prod`가 이전 버전에 남는다 | `deploy.yml`, `scripts/verify-signed-in.mjs` |
| Spring Boot 4.2.1에 Flyway 연결을 앱 연결과 나누는 `FlywayContainerConnectionDetailsFactory`가 있다 | 설치된 `spring-boot-flyway-4.2.1.jar` 목록 |

## 대화와 달라진 점

없음

## 판단이 필요했던 항목

**사용자가 정한 것 (질문 카드, 2027-01-02)**

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 로컬 개발 서버 | 함께 새 계정으로 바꾼다 | 로컬도 운영 DB에 붙는다. 기각: 운영만 바꾸기(Mac에서 계속 관리자급으로 접속) |
| 보관함의 옛 `postgres` 비밀번호 | 전환하고 2주 뒤에 지운다 | 그동안 이전 버전으로 바로 되돌릴 수 있다. 기각: 전환 직후 삭제 |
| 사용자 작업 네 번 | 직접 한다 | Claude의 계정은 운영 DB와 AWS에 쓸 수 없다 |

**Claude가 정한 것 (화면에 보이지 않음)**

| 항목 | 결정 | 근거·기각한 대안 |
| --- | --- | --- |
| 권한 범위 | public의 모든 표에 SELECT·INSERT·UPDATE·DELETE. TRUNCATE와 `flyway` 스키마는 주지 않는다 | **공식 방법 그대로.** _"대부분의 앱은 SELECT, UPDATE, DELETE 권한만 필요하다"_ (번역, [OWASP](https://cheatsheetseries.owasp.org/cheatsheets/Database_Security_Cheat_Sheet.html)). INSERT는 글 등록 등에 필요해 더했다. 기각: 앱이 쓰지 않는 표 2개(`categories`, `admin_allowed_networks`)만 읽기로 좁히기 — 공격자가 `members`·`admin_passkeys`를 고칠 수 있어 얻는 것이 작고, 이 표에 준비 데이터를 넣는 테스트를 모두 고쳐야 한다 |
| RLS 통과 | `BYPASSRLS`를 준다 | **공식 방법 그대로.** [Supabase Prisma 가이드](https://supabase.com/docs/guides/database/prisma)의 전용 계정도 `bypassrls`다. 우리 `adhoc_readonly`·`backup_reader`도 같다. 기각: 표마다 정책 만들기 — 새 표에서 빠뜨리면 조용히 0행이 된다 |
| 권한을 주는 자리 | 계정과 비밀번호는 사용자가 SQL 한 줄로 만들고, 권한은 번호 붙은 SQL(V42)에 둔다 | 테스트와 운영이 같은 SQL을 쓴다. 비밀번호는 공개 저장소에 둘 수 없다. 기각: 기존 계정 둘처럼 모두 SQL Editor에서 하기 — 테스트가 빠진 권한을 잡지 못한다 |
| 새 표의 권한 | `ALTER DEFAULT PRIVILEGES`로 자동 부여한다 | **공식 방법 그대로.** _"앞으로 만들 객체에 적용할 권한을 정한다"_ (번역, [PostgreSQL 17](https://www.postgresql.org/docs/17/sql-alterdefaultprivileges.html)). `FOR ROLE postgres`는 적지 않는다. 테스트 컨테이너의 주인 이름이 달라 실패할 수 있다 |
| 새 비밀번호의 이름 | `/link-sphere-api/spring.datasource.password.link_sphere_app`을 새로 만든다 | 기각: 기존 이름에 덮어쓰기 — AWS는 _"스냅샷을 최신 런타임과 보안 업데이트로 자동 패치한다"_ (번역, [SnapStart 문서](https://docs.aws.amazon.com/lambda/latest/dg/snapstart.html)). 그때 옛 버전이 옛 사용자 이름과 새 비밀번호로 시작하면 실패한다 |
| 사용자 이름의 자리 | 지금처럼 infra 코드의 환경변수에 둔다 | 비밀이 아닌 설정은 infra에 둔다는 2026-12-19 사용자 결정을 따른다 |
| 전환 순서 | infra PR → 바로 BE PR | 사이에 다른 BE 배포가 끼면 시작에 실패해 공개되지 않을 뿐 운영은 그대로다. 반대 순서도 같아서, 마지막 BE 배포가 둘을 함께 적용하게 한다 |
| 접속 방식 | 지금과 같은 풀러 6543, 사용자 이름은 `link_sphere_app.<ref>` | **공식 방법 그대로.** 풀러의 사용자 이름은 _"[ROLE].[PROJECT-REF]"_ 이다([Supabase](https://supabase.com/docs/guides/database/connecting-to-postgres)) |
| 테스트 | DB 통합 테스트 전체를 새 계정으로 접속하고 Flyway만 주인 계정을 쓴다 | 기각: `SET ROLE`로 흉내 내기 — 계정에 붙은 `search_path`가 적용되지 않아 가장 큰 함정을 놓친다 |
| 새로 만드는 것 | 테스트 `AppDBRoleIntegrationTest` 하나 | `DBCatalogRulesIntegrationTest`는 표 구조의 규칙만 본다. 계정으로 실제 거부되는지는 다른 목적이라 나눈다 |

공식 문서는 조사 에이전트가 읽어 옮긴 원문으로 확인했다.

**국내 기준:** ISMS-P 2.6.4는 DBA 권한과 다른 권한을 구분하고, 응용프로그램 계정과 사용자 계정을 함께 쓰지 않으며, 최소 권한을 주라고 한다([IT위키](https://itwiki.kr/w/ISMS-P_%EC%9D%B8%EC%A6%9D_%EA%B8%B0%EC%A4%80_2.6.4.%EB%8D%B0%EC%9D%B4%ED%84%B0%EB%B2%A0%EC%9D%B4%EC%8A%A4_%EC%A0%91%EA%B7%BC) 재인용, KISA 원문은 열지 못함). 이 계획과 방향이 같다.

### 위험과 대비

| 위험 | 대비 |
| --- | --- |
| 권한이 빠져 일부 기능이 500으로 실패 | 통합 테스트 전체를 새 계정으로 실행, 공개 전 로그인 검사, 전환 뒤 로그 확인 |
| AI 검색이 `vector`를 찾지 못함 | V42에서 `search_path`와 `extensions` 사용 권한을 주고, 전환 전에 사용자가 실제 풀러로 확인 |
| 앞으로의 마이그레이션이 권한을 빠뜨림 | 기본 권한으로 자동 부여, `AppDBRoleIntegrationTest`가 모든 표를 검사 |
| 전환 중 DB 연결이 잠시 늘어남 | 계정마다 풀이 따로 생긴다. 최대 연결은 60개이고 조사 때 앱 연결은 2개였다 |

### 한계

- 새 계정으로도 내용은 읽고, 고치고, 지울 수 있다. 백업(매일)은 계속 필요하다.
- 앱에는 Supabase 서비스 키도 있다. 이 계획은 그 키의 권한을 바꾸지 않는다.

## 세부 계획

```mermaid
flowchart TD
  U1["사용자 1: 계정 만들기"] --> U2["사용자 2: 새 비밀번호를 보관함에 추가"]
  U2 --> B1["BE PR 1: 권한 SQL과 테스트"]
  B1 --> U3["사용자 3: SQL 승인, 새 계정 접속 확인"]
  U3 -->|"실패"| FX["고친 SQL을 다음 번호로"]
  FX --> U3
  U3 -->|"성공"| I1["infra PR: 사용자 이름"]
  I1 --> B2["BE PR 2: 새 비밀번호를 읽음"]
  B2 -->|"공개 전 검사 실패"| OLD["prod는 이전 버전 유지"]
  B2 -->|"성공"| W["2주 지켜보기"]
  W --> U4["사용자 4: 옛 비밀번호 삭제"]
  U4 --> B3["BE PR 3: 결과 기록"]
```

병합은 PR마다 따로 승인받는다.

### Phase 1: 계정과 권한 (앱은 아직 `postgres`)

**사용자 1. Supabase SQL Editor에서 계정 만들기.** 비밀번호는 로컬 터미널의 `openssl rand -hex 24`로 만든다.

```sql
create role link_sphere_app with login password '<비밀번호>';
```

`Success. No rows returned`가 나오면 된다. BE PR 1을 병합하기 전에 해야 한다. 늦으면 V42가 실패해 배포가 멈춘다(운영은 그대로).

**사용자 2. AWS CloudShell에서 새 비밀번호 추가.** 첫 줄을 실행하고 같은 비밀번호를 붙여 넣은 뒤 Enter를 누른다(화면에는 보이지 않는다).

```bash
read -rs VALUE
aws ssm put-parameter --region ap-northeast-1 --name /link-sphere-api/spring.datasource.password.link_sphere_app --type SecureString --value "$VALUE" --query Version --output text
unset VALUE
```

`1`이 나오면 된다.

**BE PR 1**

| 위치 | 변경 내용 |
| --- | --- |
| `src/main/resources/db/migration/V42__grant_app_role.sql`(신규, 번호는 병합 직전에 다시 확인) | `link_sphere_app`에 `BYPASSRLS`, `search_path = "$user", public, extensions`, 두 스키마의 `USAGE`, 모든 표의 SELECT·INSERT·UPDATE·DELETE, 시퀀스 `USAGE`, 새 표·시퀀스의 기본 권한 |
| `src/test/resources/db/prelude.sql` | 운영처럼 권한 없는 `link_sphere_app`을 시험용 비밀번호로 만든다 |
| `src/test/.../support/PostgresIntegrationTest.kt` | 앱 연결은 `link_sphere_app`, Flyway 연결은 컨테이너 주인으로 나눈다 |
| `src/test/.../architecture/AppDBRoleIntegrationTest.kt`(신규) | 접속 계정이 `link_sphere_app`인지, 모든 표에 네 권한이 있는지, 표 생성·삭제·TRUNCATE·역할 생성·실행 기록 읽기가 거부되는지, `vector` 비교가 되는지 |
| DB를 새로 만드는 마이그레이션 테스트들(`FeedBotMigrationIntegrationTest` 등) | `CREATE DATABASE`만 주인 연결로 실행한다. 기대값은 그대로 둔다 |
| `ImageUploadIntegrationTest.kt`의 `DROP TABLE uploaded_images` | 따로 만든 DB에서 주인 연결로 실행한다. 같은 DB에서 연결만 나누면 서로 잠금을 기다린다 |
| `scripts/serving-path-experiment/run.sh` | 앱 대상이 `link_sphere_app`으로 접속한다 |
| `docs/DEPLOY.md` 12·13-2·16장, `CHANGELOG.md` | 새 계정의 권한 표, 만드는 법, DB를 복구할 때 다시 줄 권한 |
| `docs/plans/2027-01-02-app-db-role.md`(신규) | 이 계획의 사본 |

**사용자 3. 배포 화면에서 V42를 승인하고, 로컬 터미널에서 새 계정을 확인.** 실행할 때 값이 채워진 명령을 대화로 준다.

```bash
env -u PGPASSWORD /opt/homebrew/opt/libpq/bin/psql "host=<풀러 호스트> port=6543 dbname=postgres user=link_sphere_app.<ref> sslmode=require" -W -c "select current_user, '[1,0]'::vector <=> '[0,1]'::vector as distance, (select count(*) from posts) as posts" -c "create table public.should_fail (id int)"
```

`link_sphere_app | 1 | <0보다 큰 수>`가 나오고, 이어서 `permission denied for schema public`이 나와야 성공이다. 이 결과를 보기 전에는 Phase 2로 가지 않는다.

### Phase 2: 전환

| 순서 | 위치 | 변경 내용 |
| --- | --- | --- |
| infra PR | `lib/config.ts`, `test/guards.test.ts` | 운영의 `SPRING_DATASOURCE_USERNAME`을 `link_sphere_app.<ref>`로 |
| infra PR | `README.md` "비밀값" | DB 비밀번호의 새 이름 |
| BE PR 2 | `LambdaParameters.kt` | `spring.datasource.password`만 새 이름에서 읽는다. 나머지 3개는 그대로다 |
| BE PR 2 | `LambdaParametersTest.kt`, `scripts/serving-path-experiment/run.sh` | 새 이름을 읽어 같은 Spring 속성에 넣는지. 이름이 바뀐 것이 요구라 기대값을 고친다 |
| BE PR 2 | `docs/DEPLOY.md` 4·4-1·16-1, `docs/DATA-PROTECTION.md`, `docs/LAMBDA-CONFIG-ROLLBACK.md`, `README.md`, `.claude/CLAUDE.md`, `CHANGELOG.md` | 앱과 Flyway가 다른 계정을 쓴다는 것, 되돌리는 법, 로컬 설정 예시 |

1. 도는 BE 배포가 없는 것을 확인하고 infra PR을 병합한다. 끝나면 바로 BE PR 2를 병합한다. 두 배포를 겹치지 않는다.
2. 새 버전이 공개되면 아래 "검증 방법"을 확인한다.
3. 사용자가 로컬 `application-secret.yml`의 `spring.datasource.username`과 `password` 두 줄을 바꾸고 로컬 서버를 한 번 띄워 본다.

**되돌리기**
- 급할 때: 배포 실행 화면의 "되돌리기" 명령으로 직전 버전을 가리킨다(사용자, CloudShell). 옛 이름의 비밀번호가 남아 있어 바로 동작한다.
- 이어서 BE PR 2와 infra PR을 되돌린다. V42의 권한은 남겨도 앱에 영향이 없다.

### Phase 3: 옛 비밀번호 정리 (전환 2주 뒤)

**사용자 4. CloudShell에서 삭제.** 그 전에 Claude가 2주 동안의 권한 오류 로그가 0건인지 확인한다.

```bash
aws ssm delete-parameter --region ap-northeast-1 --name /link-sphere-api/spring.datasource.password
```

삭제한 뒤에는 전환 전 버전으로 되돌리지 않는다. BE PR 3에서 `docs/LAMBDA-CONFIG-ROLLBACK.md`에 되돌릴 수 있는 첫 버전을 적고 계획의 결과 블록을 채운다. 2주 뒤를 놓치지 않게 전환한 날 BE 이슈를 연다.

## 영향 범위

- **화면과 API:** 바뀌지 않는다. 중단 시간도 없을 것으로 본다.
- **데이터:** 표와 행을 바꾸지 않는다. 권한 기록만 더한다.
- **앞으로의 구조 변경:** 지금처럼 Flyway가 `postgres`로 승인받고 실행한다. 새 표의 앱 권한은 자동으로 붙는다.
- **바꾸지 않는 것:** `postgres` 비밀번호 값, GitHub의 `FLYWAY_*`, 백업·조회용 계정, 나머지 비밀 3개, Supabase 서비스 키.

## 검증 방법

| 언제 | 확인 |
| --- | --- |
| BE PR 1 | V42에서 권한을 하나씩 빼면 테스트가 실패하는 것을 먼저 본다(표 권한, `search_path`, `BYPASSRLS`). 모두 넣고 `./gradlew integrationTest`와 PR의 `serving-path` 통과 |
| V42 실행 뒤 | 읽기 전용 계정으로 31개 표의 권한과 계정 설정 조회, 사용자 3의 결과, 매일 도는 구조 비교와 백업 성공 |
| infra PR | `pnpm test`와 PR의 차이 보기에서 환경변수 한 개만 바뀜 |
| 전환 직후 | 배포의 로그인 검사 통과, `pg_stat_activity`에 `link_sphere_app` 연결이 보임, `/api/actuator/health`가 `UP` |
| 전환 당일 | 사용자가 검색 한 번, 댓글 한 번. 로그에 `permission denied`와 `does not exist` 0건 |
| 다음 날 | 매일 도는 작업(탈퇴 처리, 이미지 정리, 봇 글 수집)이 지난 뒤 같은 로그 0건 |

**완료 조건:** 운영 앱과 로컬 서버가 `link_sphere_app`으로만 접속하고, 이 계정으로 표를 만들거나 지울 수 없으며, 보관함에 `postgres` 비밀번호가 없다. 기능과 데이터는 그대로다.

## 남은 것

- Supabase에서 `postgres`가 새 계정에 `BYPASSRLS`를 나중에 주는 것은 해 보지 않았다. 거부되면 V42가 통째로 취소되고 배포가 멈춘다. 그때는 사용자가 계정을 만드는 SQL에 `bypassrls`를 붙인다(기존 두 계정을 만든 방식).
- 새 계정으로 풀러 6543에 접속해 본 적이 없다(기존 두 계정은 5432). 사용자 3에서 확인한다.
